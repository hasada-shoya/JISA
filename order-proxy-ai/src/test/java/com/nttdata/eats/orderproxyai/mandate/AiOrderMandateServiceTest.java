package com.nttdata.eats.orderproxyai.mandate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderproxyai.catalog.RdsCatalogReadClient;
import com.nttdata.eats.orderproxyai.catalog.RdsCatalogReadClient.CatalogMenuItem;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.ExecuteResponse;
import com.nttdata.eats.orderproxyai.mandate.AiOrderDtos.CandidateRequest;
import com.nttdata.eats.orderproxyai.mandate.CartMandateStore.CartCandidate;
import com.nttdata.eats.orderproxyai.mandate.CartMandateStore.CartItem;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.ConsumerPolicy;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.IntentMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.PaymentMandate;
import com.nttdata.eats.orderproxyai.mandate.RdsMandateRepository.MandateSnapshot;
import com.nttdata.eats.orderproxyai.mandate.RdsMandateRepository.ReservationResult;
import com.nttdata.eats.orderproxyai.order.OrderInfoClient;
import com.nttdata.eats.orderproxyai.order.OrderInfoClient.OrderSubmission;
import com.nttdata.eats.orderproxyai.order.OrderInfoClientException;
import com.nttdata.eats.orderproxyai.order.OrderInfoClientException.Outcome;
import com.nttdata.eats.orderproxyai.bedrock.BedrockClient;
import com.nttdata.eats.orderproxyai.ai.service.InputGuardService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AiOrderMandateServiceTest {

    @Mock private RdsMandateRepository mandateRepository;
    @Mock private CartMandateStore cartMandateStore;
    @Mock private RdsCatalogReadClient catalogReadClient;
    @Mock private OrderInfoClient orderInfoClient;
        @Mock private BedrockClient bedrockClient;
        @Mock private InputGuardService inputGuardService;

    private AiOrderMandateService service;

    @BeforeEach
    void setUp() {
        service = new AiOrderMandateService(
                mandateRepository,
                cartMandateStore,
                catalogReadClient,
                new MandateValidationService(),
                orderInfoClient,
                bedrockClient,
                inputGuardService,
                new ObjectMapper(),
                30);
    }

    @Test
    void should_notCauseSideEffects_whenCandidateDoesNotExist() {
                when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(cartMandateStore.find("USER-1", "CAND-404")).thenReturn(Optional.empty());

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-404", true);

        assertEquals("REJECTED", response.status());
        assertEquals("CANDIDATE_NOT_FOUND", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_notCauseSideEffects_whenAuthoritativePriceChanged() {
        CartCandidate candidate = candidate();
        when(cartMandateStore.find("USER-1", "CAND-1")).thenReturn(Optional.of(candidate));
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-1"))
                .thenReturn(Optional.of(menu("ITEM-1", 1200, "curry")));

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("CANDIDATE_MISMATCH", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_rejectCandidate_whenStoredTotalWasChanged() {
        CartCandidate original = candidate();
        CartCandidate changed = new CartCandidate(
                original.candidateId(),
                original.ownerUserId(),
                original.merchantId(),
                original.items(),
                1,
                original.predictedDeliveryMinutes(),
                original.createdAt());
        when(cartMandateStore.find("USER-1", "CAND-1")).thenReturn(Optional.of(changed));
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-1"))
                .thenReturn(Optional.of(menu("ITEM-1", 1000, "curry")));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-2"))
                .thenReturn(Optional.of(menu("ITEM-2", 500, "drink")));

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("CANDIDATE_MISMATCH", response.rejectReason());
        verify(mandateRepository, never()).reserve(any());
    }

    @Test
    void should_executeAllItemsOnce_whenValidationSucceeds() {
        CartCandidate candidate = candidate();
        when(cartMandateStore.find("USER-1", "CAND-1")).thenReturn(Optional.of(candidate));
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-1"))
                .thenReturn(Optional.of(menu("ITEM-1", 1000, "curry")));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-2"))
                .thenReturn(Optional.of(menu("ITEM-2", 500, "drink")));
        when(mandateRepository.reserve(any()))
                .thenReturn(new ReservationResult(true, null, 3000));
        when(orderInfoClient.createOrder(any(OrderSubmission.class), anyString(), anyString()))
                .thenReturn("ORDER-1");
        when(mandateRepository.complete(anyString())).thenReturn(3000L);

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("EXECUTED", response.status());
        assertEquals(3000, response.walletAfter());
        ArgumentCaptor<OrderSubmission> submission = ArgumentCaptor.forClass(OrderSubmission.class);
        verify(orderInfoClient).createOrder(submission.capture(), anyString(), anyString());
        assertEquals(2, submission.getValue().items().size());
        verify(cartMandateStore).delete("USER-1", "CAND-1");
    }

    @Test
    void should_releaseReservation_whenOrderWasDefinitelyNotCreated() {
        CartCandidate candidate = candidate();
        when(cartMandateStore.find("USER-1", "CAND-1")).thenReturn(Optional.of(candidate));
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-1"))
                .thenReturn(Optional.of(menu("ITEM-1", 1000, "curry")));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-2"))
                .thenReturn(Optional.of(menu("ITEM-2", 500, "drink")));
        when(mandateRepository.reserve(any()))
                .thenReturn(new ReservationResult(true, null, 3000));
        when(orderInfoClient.createOrder(any(OrderSubmission.class), anyString(), anyString()))
                .thenThrow(new OrderInfoClientException(
                        "MSG-ORDER-001", "注文失敗", null, Outcome.NOT_CREATED));

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("ORDER_SERVICE_FAILED", response.rejectReason());
        verify(mandateRepository).rejectAndRelease(
                anyString(), org.mockito.ArgumentMatchers.eq(
                        MandateValidationService.RejectReason.ORDER_SERVICE_FAILED));
        verify(mandateRepository, never()).markCompensationRequired(anyString());
    }

    @Test
    void should_recordRejectionWithoutReservation_whenApprovalIsFalse() {
        prepareExecutableCandidate();

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", false);

        assertEquals("NOT_APPROVED", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
                verify(cartMandateStore).delete("USER-1", "CAND-1");
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_keepRejectedResult_whenCandidateCleanupFails() {
        prepareExecutableCandidate();
        doThrow(new IllegalStateException("redis unavailable"))
                .when(cartMandateStore).delete("USER-1", "CAND-1");

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", false);

        assertEquals("REJECTED", response.status());
        assertEquals("NOT_APPROVED", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(mandateRepository, never()).reserve(any());
    }

    @Test
    void should_keepExecutedResult_whenCandidateCleanupFails() {
        prepareExecutableCandidate();
        when(mandateRepository.reserve(any()))
                .thenReturn(new ReservationResult(true, null, 3000));
        when(orderInfoClient.createOrder(any(OrderSubmission.class), anyString(), anyString()))
                .thenReturn("ORDER-1");
        when(mandateRepository.complete(anyString())).thenReturn(3000L);
        doThrow(new IllegalStateException("redis unavailable"))
                .when(cartMandateStore).delete("USER-1", "CAND-1");

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("EXECUTED", response.status());
        assertEquals("ORDER-1", response.orderId());
        verify(mandateRepository).complete(anyString());
        verify(mandateRepository, never()).markCompensationRequired(anyString());
    }

    @Test
    void should_recordExpiredMandateRejection_whenExecutionIsAttempted() {
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.empty());
        when(mandateRepository.findActiveSnapshot("USER-1"))
                .thenReturn(Optional.of(expiredSnapshot()));
        when(cartMandateStore.find("USER-1", "CAND-1"))
                .thenReturn(Optional.of(candidate()));

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", true);

        assertEquals("MANDATE_EXPIRED", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(cartMandateStore).delete("USER-1", "CAND-1");
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_prioritizeNotApproved_whenMandateIsAlsoExpired() {
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.empty());
        when(mandateRepository.findActiveSnapshot("USER-1"))
                .thenReturn(Optional.of(expiredSnapshot()));
        when(cartMandateStore.find("USER-1", "CAND-1"))
                .thenReturn(Optional.of(candidate()));

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-1", false);

        assertEquals("NOT_APPROVED", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_prioritizeCandidateNotFound_whenMandateIsAlsoExpired() {
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.empty());
        when(mandateRepository.findActiveSnapshot("USER-1"))
                .thenReturn(Optional.of(expiredSnapshot()));
        when(cartMandateStore.find("USER-1", "CAND-404"))
                .thenReturn(Optional.empty());

        ExecuteResponse response = service.execute(
                "USER-1", "Bearer token", "CAND-404", true);

        assertEquals("CANDIDATE_NOT_FOUND", response.rejectReason());
        verify(mandateRepository).recordRejected(any());
        verify(mandateRepository, never()).reserve(any());
        verify(orderInfoClient, never()).createOrder(any(OrderSubmission.class), anyString(), anyString());
    }

    @Test
    void should_keepReservation_whenOrderOutcomeIsUnknown() {
        prepareExecutableCandidate();
        when(mandateRepository.reserve(any()))
                .thenReturn(new ReservationResult(true, null, 3000));
        when(orderInfoClient.createOrder(any(OrderSubmission.class), anyString(), anyString()))
                .thenThrow(new OrderInfoClientException(
                        "MSG-AIO-001", "注文結果不明", null, Outcome.UNKNOWN));

        assertThrows(OrderInfoClientException.class, () -> service.execute(
                "USER-1", "Bearer token", "CAND-1", true));

        verify(mandateRepository).markCompensationRequired(anyString());
        verify(mandateRepository, never()).rejectAndRelease(
                anyString(), any(MandateValidationService.RejectReason.class));
    }

    @Test
    void should_markCompensationRequired_whenSettlementFailsAfterOrderCreated() {
        prepareExecutableCandidate();
        when(mandateRepository.reserve(any()))
                .thenReturn(new ReservationResult(true, null, 3000));
        when(orderInfoClient.createOrder(any(OrderSubmission.class), anyString(), anyString()))
                .thenReturn("ORDER-1");
        when(mandateRepository.complete(anyString()))
                .thenThrow(new IllegalStateException("settlement failed"));

        assertThrows(IllegalStateException.class, () -> service.execute(
                "USER-1", "Bearer token", "CAND-1", true));

        verify(mandateRepository).markOrderCreated(anyString(), org.mockito.ArgumentMatchers.eq("ORDER-1"));
        verify(mandateRepository).markCompensationRequired(anyString());
    }

    @Test
    void should_saveCandidateUsingAuthoritativeCatalogValues() {
        when(inputGuardService.isProhibited("カレーが食べたい")).thenReturn(false);
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenus("カレーが食べたい", "STORE-1", 50))
                .thenReturn(List.of(menu("ITEM-1", 1000, "curry")));
        when(bedrockClient.invoke(anyString())).thenReturn(
                "{\"items\":[{\"itemId\":\"ITEM-1\",\"quantity\":2,\"unitPrice\":1}]}" );

        service.createCandidate(
                "USER-1", new CandidateRequest("カレーが食べたい", "STORE-1"));

        ArgumentCaptor<CartCandidate> saved = ArgumentCaptor.forClass(CartCandidate.class);
        verify(cartMandateStore).save(saved.capture());
        assertEquals(1000, saved.getValue().items().getFirst().unitPrice());
        assertEquals(2000, saved.getValue().totalPt());
    }

        @Test
        void should_searchAllMerchantMenus_whenNaturalLanguageDoesNotDirectlyMatch() {
                String prompt = "ボリュームのある食べ物と飲み物";
                when(inputGuardService.isProhibited(prompt)).thenReturn(false);
                when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
                when(catalogReadClient.findActiveMenus(prompt, "STORE-1", 50)).thenReturn(List.of());
                when(catalogReadClient.findActiveMenus("", "STORE-1", 50))
                                .thenReturn(List.of(menu("ITEM-1", 1000, "curry")));
                when(bedrockClient.invoke(anyString())).thenReturn(
                                "{\"items\":[{\"itemId\":\"ITEM-1\",\"quantity\":1}]}" );

                service.createCandidate("USER-1", new CandidateRequest(prompt, "STORE-1"));

                verify(bedrockClient).invoke(anyString());
                verify(cartMandateStore).save(any());
        }

    @Test
    void should_notSaveCandidate_whenBedrockReturnsUnknownItem() {
        when(inputGuardService.isProhibited("カレーが食べたい")).thenReturn(false);
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenus("カレーが食べたい", "STORE-1", 50))
                .thenReturn(List.of(menu("ITEM-1", 1000, "curry")));
        when(bedrockClient.invoke(anyString())).thenReturn(
                "{\"items\":[{\"itemId\":\"UNKNOWN\",\"quantity\":1}]}" );

        assertThrows(RuntimeException.class, () -> service.createCandidate(
                "USER-1", new CandidateRequest("カレーが食べたい", "STORE-1")));

        verify(cartMandateStore, never()).save(any());
    }

    private CartCandidate candidate() {
        return new CartCandidate(
                "CAND-1",
                "USER-1",
                "STORE-1",
                List.of(
                        new CartItem("ITEM-1", "カレー", 1000, 1, "curry"),
                        new CartItem("ITEM-2", "飲料", 500, 2, "drink")),
                2000,
                30,
                OffsetDateTime.now());
    }

    private void prepareExecutableCandidate() {
        when(cartMandateStore.find("USER-1", "CAND-1")).thenReturn(Optional.of(candidate()));
        when(mandateRepository.findSnapshot("USER-1")).thenReturn(Optional.of(snapshot()));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-1"))
                .thenReturn(Optional.of(menu("ITEM-1", 1000, "curry")));
        when(catalogReadClient.findActiveMenu("STORE-1", "ITEM-2"))
                .thenReturn(Optional.of(menu("ITEM-2", 500, "drink")));
    }

    private MandateSnapshot snapshot() {
        return new MandateSnapshot(
                "INTENT-1",
                new IntentMandate(
                        5000,
                        Set.of("STORE-1"),
                        Set.of("curry", "drink"),
                        OffsetDateTime.now().plusHours(1),
                        Set.of("assemble_cart", "authorize_payment")),
                new PaymentMandate(0, 5000, 5000),
                new ConsumerPolicy(LocalDate.of(1990, 1, 1), true));
    }

    private MandateSnapshot expiredSnapshot() {
        return new MandateSnapshot(
                "INTENT-1",
                new IntentMandate(
                        5000,
                        Set.of("STORE-1"),
                        Set.of("curry", "drink"),
                        OffsetDateTime.now().minusMinutes(1),
                        Set.of("assemble_cart", "authorize_payment")),
                new PaymentMandate(0, 5000, 5000),
                new ConsumerPolicy(LocalDate.of(1990, 1, 1), true));
    }

    private CatalogMenuItem menu(String itemId, long unitPrice, String category) {
        return new CatalogMenuItem(
                itemId,
                "商品",
                unitPrice,
                category,
                10,
                "STORE-1",
                "店舗",
                "住所");
    }
}