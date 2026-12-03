package com.nttdata.eats.orderproxyai.mandate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.orderproxyai.mandate.CartMandateStore.CartItem;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.RejectReason;
import com.nttdata.eats.orderproxyai.mandate.RdsMandateRepository.ExecutionDraft;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RdsMandateRepositoryTest {

    @Mock private Connection connection;
    @Mock private PreparedStatement duplicateStatement;
    @Mock private PreparedStatement walletStatement;
    @Mock private PreparedStatement updateStatement;
    @Mock private PreparedStatement insertStatement;
    @Mock private ResultSet duplicateResult;
    @Mock private ResultSet walletResult;

    private RdsMandateRepository repository;

    @BeforeEach
    void setUp() {
        repository = new RdsMandateRepository(
                "jdbc:postgresql://test/eats",
                "user",
                "password",
                3,
                () -> connection,
                new ObjectMapper());
    }

    @Test
    void should_commitReservation_whenWalletHasAvailableBalance() throws Exception {
        prepareStatements();
        when(duplicateResult.next()).thenReturn(false);
        when(walletResult.next()).thenReturn(true);
        when(walletResult.getLong("balance_pt")).thenReturn(5000L);
        when(walletResult.getLong("reserved_pt")).thenReturn(1000L);
        when(walletResult.getLong("budget_pt")).thenReturn(3000L);
        when(updateStatement.executeUpdate()).thenReturn(1);
        when(insertStatement.executeUpdate()).thenReturn(1);

        RdsMandateRepository.ReservationResult result = repository.reserve(draft(2000));

        assertTrue(result.reserved());
        assertEquals(2000, result.walletAvailableAfter());
        verify(connection).commit();
        verify(connection, never()).rollback();
    }

    @Test
    void should_rollbackWithoutUpdate_whenCandidateWasAlreadyExecuted() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(duplicateStatement);
        when(duplicateStatement.executeQuery()).thenReturn(duplicateResult);
        when(duplicateResult.next()).thenReturn(true);

        RdsMandateRepository.ReservationResult result = repository.reserve(draft(2000));

        assertFalse(result.reserved());
        assertEquals(RejectReason.DUPLICATE_EXECUTION, result.rejectReason());
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void should_rollbackWithoutUpdate_whenAvailableBalanceIsInsufficient() throws Exception {
        when(connection.prepareStatement(anyString()))
                .thenReturn(duplicateStatement, walletStatement);
        when(duplicateStatement.executeQuery()).thenReturn(duplicateResult);
        when(walletStatement.executeQuery()).thenReturn(walletResult);
        when(duplicateResult.next()).thenReturn(false);
        when(walletResult.next()).thenReturn(true);
        when(walletResult.getLong("balance_pt")).thenReturn(2000L);
        when(walletResult.getLong("reserved_pt")).thenReturn(1000L);
        when(walletResult.getLong("budget_pt")).thenReturn(3000L);

        RdsMandateRepository.ReservationResult result = repository.reserve(draft(2000));

        assertFalse(result.reserved());
        assertEquals(RejectReason.INSUFFICIENT_BALANCE, result.rejectReason());
        verify(connection).rollback();
        verify(updateStatement, never()).executeUpdate();
    }

    @Test
    void should_rejectBudgetBeforeBalance_whenBothAreExceeded() throws Exception {
        when(connection.prepareStatement(anyString()))
                .thenReturn(duplicateStatement, walletStatement);
        when(duplicateStatement.executeQuery()).thenReturn(duplicateResult);
        when(walletStatement.executeQuery()).thenReturn(walletResult);
        when(duplicateResult.next()).thenReturn(false);
        when(walletResult.next()).thenReturn(true);
        when(walletResult.getLong("balance_pt")).thenReturn(1000L);
        when(walletResult.getLong("reserved_pt")).thenReturn(0L);
        when(walletResult.getLong("budget_pt")).thenReturn(500L);

        RdsMandateRepository.ReservationResult result = repository.reserve(draft(2000));

        assertEquals(RejectReason.BUDGET_EXCEEDED, result.rejectReason());
        verify(connection).rollback();
    }

    @Test
    void should_onlyLoadActiveUnexpiredIntentMandate() throws Exception {
        PreparedStatement snapshotStatement = org.mockito.Mockito.mock(PreparedStatement.class);
        ResultSet snapshotResult = org.mockito.Mockito.mock(ResultSet.class);
        when(connection.prepareStatement(anyString())).thenReturn(snapshotStatement);
        when(snapshotStatement.executeQuery()).thenReturn(snapshotResult);
        when(snapshotResult.next()).thenReturn(false);

        repository.findSnapshot("USER-1");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareStatement(sql.capture());
        assertTrue(sql.getValue().contains("i.status = 'ACTIVE'"));
        assertTrue(sql.getValue().contains("i.expiry > CURRENT_TIMESTAMP"));
    }

    private void prepareStatements() throws Exception {
        when(connection.prepareStatement(anyString()))
                .thenReturn(duplicateStatement, walletStatement, updateStatement, insertStatement);
        when(duplicateStatement.executeQuery()).thenReturn(duplicateResult);
        when(walletStatement.executeQuery()).thenReturn(walletResult);
    }

    private ExecutionDraft draft(long totalPt) {
        return new ExecutionDraft(
                "EXEC-1",
                "CAND-1",
                "ai-order-EXEC-1",
                "USER-1",
                "INTENT-1",
                "STORE-1",
                List.of(new CartItem("ITEM-1", "カレー", 1000, 2, "curry")),
                totalPt,
                "TRACE-1");
    }
}