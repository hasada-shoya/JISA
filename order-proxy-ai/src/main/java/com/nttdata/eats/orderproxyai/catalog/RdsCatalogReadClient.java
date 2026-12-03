package com.nttdata.eats.orderproxyai.catalog;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * RDS 参照専用クライアント。
 * order-proxy-ai では候補生成向けの参照のみ行い、更新は行わない。
 */
@Component
public class RdsCatalogReadClient {

    private static final Logger log = LoggerFactory.getLogger(RdsCatalogReadClient.class);

    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final int connectTimeoutSeconds;
    private final int queryTimeoutSeconds;

    public RdsCatalogReadClient(
            @Value("${DB_JDBC_URL:}") String jdbcUrl,
            @Value("${DB_USERNAME:}") String username,
            @Value("${DB_PASSWORD:}") String password,
            @Value("${DB_CONNECT_TIMEOUT_SECONDS:3}") int connectTimeoutSeconds,
            @Value("${DB_QUERY_TIMEOUT_SECONDS:3}") int queryTimeoutSeconds) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.connectTimeoutSeconds = connectTimeoutSeconds;
        this.queryTimeoutSeconds = queryTimeoutSeconds;
    }

    public List<CatalogMenuItem> findActiveMenus(String freeWord, int limit) {
        return findActiveMenus(freeWord, null, limit);
    }

    public List<CatalogMenuItem> findActiveMenus(String freeWord, String merchantId, int limit) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            return List.of();
        }

        String keyword = freeWord == null ? "" : freeWord.trim().toLowerCase();
        String like = "%" + keyword + "%";

        String sql = """
                SELECT p.product_id,
                       p.product_name,
                       p.unit_price,
                       p.category,
                       p.stock_quantity,
                       r.restaurant_id,
                       r.restaurant_name,
                       r.address
                FROM products p
                JOIN restaurants r ON p.restaurant_id = r.restaurant_id
                WHERE r.status = 'ACTIVE'
                  AND COALESCE(p.available_flag, TRUE) = TRUE
                                    AND (? IS NULL OR p.restaurant_id = ?)
                  AND (
                      LOWER(p.product_name) LIKE ?
                      OR LOWER(r.restaurant_name) LIKE ?
                      OR LOWER(COALESCE(r.main_category, '')) LIKE ?
                      OR LOWER(COALESCE(r.store_category, '')) LIKE ?
                  )
                ORDER BY p.product_id
                LIMIT ?
                """;

        List<CatalogMenuItem> results = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, merchantId);
            statement.setString(2, merchantId);
            statement.setString(3, like);
            statement.setString(4, like);
            statement.setString(5, like);
            statement.setString(6, like);
            statement.setInt(7, Math.max(1, limit));

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    results.add(new CatalogMenuItem(
                            rs.getString("product_id"),
                            rs.getString("product_name"),
                            rs.getDouble("unit_price"),
                            rs.getString("category"),
                            rs.getInt("stock_quantity"),
                            rs.getString("restaurant_id"),
                            rs.getString("restaurant_name"),
                            rs.getString("address")));
                }
            }
        } catch (Exception ex) {
            log.warn("event=order_proxy_ai_rds_read_failed message={}", ex.getMessage());
            return List.of();
        }

        return results;
    }

    /** 実行直前に店舗と商品を固定して価格・カテゴリ・在庫を再取得する。 */
    public Optional<CatalogMenuItem> findActiveMenu(String merchantId, String itemId) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            return Optional.empty();
        }
        String sql = """
                SELECT p.product_id,
                       p.product_name,
                       p.unit_price,
                       p.category,
                       p.stock_quantity,
                       r.restaurant_id,
                       r.restaurant_name,
                       r.address
                FROM products p
                JOIN restaurants r ON p.restaurant_id = r.restaurant_id
                WHERE p.product_id = ?
                  AND p.restaurant_id = ?
                  AND r.status = 'ACTIVE'
                  AND COALESCE(p.available_flag, TRUE) = TRUE
                """;
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, itemId);
            statement.setString(2, merchantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(new CatalogMenuItem(
                        resultSet.getString("product_id"),
                        resultSet.getString("product_name"),
                        resultSet.getDouble("unit_price"),
                        resultSet.getString("category"),
                        resultSet.getInt("stock_quantity"),
                        resultSet.getString("restaurant_id"),
                        resultSet.getString("restaurant_name"),
                        resultSet.getString("address")));
            }
        } catch (Exception ex) {
            throw new IllegalStateException("商品正本の再取得に失敗しました。", ex);
        }
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public record CatalogMenuItem(
            String menuId,
            String menuName,
            double unitPrice,
            String category,
            int stockQuantity,
            String restaurantId,
            String restaurantName,
            String restaurantAddress) {
        public CatalogMenuItem(
                String menuId,
                String menuName,
                double unitPrice,
                String restaurantId,
                String restaurantName,
                String restaurantAddress) {
            this(menuId, menuName, unitPrice, "unknown", 0,
                    restaurantId, restaurantName, restaurantAddress);
        }
    }
}