package com.nttdata.eats.deliveryselection.selection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.nttdata.eats.deliveryselection.selection.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryselection.selection.entity.CourierLocationEntity;
import com.nttdata.eats.deliveryselection.selection.entity.OrderEntity;
import com.nttdata.eats.deliveryselection.selection.entity.UserEntity;
import com.nttdata.eats.deliveryselection.selection.repository.CourierDeliveryStats;
import com.nttdata.eats.deliveryselection.selection.repository.CourierLocationRepository;
import com.nttdata.eats.deliveryselection.selection.repository.CourierPendingCandidateStats;
import com.nttdata.eats.deliveryselection.selection.repository.DeliveryCandidateRepository;
import com.nttdata.eats.deliveryselection.selection.repository.OrderRepository;
import com.nttdata.eats.deliveryselection.selection.repository.UserRepository;
import com.nttdata.eats.deliveryselection.sqs.DeliverySelectionMessage;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.RedisTemplate;

/**
 * DefaultDeliverySelectionService 単体テスト。
 */
@ExtendWith(MockitoExtension.class)
class DefaultDeliverySelectionServiceTest {

    @Mock
    private DeliveryCandidateRepository candidateRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CourierLocationRepository courierLocationRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @InjectMocks
    private DefaultDeliverySelectionService target;

    @BeforeEach
    void setUpOrderLock() {
        lenient().when(orderRepository.findByOrderIdForUpdate(anyString()))
                .thenAnswer(invocation -> Optional.of(buildOrder(invocation.getArgument(0), "DELIVERY_SELECTION_IN_PROGRESS")));
        lenient().when(userRepository.findCourierByUserIdForUpdate(anyString()))
            .thenAnswer(invocation -> Optional.of(buildCourier(invocation.getArgument(0))));
    }

    // --------- 正常系 ---------

    @Test
    @DisplayName("UT-REQ-010-DS-SVC-016: should_ignoreSelectionRequest_when_orderIsAlreadyCancelled")
    void should_ignoreSelectionRequest_when_orderIsAlreadyCancelled() {
        when(orderRepository.findByOrderIdForUpdate("order-cancelled"))
                .thenReturn(Optional.of(buildOrder("order-cancelled", "USER_CANCELLED")));

        target.processSelectionRequest(buildMessage("order-cancelled", "req-cancelled"));

        verify(candidateRepository, never()).saveAll(any());
        verify(userRepository, never()).findByRoleAndIsActiveTrue(anyString());
    }

    /**
     * UT-REQ-010-DS-SVC-001: 候補配達員が複数いる場合、進行中配達数が少ない順に最大3人を選定し
     * delivery_candidates に登録できること。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-SVC-001: should_saveCandidates_when_activeCouriersExist")
    void testSelectCouriers_Success_ThreeCandidates() {
        // 稼働中配達員 4 人を用意
        UserEntity courier1 = buildCourier("courier-001");
        UserEntity courier2 = buildCourier("courier-002");
        UserEntity courier3 = buildCourier("courier-003");
        UserEntity courier4 = buildCourier("courier-004");
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
                .thenReturn(List.of(courier1, courier2, courier3, courier4));

        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.658, 139.701),
            buildLocation("courier-002", 35.658, 139.701),
            buildLocation("courier-003", 35.658, 139.701),
            buildLocation("courier-004", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of(
            buildStats("courier-001", 2L), buildStats("courier-002", 0L),
            buildStats("courier-003", 1L), buildStats("courier-004", 3L)));

        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        DeliverySelectionMessage message = buildMessage("order-001", "req-001");
        target.processSelectionRequest(message);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());

        List<DeliveryCandidateEntity> saved = captor.getValue();
        // 候補数: 3人（courier-004 は上限到達で除外）
        assertThat(saved).hasSize(3);
        // 同距離・最終配達完了時刻同値のため配達員ID昇順で rank が付与されること
        assertThat(saved.get(0).getCourierUserId()).isEqualTo("courier-001");
        assertThat(saved.get(0).getRank()).isEqualTo(1);
        assertThat(saved.get(1).getCourierUserId()).isEqualTo("courier-002");
        assertThat(saved.get(1).getRank()).isEqualTo(2);
        assertThat(saved.get(2).getCourierUserId()).isEqualTo("courier-003");
        assertThat(saved.get(2).getRank()).isEqualTo(3);
        // selectionStatus が CANDIDATE であること
        saved.forEach(e -> assertThat(e.getSelectionStatus()).isEqualTo("CANDIDATE"));
        verify(redisTemplate).delete("delivery:courier:courier-002");
        verify(redisTemplate).delete("delivery:courier:courier-003");
        verify(redisTemplate).delete("delivery:courier:courier-001");
    }

        @Test
        @DisplayName("UT-REQ-006-DS-SVC-001: should_continue_when_cacheInvalidationFails")
        void should_continue_when_cacheInvalidationFails() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(redisTemplate.delete("delivery:courier:courier-001"))
            .thenThrow(new IllegalStateException("Redis unavailable"));

        target.processSelectionRequest(buildMessage("order-cache", "req-cache"));

        verify(candidateRepository).saveAll(any());
        verify(redisTemplate).delete("delivery:courier:courier-001");
        }

    /**
     * UT-REQ-010-DS-SVC-002: 稼働中配達員が4人以上でも最大3人に絞られること。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-SVC-002: should_limitCandidates_to_three_when_manyActiveCouriersExist")
    void testSelectCouriers_Success_LimitToThree() {
        List<UserEntity> couriers = List.of(
                buildCourier("c-001"), buildCourier("c-002"),
                buildCourier("c-003"), buildCourier("c-004"), buildCourier("c-005"));
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(couriers);
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(couriers.stream()
            .map(courier -> buildLocation(courier.getUserId(), 35.658, 139.701)).toList());
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-002", "req-002"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(3);
    }

    // --------- 異常系 ---------

    /**
     * UT-REQ-010-DS-SVC-003: 稼働中配達員がいない場合、delivery_candidates に登録されないこと。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-SVC-003: should_notSaveCandidates_when_noActiveCouriers")
    void testSelectCouriers_Failure_NoActiveCouriers() {
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(Collections.emptyList());

        DeliverySelectionService.SelectionResult result =
            target.processSelectionRequest(buildMessage("order-003", "req-003"));

        verify(candidateRepository, never()).saveAll(any());
        assertThat(result).isEqualTo(DeliverySelectionService.SelectionResult.NO_CANDIDATE);
    }

    /**
     * UT-REQ-010-DS-SVC-004: 全配達員が進行中配達数上限（3件）に達している場合、
     * 候補が0件となり delivery_candidates に登録されないこと。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-SVC-004: should_notSaveCandidates_when_allCouriersAtCapacity")
    void testSelectCouriers_Failure_AllAtCapacity() {
        UserEntity courier1 = buildCourier("courier-001");
        UserEntity courier2 = buildCourier("courier-002");
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
                .thenReturn(List.of(courier1, courier2));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.658, 139.701),
            buildLocation("courier-002", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of(
            buildStats("courier-001", 3L), buildStats("courier-002", 3L)));

        DeliverySelectionService.SelectionResult result =
            target.processSelectionRequest(buildMessage("order-004", "req-004"));

        verify(candidateRepository, never()).saveAll(any());
        assertThat(result).isEqualTo(DeliverySelectionService.SelectionResult.NO_CANDIDATE);
    }

    @Test
    @DisplayName("UT-REQ-010-DS-SVC-006: should_retryWithoutResult_when_courierQueryFails")
    void should_retryWithoutResult_when_courierQueryFails() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
                .thenThrow(new DataAccessResourceFailureException("DB unavailable"));

        assertThatThrownBy(() -> target.processSelectionRequest(buildMessage("order-005", "req-005")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("配達員取得に失敗");

        verify(candidateRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("UT-REQ-010-DS-SVC-007: should_ignore_when_selectionRequestAlreadyProcessed")
    void should_ignore_when_selectionRequestAlreadyProcessed() {
        when(candidateRepository.existsBySelectionRequestId("req-006")).thenReturn(true);

        target.processSelectionRequest(buildMessage("order-006", "req-006"));

        verifyNoInteractions(userRepository, orderRepository);
        verify(candidateRepository, never()).saveAll(any());
    }

    /**
     * UT-REQ-010-DS-SVC-005: orderId と selectionRequestId が候補エンティティに正しく設定されること。
     */
    @Test
    @DisplayName("UT-REQ-010-DS-SVC-005: should_setCorrctOrderIdAndSelectionRequestId_in_candidates")
    void testSelectCouriers_Success_CorrectIds() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
                .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-XYZ", "req-XYZ"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());

        DeliveryCandidateEntity entity = captor.getValue().get(0);
        assertThat(entity.getOrderId()).isEqualTo("order-XYZ");
        assertThat(entity.getSelectionRequestId()).isEqualTo("req-XYZ");
        assertThat(entity.getCreatedAt()).isNotNull();
        assertThat(entity.getCandidateDistanceKm()).isPositive();
        assertThat(entity.getEstimatedPickupTravelSeconds()).isZero();
        assertThat(entity.getEstimatedDeliveryTravelSeconds()).isPositive();
        assertThat(entity.getEstimatedPickupTravelSeconds())
            .isNotEqualTo(entity.getEstimatedDeliveryTravelSeconds());
    }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-008: should_excludeCourier_when_locationIsMissing")
        void should_excludeCourier_when_locationIsMissing() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of());
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());

        DeliverySelectionService.SelectionResult result =
            target.processSelectionRequest(buildMessage("order-008", "req-008"));

        verify(candidateRepository, never()).saveAll(any());
        assertThat(result).isEqualTo(DeliverySelectionService.SelectionResult.NO_CANDIDATE);
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-009: should_excludeCourier_when_pickupDistanceExceedsMaxPickupDistance")
        void should_excludeCourier_when_pickupDistanceExceedsMaxPickupDistance() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.758, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());

        DeliverySelectionService.SelectionResult result =
            target.processSelectionRequest(buildMessage("order-009", "req-009"));

        verify(candidateRepository, never()).saveAll(any());
        assertThat(result).isEqualTo(DeliverySelectionService.SelectionResult.NO_CANDIDATE);
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-010: should_rankByPickupDistance_beforeLoad")
        void should_rankByPickupDistance_beforeLoad() {
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(List.of(
            buildCourier("near-busy"), buildCourier("far-idle")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("near-busy", 35.658, 139.701),
            buildLocation("far-idle", 35.680, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of(
            buildStats("near-busy", 2L), buildStats("far-idle", 0L)));
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-010", "req-010"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(DeliveryCandidateEntity::getCourierUserId)
            .containsExactly("near-busy", "far-idle");
        verify(courierLocationRepository, times(1)).findByCourierUserIdIn(any());
        verify(orderRepository, times(1)).findDeliveryStats(any());
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-017: should_excludeCourier_when_pendingCandidateLimitReached")
        void should_excludeCourier_when_pendingCandidateLimitReached() {
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(List.of(
            buildCourier("at-pending-limit"), buildCourier("available")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("at-pending-limit", 35.658, 139.701),
            buildLocation("available", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(candidateRepository.findPendingCandidateStats(any())).thenReturn(List.of(
            buildPendingStats("at-pending-limit", 3L)));

        target.processSelectionRequest(buildMessage("order-017", "req-017"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(DeliveryCandidateEntity::getCourierUserId)
            .containsExactly("available");
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-011: should_retryWithoutResult_when_locationQueryFails")
        void should_retryWithoutResult_when_locationQueryFails() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any()))
            .thenThrow(new DataAccessResourceFailureException("DB unavailable"));

        assertThatThrownBy(() -> target.processSelectionRequest(buildMessage("order-011", "req-011")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("配達員位置の取得に失敗");

        verify(candidateRepository, never()).saveAll(any());
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-012: should_rankNeverDelivered_thenOldestCompletion_whenDistanceAndLoadTie")
        void should_rankNeverDelivered_thenOldestCompletion_whenDistanceAndLoadTie() {
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(List.of(
            buildCourier("recent"), buildCourier("never"), buildCourier("old")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("recent", 35.658, 139.701),
            buildLocation("never", 35.658, 139.701),
            buildLocation("old", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of(
            buildStats("recent", 0L, java.time.LocalDateTime.of(2026, 8, 10, 12, 0)),
            buildStats("old", 0L, java.time.LocalDateTime.of(2026, 8, 9, 12, 0))));
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-012", "req-012"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(DeliveryCandidateEntity::getCourierUserId)
            .containsExactly("never", "old", "recent");
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-013: should_includeCourier_when_pickupDistanceEqualsThreshold")
        void should_includeCourier_when_pickupDistanceEqualsThreshold() {
        double courierLatitude = 35.7;
        double thresholdKm = DistanceCalculator.calculateKm(
            courierLatitude, 139.701, 35.658, 139.701);
        org.springframework.test.util.ReflectionTestUtils.setField(
            target, "maxPickupDistanceKm", thresholdKm);
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", courierLatitude, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-013", "req-013"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-014: should_rankByCourierId_whenOtherConditionsTie")
        void should_rankByCourierId_whenOtherConditionsTie() {
        when(userRepository.findByRoleAndIsActiveTrue("courier")).thenReturn(List.of(
            buildCourier("courier-z"), buildCourier("courier-a")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-z", 35.658, 139.701),
            buildLocation("courier-a", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any())).thenReturn(List.of());
        when(candidateRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        target.processSelectionRequest(buildMessage("order-014", "req-014"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DeliveryCandidateEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(candidateRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(DeliveryCandidateEntity::getCourierUserId)
            .containsExactly("courier-a", "courier-z");
        }

        @Test
        @DisplayName("UT-REQ-010-DS-SVC-015: should_retryWithoutResult_when_deliveryStatsQueryFails")
        void should_retryWithoutResult_when_deliveryStatsQueryFails() {
        when(userRepository.findByRoleAndIsActiveTrue("courier"))
            .thenReturn(List.of(buildCourier("courier-001")));
        when(courierLocationRepository.findByCourierUserIdIn(any())).thenReturn(List.of(
            buildLocation("courier-001", 35.658, 139.701)));
        when(orderRepository.findDeliveryStats(any()))
            .thenThrow(new DataAccessResourceFailureException("DB unavailable"));

        assertThatThrownBy(() -> target.processSelectionRequest(buildMessage("order-015", "req-015")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("配達員負荷の取得に失敗");

        verify(candidateRepository, never()).saveAll(any());
        }

    // --------- ヘルパー ---------

    private OrderEntity buildOrder(String orderId, String status) {
        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus(status);
        return order;
    }

    private UserEntity buildCourier(String userId) {
        UserEntity u = new UserEntity();
        u.setUserId(userId);
        u.setRole("courier");
        u.setActive(true);
        return u;
    }

    private CourierLocationEntity buildLocation(String courierId, double latitude, double longitude) {
        CourierLocationEntity location = new CourierLocationEntity();
        location.setCourierUserId(courierId);
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        return location;
    }

    private CourierDeliveryStats buildStats(String courierId, long activeCount) {
        return buildStats(courierId, activeCount, null);
        }

        private CourierDeliveryStats buildStats(
            String courierId, long activeCount, java.time.LocalDateTime lastDeliveredAt) {
        return new CourierDeliveryStats() {
            @Override
            public String getCourierId() { return courierId; }

            @Override
            public Long getActiveCount() { return activeCount; }

            @Override
            public java.time.LocalDateTime getLastDeliveredAt() { return lastDeliveredAt; }
        };
    }

    private CourierPendingCandidateStats buildPendingStats(String courierId, long pendingCount) {
        return new CourierPendingCandidateStats() {
            @Override
            public String getCourierId() { return courierId; }

            @Override
            public Long getPendingCount() { return pendingCount; }
        };
    }

    private DeliverySelectionMessage buildMessage(String orderId, String requestId) {
        return new DeliverySelectionMessage(
                orderId, requestId,
                "東京都渋谷区1-1-1", 35.658, 139.701,
                "東京都新宿区2-2-2", 35.689, 139.692,
                List.of(new DeliverySelectionMessage.OrderItem("P-001", "ラーメン", 2)),
                "2026-07-31T10:00:00");
    }
}
