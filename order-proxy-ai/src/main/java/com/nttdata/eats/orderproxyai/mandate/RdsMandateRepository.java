package com.nttdata.eats.orderproxyai.mandate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.ConsumerPolicy;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.IntentMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.PaymentMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.RejectReason;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/** IntentMandate、疑似wallet、実行SagaをPostgreSQLで管理する。 */
@Repository
public class RdsMandateRepository {

    private static final TypeReference<Set<String>> STRING_SET = new TypeReference<>() {};

    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final int queryTimeoutSeconds;
    private final ConnectionProvider connectionProvider;
    private final ObjectMapper objectMapper;

    @Autowired
    public RdsMandateRepository(
            @Value("${DB_JDBC_URL:}") String jdbcUrl,
            @Value("${DB_USERNAME:}") String username,
            @Value("${DB_PASSWORD:}") String password,
            @Value("${DB_QUERY_TIMEOUT_SECONDS:3}") int queryTimeoutSeconds,
            ObjectMapper objectMapper) {
        this(jdbcUrl, username, password, queryTimeoutSeconds,
                () -> DriverManager.getConnection(jdbcUrl, username, password), objectMapper);
    }

    RdsMandateRepository(
            String jdbcUrl,
            String username,
            String password,
            int queryTimeoutSeconds,
            ConnectionProvider connectionProvider,
            ObjectMapper objectMapper) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.queryTimeoutSeconds = queryTimeoutSeconds;
        this.connectionProvider = connectionProvider;
        this.objectMapper = objectMapper;
    }

    /** JWT主体に対応するMandate、利用可能残高、年齢確認情報を取得する。 */
    public Optional<MandateSnapshot> findSnapshot(String userId) {
        return findSnapshot(userId, true);
    }

    /** 実行拒否の監査に限り、期限切れを含むACTIVE Mandateを取得する。 */
    public Optional<MandateSnapshot> findActiveSnapshot(String userId) {
        return findSnapshot(userId, false);
    }

    private Optional<MandateSnapshot> findSnapshot(String userId, boolean unexpiredOnly) {
        requireConfigured();
        String sql = """
                SELECT i.id,
                       i.max_per_cart,
                       i.allowed_merchants,
                       i.allowed_categories,
                       i.expiry,
                       i.allowed_actions,
                       w.balance_pt,
                       w.budget_pt,
                       w.reserved_pt,
                       p.birth_date,
                       COALESCE(p.age_verified, FALSE) AS age_verified
                FROM intent_mandate i
                JOIN payment_wallet w
                  ON w.user_id = i.user_id
                 AND w.currency = i.currency
                LEFT JOIN consumer_policy_profile p ON p.user_id = i.user_id
                WHERE i.user_id = ?
                                    AND i.status = 'ACTIVE'
                                """ + (unexpiredOnly ? " AND i.expiry > CURRENT_TIMESTAMP" : "");

        try (Connection connection = connectionProvider.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapSnapshot(resultSet));
            }
        } catch (SQLException | JsonProcessingException ex) {
            throw new IllegalStateException("Mandate正本の取得に失敗しました。", ex);
        }
    }

    /** walletをロックし、利用可能額を再確認して実行予約を原子的に作成する。 */
    public ReservationResult reserve(ExecutionDraft draft) {
        requireConfigured();
        try (Connection connection = connectionProvider.open()) {
            connection.setAutoCommit(false);
            try {
                ReservationResult result = reserveInTransaction(connection, draft);
                if (result.reserved()) {
                    connection.commit();
                } else {
                    connection.rollback();
                }
                return result;
            } catch (Exception ex) {
                connection.rollback();
                throw new IllegalStateException("疑似決済予約の保存に失敗しました。", ex);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("疑似決済予約のDB接続に失敗しました。", ex);
        }
    }

    /** 副作用前または予約時に確定した拒否理由を監査記録へ保存する。 */
    public void recordRejected(RejectionDraft draft) {
        requireConfigured();
        String sql = """
                INSERT INTO ai_order_execution (
                    id, candidate_id, idempotency_key, user_id, intent_mandate_id,
                    merchant_id, items, total_pt, status, reject_reason, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'REJECTED', ?, ?)
                ON CONFLICT (candidate_id) DO NOTHING
                """;
        try (Connection connection = connectionProvider.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, draft.executionId());
            statement.setString(2, draft.candidateId());
            statement.setString(3, draft.idempotencyKey());
            statement.setString(4, draft.userId());
            statement.setString(5, draft.intentMandateId());
            statement.setString(6, draft.merchantId());
            statement.setObject(7, objectMapper.writeValueAsString(draft.items()), Types.OTHER);
            statement.setLong(8, draft.totalPt());
            statement.setString(9, draft.rejectReason().name());
            statement.setString(10, draft.traceId());
            statement.executeUpdate();
        } catch (SQLException | JsonProcessingException ex) {
            throw new IllegalStateException("AI注文拒否の監査記録に失敗しました。", ex);
        }
    }

    /** order-infoが返した注文IDを記録し、Sagaを決済確定可能な状態へ進める。 */
    public void markOrderCreated(String executionId, String orderId) {
        updateExecutionStatus(
                """
                UPDATE ai_order_execution
                SET status = 'ORDER_CREATED', order_id = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = 'PENDING'
                """,
                orderId,
                executionId);
    }

    /** 注文成否が不明な実行を予約維持のまま補償待ちへ遷移させる。 */
    public void markCompensationRequired(String executionId) {
        updateExecutionStatus(
                """
                UPDATE ai_order_execution
                SET status = 'COMPENSATION_REQUIRED', updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status IN ('PENDING', 'ORDER_CREATED')
                """,
                executionId);
    }

    /** 注文未作成が確定したPENDING実行の予約を解放し、拒否を確定する。 */
    public void rejectAndRelease(String executionId, RejectReason rejectReason) {
        requireConfigured();
        try (Connection connection = connectionProvider.open()) {
            connection.setAutoCommit(false);
            try {
                ExecutionState execution = lockPendingExecution(connection, executionId);
                releaseReservation(connection, execution.userId(), execution.totalPt());
                rejectExecution(connection, executionId, rejectReason);
                connection.commit();
            } catch (Exception ex) {
                connection.rollback();
                throw new IllegalStateException("疑似決済予約の解放に失敗しました。", ex);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("疑似決済予約解放のDB接続に失敗しました。", ex);
        }
    }

    /** 注文作成済み実行の残高と予約額を同時に減算してEXECUTEDを確定する。 */
    public long complete(String executionId) {
        requireConfigured();
        try (Connection connection = connectionProvider.open()) {
            connection.setAutoCommit(false);
            try {
                ExecutionState execution = lockExecution(connection, executionId);
                WalletState wallet = lockWallet(connection, execution.userId())
                        .orElseThrow(() -> new SQLException("walletが見つかりません。"));
                long walletAfter = wallet.balancePt() - execution.totalPt();
                if (walletAfter < 0) {
                    throw new SQLException("決済確定時の利用可能残高が不足しています。");
                }
                settleWallet(connection, execution.userId(), execution.totalPt());
                completeExecution(connection, executionId, execution.totalPt(), walletAfter);
                connection.commit();
                return walletAfter;
            } catch (Exception ex) {
                connection.rollback();
                throw new IllegalStateException("疑似決済の確定に失敗しました。", ex);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("疑似決済確定のDB接続に失敗しました。", ex);
        }
    }

    private ReservationResult reserveInTransaction(Connection connection, ExecutionDraft draft)
            throws SQLException, JsonProcessingException {
        if (executionExists(connection, draft.candidateId())) {
            return ReservationResult.rejected(RejectReason.DUPLICATE_EXECUTION);
        }

        Optional<WalletState> wallet = lockWallet(connection, draft.userId());
        if (wallet.isEmpty()) {
            return ReservationResult.rejected(RejectReason.INSUFFICIENT_BALANCE);
        }
        if (draft.totalPt() > wallet.get().budgetPt()) {
            return ReservationResult.rejected(RejectReason.BUDGET_EXCEEDED);
        }
        if (draft.totalPt() > wallet.get().availableBalancePt()) {
            return ReservationResult.rejected(RejectReason.INSUFFICIENT_BALANCE);
        }

        addReservation(connection, draft.userId(), draft.totalPt());
        insertExecution(connection, draft);
        return ReservationResult.permitted(wallet.get().availableBalancePt() - draft.totalPt());
    }

    private boolean executionExists(Connection connection, String candidateId) throws SQLException {
        String sql = "SELECT 1 FROM ai_order_execution WHERE candidate_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, candidateId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private Optional<WalletState> lockWallet(Connection connection, String userId) throws SQLException {
        String sql = """
                SELECT balance_pt, budget_pt, reserved_pt
                FROM payment_wallet
                WHERE user_id = ? AND currency = 'pt'
                FOR UPDATE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(new WalletState(
                    resultSet.getLong("balance_pt"),
                    resultSet.getLong("budget_pt"),
                    resultSet.getLong("reserved_pt")));
            }
        }
    }

    private void addReservation(Connection connection, String userId, long amountPt) throws SQLException {
        String sql = """
                UPDATE payment_wallet
                SET reserved_pt = reserved_pt + ?, updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ? AND currency = 'pt'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setLong(1, amountPt);
            statement.setString(2, userId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("wallet予約の更新件数が1件ではありません。");
            }
        }
    }

    private void insertExecution(Connection connection, ExecutionDraft draft)
            throws SQLException, JsonProcessingException {
        String sql = """
                INSERT INTO ai_order_execution (
                    id, candidate_id, idempotency_key, user_id, intent_mandate_id,
                    merchant_id, items, total_pt, status, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, draft.executionId());
            statement.setString(2, draft.candidateId());
            statement.setString(3, draft.idempotencyKey());
            statement.setString(4, draft.userId());
            statement.setString(5, draft.intentMandateId());
            statement.setString(6, draft.merchantId());
            statement.setObject(7, objectMapper.writeValueAsString(draft.items()), Types.OTHER);
            statement.setLong(8, draft.totalPt());
            statement.setString(9, draft.traceId());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("AI注文実行の追加件数が1件ではありません。");
            }
        }
    }

    private ExecutionState lockExecution(Connection connection, String executionId) throws SQLException {
        String sql = """
                SELECT user_id, total_pt, status
                FROM ai_order_execution
                WHERE id = ?
                FOR UPDATE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, executionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next() || !"ORDER_CREATED".equals(resultSet.getString("status"))) {
                    throw new SQLException("決済確定可能なAI注文実行が見つかりません。");
                }
                return new ExecutionState(
                        resultSet.getString("user_id"), resultSet.getLong("total_pt"));
            }
        }
    }

    private ExecutionState lockPendingExecution(Connection connection, String executionId) throws SQLException {
        String sql = """
                SELECT user_id, total_pt, status
                FROM ai_order_execution
                WHERE id = ?
                FOR UPDATE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, executionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next() || !"PENDING".equals(resultSet.getString("status"))) {
                    throw new SQLException("予約解放可能なAI注文実行が見つかりません。");
                }
                return new ExecutionState(
                        resultSet.getString("user_id"), resultSet.getLong("total_pt"));
            }
        }
    }

    private void releaseReservation(Connection connection, String userId, long amountPt) throws SQLException {
        String sql = """
                UPDATE payment_wallet
                SET reserved_pt = reserved_pt - ?, updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ? AND currency = 'pt' AND reserved_pt >= ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setLong(1, amountPt);
            statement.setString(2, userId);
            statement.setLong(3, amountPt);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("wallet予約解放の更新件数が1件ではありません。");
            }
        }
    }

    private void rejectExecution(
            Connection connection,
            String executionId,
            RejectReason rejectReason) throws SQLException {
        String sql = """
                UPDATE ai_order_execution
                SET status = 'REJECTED', reject_reason = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = 'PENDING'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, rejectReason.name());
            statement.setString(2, executionId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("AI注文実行拒否の更新件数が1件ではありません。");
            }
        }
    }

    private void settleWallet(Connection connection, String userId, long amountPt) throws SQLException {
        String sql = """
                UPDATE payment_wallet
                SET balance_pt = balance_pt - ?,
                    reserved_pt = reserved_pt - ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ?
                  AND currency = 'pt'
                  AND balance_pt >= ?
                  AND reserved_pt >= ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setLong(1, amountPt);
            statement.setLong(2, amountPt);
            statement.setString(3, userId);
            statement.setLong(4, amountPt);
            statement.setLong(5, amountPt);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("wallet決済確定の更新件数が1件ではありません。");
            }
        }
    }

    private void completeExecution(
            Connection connection,
            String executionId,
            long amountPt,
            long walletAfter) throws SQLException {
        String sql = """
                UPDATE ai_order_execution
                SET status = 'EXECUTED',
                    charged_pt = ?,
                    wallet_after = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = 'ORDER_CREATED'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setLong(1, amountPt);
            statement.setLong(2, walletAfter);
            statement.setString(3, executionId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("AI注文実行確定の更新件数が1件ではありません。");
            }
        }
    }

    private void updateExecutionStatus(String sql, String value, String executionId) {
        requireConfigured();
        try (Connection connection = connectionProvider.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, value);
            statement.setString(2, executionId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("AI注文実行の状態を更新できませんでした。");
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("AI注文実行の状態更新に失敗しました。", ex);
        }
    }

    private void updateExecutionStatus(String sql, String executionId) {
        requireConfigured();
        try (Connection connection = connectionProvider.open();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, executionId);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("AI注文実行の状態を更新できませんでした。");
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("AI注文実行の状態更新に失敗しました。", ex);
        }
    }

    private MandateSnapshot mapSnapshot(ResultSet resultSet)
            throws SQLException, JsonProcessingException {
        long balancePt = resultSet.getLong("balance_pt") - resultSet.getLong("reserved_pt");
        IntentMandate intent = new IntentMandate(
                resultSet.getLong("max_per_cart"),
                readStringSet(resultSet, "allowed_merchants"),
                readStringSet(resultSet, "allowed_categories"),
                resultSet.getObject("expiry", OffsetDateTime.class),
                readStringSet(resultSet, "allowed_actions"));
        PaymentMandate payment = new PaymentMandate(
                0, resultSet.getLong("budget_pt"), balancePt);
        LocalDate birthDate = resultSet.getObject("birth_date", LocalDate.class);
        ConsumerPolicy policy = new ConsumerPolicy(birthDate, resultSet.getBoolean("age_verified"));
        return new MandateSnapshot(resultSet.getString("id"), intent, payment, policy);
    }

    private Set<String> readStringSet(ResultSet resultSet, String column)
            throws SQLException, JsonProcessingException {
        return objectMapper.readValue(resultSet.getString(column), STRING_SET);
    }

    private void requireConfigured() {
        if (jdbcUrl == null || jdbcUrl.isBlank() || username == null || password == null) {
            throw new IllegalStateException("Mandate用RDS接続が設定されていません。");
        }
    }

    @FunctionalInterface
    interface ConnectionProvider {
        Connection open() throws SQLException;
    }

    private record WalletState(long balancePt, long budgetPt, long reservedPt) {
        private long availableBalancePt() {
            return balancePt - reservedPt;
        }
    }

    private record ExecutionState(String userId, long totalPt) {}

    public record MandateSnapshot(
            String intentMandateId,
            IntentMandate intent,
            PaymentMandate payment,
            ConsumerPolicy consumerPolicy) {}

    public record ExecutionDraft(
            String executionId,
            String candidateId,
            String idempotencyKey,
            String userId,
            String intentMandateId,
            String merchantId,
            List<CartMandateStore.CartItem> items,
            long totalPt,
            String traceId) {}

    public record RejectionDraft(
            String executionId,
            String candidateId,
            String idempotencyKey,
            String userId,
            String intentMandateId,
            String merchantId,
            List<CartMandateStore.CartItem> items,
            long totalPt,
            RejectReason rejectReason,
            String traceId) {}

    public record ReservationResult(boolean reserved, RejectReason rejectReason, long walletAvailableAfter) {
        private static ReservationResult permitted(long walletAvailableAfter) {
            return new ReservationResult(true, null, walletAvailableAfter);
        }

        private static ReservationResult rejected(RejectReason rejectReason) {
            return new ReservationResult(false, rejectReason, 0);
        }
    }
}