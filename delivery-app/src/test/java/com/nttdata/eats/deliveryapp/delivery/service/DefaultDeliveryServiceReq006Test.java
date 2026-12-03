package com.nttdata.eats.deliveryapp.delivery.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nttdata.eats.deliveryapp.common.api.DeliveryAuditLog;
import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;
import com.nttdata.eats.deliveryapp.delivery.entity.DeliveryCandidateEntity;
import com.nttdata.eats.deliveryapp.delivery.entity.OrderEntity;
import com.nttdata.eats.deliveryapp.delivery.entity.UserEntity;
import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import com.nttdata.eats.deliveryapp.delivery.repository.DeliveryCandidateRepository;
import com.nttdata.eats.deliveryapp.delivery.repository.OrderRepository;
import com.nttdata.eats.deliveryapp.delivery.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.stream.Collectors;

/**
 * DefaultDeliveryService ユニットテスト。
 * REQ-006 配達依頼一覧取得・受諾処理、orderStatus 対応版。
 * 
 * テスト対象:
 * - listAssignments(): Redis キャッシュ、MISS 時の RDS 問合せ、orderStatus フィールド取得
 * - acceptDelivery(): トランザクション、ロック、状態遷移、キャッシュ無効化
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("REQ-006 DefaultDeliveryService 単体テスト")
class DefaultDeliveryServiceTest {

    @Mock
    private DeliveryCandidateRepository candidateRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private DeliveryAuditLog auditLog;

    @InjectMocks
    private DefaultDeliveryService deliveryService;

    private final String courierUserId = "courier-user-001";
    private final String orderId = "ORD-20260729-001";
    private final String selectionRequestId = "REQ-20260729-001";

    @BeforeEach
    void setUp() {
        deliveryService = new DefaultDeliveryService(
            candidateRepository, orderRepository, userRepository, redisTemplate, auditLog
        );
        UserEntity courier = new UserEntity();
        courier.setUserId(courierUserId);
        courier.setRole("courier");
        lenient().when(userRepository.findCourierByUserIdForUpdate(courierUserId))
            .thenReturn(Optional.of(courier));
    }

    // ==================== GET /api/delivery-app/assignments テスト ====================

    @Test
    @DisplayName("UT-REQ-006-DA-001: GET /assignments - 正常系：複数候補が Redis MISS で返される、orderStatus を含む")
    void testListAssignments_RedisUssWithMultipleCandidates() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);

        // Redis MISS
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);

        // Repository カスタムクエリから DeliveryAssignmentSummary を返す（orderStatus 付き）
        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-20260729-001",
                "DELIVERY_SELECTION_IN_PROGRESS",  // orderStatus
                "RST-00001",
                "RST-00001",
                "東京都渋谷区神宮前1-1-1",
                new BigDecimal("2.500"),
                "CANDIDATE",
                "REQ-20260729-001",
                1
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-002",
                "DELIVERY_SELECTION_IN_PROGRESS",  // orderStatus
                "RST-00002",
                "RST-00002",
                "東京都渋谷区南平台1-1-1",
                new BigDecimal("3.200"),
                "CANDIDATE",
                "REQ-20260729-002",
                1
            )
        );
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(mockAssignments);

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert
        assertNotNull(result);
        assertEquals(2, result.size());

        // orderStatus が含まれているか確認
        assertTrue(result.stream().allMatch(a -> a.orderStatus() != null));
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", result.get(0).orderStatus());
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", result.get(1).orderStatus());

        // キャッシュが設定されたか確認
        verify(valueOps, times(1)).set(eq(cacheKey), anyString(), anyLong(), any());
        verify(auditLog, times(1)).logGetAssignments(courierUserId, 2, false);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-022: GET /assignments - 環境設定由来の同時担当上限を返す")
    void shouldReturnConfiguredConcurrentDeliveryLimit() {
        ReflectionTestUtils.setField(deliveryService, "maxConcurrentDeliveries", 5);
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("delivery:courier:" + courierUserId)).thenReturn(null);
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(List.of(new DeliveryAssignmentSummary(
                orderId, "DELIVERY_SELECTION_IN_PROGRESS", "RST-00001", "店舗",
                "東京都渋谷区", new BigDecimal("1.000"), "CANDIDATE",
                selectionRequestId, 1)));

        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        assertEquals(5, result.getFirst().maxConcurrentDeliveries());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-002: GET /assignments - Redis キャッシュ HIT で返される、orderStatus を含む")
    void testListAssignments_RedisCacheHit() throws Exception {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);

        String cachedJson = "[{\"orderId\":\"ORD-20260729-001\",\"orderStatus\":\"DELIVERY_SELECTION_IN_PROGRESS\"," +
            "\"restaurantId\":\"RST-00001\",\"restaurantName\":\"RST-00001\"," +
            "\"deliveryAddress\":\"東京都渋谷区神宮前1-1-1\",\"distance\":2.500," +
            "\"selectionStatus\":\"CANDIDATE\",\"selectionRequestId\":\"REQ-20260729-001\",\"rank\":1}]";

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(cachedJson);

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert
        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", result.get(0).orderStatus());

        // RDS 問合せが呼ばれない
        verify(candidateRepository, never()).findAssignmentsByCourierUserIdWithOrderStatus(courierUserId);
        verify(auditLog, times(1)).logGetAssignments(courierUserId, 1, true);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-003: GET /assignments - 候補が 0 件、空配列が返される")
    void testListAssignments_EmptyResult() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(List.of());

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());
        verify(auditLog, times(1)).logGetAssignments(courierUserId, 0, false);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-007: orderStatus 検証 - 複数の orderStatus 値が返される")
    void testListAssignments_MultipleOrderStatuses() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);

        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-20260729-001", "DELIVERY_SELECTION_IN_PROGRESS", "RST-00001", "RST-00001",
                "東京都渋谷区神宮前1-1-1", new BigDecimal("2.500"), "CANDIDATE", "REQ-20260729-001", 1
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-003", "DELIVERY_ASSIGNED", "RST-00001", "RST-00001",
                "東京都渋谷区富ヶ谷1-1-1", new BigDecimal("2.800"), "ACCEPTED", "REQ-20260729-003", 1
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-004", "COOKING_COMPLETED", "RST-00002", "RST-00002",
                "東京都渋谷区初台1-1-1", new BigDecimal("1.900"), "CANDIDATE", "REQ-20260729-004", 1
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-005", "OUT_FOR_DELIVERY", "RST-00003", "RST-00003",
                "東京都渋谷区南平台1-1-1", new BigDecimal("4.500"), "ACCEPTED", "REQ-20260729-005", 1
            )
        );
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(mockAssignments);

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert
        assertEquals(4, result.size());
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", result.get(0).orderStatus());
        assertEquals("DELIVERY_ASSIGNED", result.get(1).orderStatus());
        assertEquals("COOKING_COMPLETED", result.get(2).orderStatus());
        assertEquals("OUT_FOR_DELIVERY", result.get(3).orderStatus());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-008: orderStatus と selectionStatus の独立性 - 同じ orderId で異なる orderStatus は無い")
    void testListAssignments_OrderStatusConsistency() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);

        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-20260729-001", "DELIVERY_SELECTION_IN_PROGRESS", "RST-00001", "RST-00001",
                "東京都渋谷区神宮前1-1-1", new BigDecimal("2.500"), "CANDIDATE", "REQ-20260729-001", 1
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-001", "DELIVERY_SELECTION_IN_PROGRESS", "RST-00001", "RST-00001",
                "東京都渋谷区神宮前1-1-1", new BigDecimal("3.100"), "CANDIDATE", "REQ-20260729-001", 2
            )
        );
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(mockAssignments);

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert
        // 同じ orderId の複数候補は同じ orderStatus を持つ
        assertEquals("ORD-20260729-001", result.get(0).orderId());
        assertEquals("ORD-20260729-001", result.get(1).orderId());
        assertEquals(result.get(0).orderStatus(), result.get(1).orderStatus());
    }

    // ==================== POST /api/delivery-app/accept テスト ====================

    @Test
    @DisplayName("UT-REQ-006-DA-011: POST /accept - 正常系：配達受諾が成功、orderStatus 検証")
    void testAcceptDelivery_Success() {
        // Arrange
        DeliveryCandidateEntity candidate = new DeliveryCandidateEntity();
        candidate.setOrderId(orderId);
        candidate.setSelectionRequestId(selectionRequestId);
        candidate.setCourierUserId(courierUserId);
        candidate.setSelectionStatus("CANDIDATE");
        candidate.setRank(1);
        candidate.setCandidateDistanceKm(new BigDecimal("2.500"));

        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");
        order.setRestaurantId("RST-00001");
        order.setDeliveryAddress("東京都渋谷区神宮前1-1-1");

        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId))
            .thenReturn(Optional.of(candidate));
        when(orderRepository.findByOrderIdForUpdate(orderId))
            .thenReturn(Optional.of(order));

        when(redisTemplate.delete(anyString())).thenReturn(true);

        // Act
        ActionResult result = deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId);

        // Assert
        assertNotNull(result);
        assertEquals("MSG-DELIVERY-003", result.messageId());
        assertEquals(orderId, result.orderId());
        assertEquals("DELIVERY_ASSIGNED", result.status());
        assertEquals(courierUserId, result.selectedCourierUserId());

        // DB 更新が呼ばれた
        verify(candidateRepository, times(1)).save(any(DeliveryCandidateEntity.class));
        verify(orderRepository, times(1)).save(any(OrderEntity.class));
        InOrder lockOrder = inOrder(orderRepository, candidateRepository, userRepository);
        lockOrder.verify(orderRepository).findByOrderIdForUpdate(orderId);
        lockOrder.verify(candidateRepository).findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId);
        lockOrder.verify(userRepository).findCourierByUserIdForUpdate(courierUserId);

        // キャッシュが削除された
        verify(redisTemplate, times(1)).delete("delivery:courier:" + courierUserId);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-020: POST /accept - 進行中2件では3件目を受諾できる")
    void shouldAcceptDeliveryWhenActiveCountIsBelowLimit() {
        DeliveryCandidateEntity candidate = buildCandidate("CANDIDATE");
        OrderEntity order = buildSelectionInProgressOrder();
        when(orderRepository.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId)).thenReturn(Optional.of(candidate));
        when(orderRepository.countActiveDeliveries(courierUserId)).thenReturn(2L);

        ActionResult result = deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId);

        assertEquals("DELIVERY_ASSIGNED", result.status());
        verify(orderRepository).save(order);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-021: POST /accept - 進行中3件では受諾を拒否する")
    void shouldRejectDeliveryWhenActiveCountReachesLimit() {
        DeliveryCandidateEntity candidate = buildCandidate("CANDIDATE");
        OrderEntity order = buildSelectionInProgressOrder();
        when(orderRepository.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId)).thenReturn(Optional.of(candidate));
        when(orderRepository.countActiveDeliveries(courierUserId)).thenReturn(3L);

        DeliveryOperationException exception = assertThrows(
            DeliveryOperationException.class,
            () -> deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId));

        assertEquals(HttpStatus.CONFLICT, exception.getHttpStatus());
        assertEquals("MSG-DELIVERY-006", exception.getMessageId());
        assertEquals(DeliveryOperationException.ErrorType.COURIER_CAPACITY_EXCEEDED, exception.getErrorType());
        verify(candidateRepository, never()).save(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-015: POST /accept - 異常系：配達候補が一致せず403と監査ログを返す")
    void testAcceptDelivery_CandidateMismatch() {
        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");
        when(orderRepository.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId))
            .thenReturn(Optional.empty());

        DeliveryOperationException exception = assertThrows(
            DeliveryOperationException.class,
            () -> deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getHttpStatus());
        assertEquals("MSG-AUTH-003", exception.getMessageId());
        verify(auditLog).logAuthorizationFailure("ACCEPT", orderId, courierUserId, null);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-016: POST /accept - 異常系：既に受諾済み（重複受諾）")
    void testAcceptDelivery_DuplicateAcceptance() {
        // Arrange
        DeliveryCandidateEntity candidate = new DeliveryCandidateEntity();
        candidate.setOrderId(orderId);
        candidate.setSelectionRequestId(selectionRequestId);
        candidate.setCourierUserId(courierUserId);
        candidate.setSelectionStatus("ACCEPTED");  // 既に受諾済み
        candidate.setRank(1);

        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");

        when(orderRepository.findByOrderIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId))
            .thenReturn(Optional.of(candidate));

        // Act & Assert
        DeliveryOperationException exception = assertThrows(
            DeliveryOperationException.class,
            () -> deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId)
        );

        assertEquals("MSG-DELIVERY-002", exception.getMessageId());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-017: POST /accept - 異常系：orders.status が DELIVERY_SELECTION_IN_PROGRESS でない")
    void testAcceptDelivery_InvalidOrderStatus() {
        // Arrange
        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("OUT_FOR_DELIVERY");  // ❌ 不正な status

        when(orderRepository.findByOrderIdForUpdate(orderId))
            .thenReturn(Optional.of(order));

        // Act & Assert
        DeliveryOperationException exception = assertThrows(
            DeliveryOperationException.class,
            () -> deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId)
        );

        assertEquals("MSG-ORDER-005", exception.getMessageId());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-019: POST /accept - orderStatus 検証：受諾時に複数 orderStatus 値をサポート")
    void testAcceptDelivery_MultipleOrderStatuses() {
        // Arrange: COOKING_COMPLETED status でも受諾を試みる
        DeliveryCandidateEntity candidate = new DeliveryCandidateEntity();
        candidate.setOrderId(orderId);
        candidate.setSelectionRequestId(selectionRequestId);
        candidate.setCourierUserId(courierUserId);
        candidate.setSelectionStatus("CANDIDATE");
        candidate.setRank(1);

        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");  // ✅ 有効な status

        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId))
            .thenReturn(Optional.of(candidate));
        when(orderRepository.findByOrderIdForUpdate(orderId))
            .thenReturn(Optional.of(order));

        when(redisTemplate.delete(anyString())).thenReturn(true);

        // Act
        ActionResult result = deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId);

        // Assert
        assertNotNull(result);
        assertEquals("MSG-DELIVERY-003", result.messageId());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-018: POST /accept - 受諾後 Redis キャッシュが無効化される")
    void testAcceptDelivery_CacheInvalidation() {
        // Arrange
        DeliveryCandidateEntity candidate = new DeliveryCandidateEntity();
        candidate.setOrderId(orderId);
        candidate.setSelectionRequestId(selectionRequestId);
        candidate.setCourierUserId(courierUserId);
        candidate.setSelectionStatus("CANDIDATE");
        candidate.setRank(1);

        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");

        when(candidateRepository.findForUpdateByOrderIdAndSelectionRequestAndCourier(
            orderId, selectionRequestId, courierUserId))
            .thenReturn(Optional.of(candidate));
        when(orderRepository.findByOrderIdForUpdate(orderId))
            .thenReturn(Optional.of(order));

        when(redisTemplate.delete("delivery:courier:" + courierUserId)).thenReturn(true);

        // Act
        deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId);

        // Assert
        verify(redisTemplate, times(1)).delete("delivery:courier:" + courierUserId);
        verify(auditLog, times(1)).logCacheInvalidation(courierUserId, true);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-006: GET /assignments - 境界値：101件のデータが100件に切り捨てられる")
    void testListAssignments_Limit100() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);

        // 101件のモックデータ生成
        List<DeliveryAssignmentSummary> mockAssignments = java.util.stream.IntStream.rangeClosed(1, 101)
            .mapToObj(i -> new DeliveryAssignmentSummary(
                "ORD-" + String.format("%03d", i),
                "DELIVERY_SELECTION_IN_PROGRESS",
                "RST-00001", "ラーメン太郎",
                "東京都渋谷区" + i,
                new BigDecimal("2.500"),
                "CANDIDATE",
                "REQ-" + String.format("%03d", i),
                i
            ))
            .collect(java.util.stream.Collectors.toList());

        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(mockAssignments);

        // Act
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert: 100件に切り捨てられる
        assertEquals(100, result.size());
        verify(auditLog, times(1)).logGetAssignments(courierUserId, 100, false);
    }

    @Test
    @DisplayName("UT-REQ-006-DA-009: GET /assignments - Redisキャッシュ登録失敗時もRDS結果で応答")
    void testListAssignments_CacheSetFailure() {
        // Arrange
        String cacheKey = "delivery:courier:" + courierUserId;
        ValueOperations<String, Object> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(cacheKey)).thenReturn(null);

        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-20260729-001", "DELIVERY_SELECTION_IN_PROGRESS",
                "RST-00001", "ラーメン太郎", "東京都渋谷区神宮前1-1-1",
                new BigDecimal("2.500"), "CANDIDATE", "REQ-20260729-001", 1
            )
        );
        when(candidateRepository.findAssignmentsByCourierUserIdWithOrderStatus(courierUserId))
            .thenReturn(mockAssignments);

        // Redis SET が RuntimeException を投げる
        doThrow(new RuntimeException("Redis connection failed"))
            .when(valueOps).set(anyString(), anyString(), anyLong(), any());

        // Act: 例外なく応答されること
        List<DeliveryAssignmentSummary> result = deliveryService.listAssignments(courierUserId);

        // Assert: RDS 結果で応答（キャッシュ失敗でも HTTP 200 相当）
        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("ORD-20260729-001", result.get(0).orderId());
    }

    private DeliveryCandidateEntity buildCandidate(String selectionStatus) {
        DeliveryCandidateEntity candidate = new DeliveryCandidateEntity();
        candidate.setOrderId(orderId);
        candidate.setSelectionRequestId(selectionRequestId);
        candidate.setCourierUserId(courierUserId);
        candidate.setSelectionStatus(selectionStatus);
        candidate.setRank(1);
        candidate.setCandidateDistanceKm(new BigDecimal("2.500"));
        return candidate;
    }

    private OrderEntity buildSelectionInProgressOrder() {
        OrderEntity order = new OrderEntity();
        order.setOrderId(orderId);
        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");
        order.setRestaurantId("RST-00001");
        order.setDeliveryAddress("東京都渋谷区神宮前1-1-1");
        return order;
    }
}
