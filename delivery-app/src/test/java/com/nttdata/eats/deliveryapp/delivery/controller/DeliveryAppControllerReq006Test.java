package com.nttdata.eats.deliveryapp.delivery.controller;

import com.nttdata.eats.deliveryapp.delivery.dto.ActionResult;
import com.nttdata.eats.deliveryapp.delivery.dto.DeliveryAssignmentSummary;
import com.nttdata.eats.deliveryapp.delivery.exception.DeliveryOperationException;
import com.nttdata.eats.deliveryapp.delivery.service.DeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * DeliveryAppController ユニットテスト。
 * REQ-006 配達依頼一覧取得・受諾処理、orderStatus 対応版。
 * 
 * テスト対象:
 * - GET /api/delivery-app/assignments: 認証・認可、HTTP ステータス・メッセージ ID、orderStatus 値検証
 * - POST /api/delivery-app/accept/{orderId}: パラメータバリデーション、エラーハンドリング
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("REQ-006 DeliveryAppController 単体テスト")
class DeliveryAppControllerTest {

    @Mock
    private DeliveryService deliveryService;

    @InjectMocks
    private DeliveryAppController controller;

    private MockMvc mockMvc;
    private final String courierUserId = "courier-user-001";
    private final String orderId = "ORD-20260729-001";
    private final String selectionRequestId = "REQ-20260729-001";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    // ==================== GET /api/delivery-app/assignments テスト ====================

    @Test
    @DisplayName("UT-REQ-006-DA-001: GET /assignments - 複数候補が返される、orderStatus を含む")
    void testListAssignments_Success() {
        // Arrange
        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-20260729-001", "DELIVERY_SELECTION_IN_PROGRESS",
                "RST-00001", "ラーメン太郎", "東京都渋谷区神宮前1-1-1",
                new BigDecimal("2.500"), "CANDIDATE", "REQ-20260729-001", 1, null, null,
                120, 330
            ),
            new DeliveryAssignmentSummary(
                "ORD-20260729-002", "DELIVERY_SELECTION_IN_PROGRESS",
                "RST-00002", "中華料理花", "東京都渋谷区南平台1-1-1",
                new BigDecimal("3.200"), "CANDIDATE", "REQ-20260729-002", 1, null, null
            )
        );

        when(deliveryService.listAssignments(courierUserId))
            .thenReturn(mockAssignments);

        // Act & Assert
        ResponseEntity<?> response = controller.listAssignments(courierUserId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());

        @SuppressWarnings("unchecked")
        List<DeliveryAssignmentSummary> assignments =
            (List<DeliveryAssignmentSummary>) response.getBody();

        assertEquals(2, assignments.size());
        assertTrue(assignments.stream().allMatch(a -> a.orderStatus() != null));
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", assignments.get(0).orderStatus());
        assertEquals(120, assignments.get(0).estimatedPickupTravelSeconds());
        assertEquals(330, assignments.get(0).estimatedDeliveryTravelSeconds());
        assertEquals(0, assignments.get(1).estimatedPickupTravelSeconds());
        assertEquals(0, assignments.get(1).estimatedDeliveryTravelSeconds());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-004: GET /assignments - JWT が無効（认证失败）")
    void testListAssignments_UnauthorizedJWT() {
        // Act & Assert
        ResponseEntity<?> response = controller.listAssignments(null);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertEquals("MSG-AUTH-002", body.get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-005: GET /assignments - courierUserId が blank")
    void testListAssignments_BlankCourierUserId() {
        // Act & Assert
        ResponseEntity<?> response = controller.listAssignments("   ");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertEquals("MSG-AUTH-002", body.get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-003: GET /assignments - 候補が 0 件、空配列が返される")
    void testListAssignments_EmptyAssignments() {
        // Arrange
        when(deliveryService.listAssignments(courierUserId))
            .thenReturn(List.of());

        // Act & Assert
        ResponseEntity<?> response = controller.listAssignments(courierUserId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());

        @SuppressWarnings("unchecked")
        List<DeliveryAssignmentSummary> assignments =
            (List<DeliveryAssignmentSummary>) response.getBody();

        assertTrue(assignments.isEmpty());
    }

    @Test
    @DisplayName("UT-REQ-006-DA-010: GET /assignments - RDS 接続エラー")
    void testListAssignments_RDSError() {
        // Arrange
        when(deliveryService.listAssignments(courierUserId))
            .thenThrow(new RuntimeException("Database connection failed"));

        // Act & Assert
        ResponseEntity<?> response = controller.listAssignments(courierUserId);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertEquals("MSG-SYSTEM-ERROR", body.get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-007: GET /assignments - 複数の orderStatus 値が返される")
    void testListAssignments_MultipleOrderStatuses() {
        // Arrange
        List<DeliveryAssignmentSummary> mockAssignments = List.of(
            new DeliveryAssignmentSummary(
                "ORD-001", "DELIVERY_SELECTION_IN_PROGRESS",
                "RST-00001", "ラーメン太郎", "東京都渋谷区神宮前1-1-1",
                new BigDecimal("2.500"), "CANDIDATE", "REQ-001", 1, null, null
            ),
            new DeliveryAssignmentSummary(
                "ORD-003", "DELIVERY_ASSIGNED",
                "RST-00001", "ラーメン太郎", "東京都渋谷区富ヶ谷1-1-1",
                new BigDecimal("2.800"), "ACCEPTED", "REQ-003", 1, null, null
            ),
            new DeliveryAssignmentSummary(
                "ORD-004", "COOKING_COMPLETED",
                "RST-00002", "中華料理花", "東京都渋谷区初台1-1-1",
                new BigDecimal("1.900"), "CANDIDATE", "REQ-004", 1, null, null
            ),
            new DeliveryAssignmentSummary(
                "ORD-005", "OUT_FOR_DELIVERY",
                "RST-00003", "イタリア食堂", "東京都渋谷区南平台1-1-1",
                new BigDecimal("4.500"), "ACCEPTED", "REQ-005", 1, null, null
            )
        );

        when(deliveryService.listAssignments(courierUserId))
            .thenReturn(mockAssignments);

        // Act
        ResponseEntity<?> response = controller.listAssignments(courierUserId);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());

        @SuppressWarnings("unchecked")
        List<DeliveryAssignmentSummary> assignments =
            (List<DeliveryAssignmentSummary>) response.getBody();

        assertEquals(4, assignments.size());
        assertEquals("DELIVERY_SELECTION_IN_PROGRESS", assignments.get(0).orderStatus());
        assertEquals("DELIVERY_ASSIGNED", assignments.get(1).orderStatus());
        assertEquals("COOKING_COMPLETED", assignments.get(2).orderStatus());
        assertEquals("OUT_FOR_DELIVERY", assignments.get(3).orderStatus());
    }

    // ==================== POST /api/delivery-app/accept テスト ====================

    @Test
    @DisplayName("UT-REQ-006-DA-011: POST /accept - 正常系：配達受諾が成功")
    void testAcceptDelivery_Success() {
        // Arrange
        ActionResult mockResult = new ActionResult(
            "MSG-DELIVERY-003",
            orderId,
            "DELIVERY_ASSIGNED",
            courierUserId,
            Instant.now()
        );

        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenReturn(mockResult);

        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("MSG-DELIVERY-003", response.getBody().get("messageId"));
        assertEquals(orderId, response.getBody().get("orderId"));
        assertEquals("DELIVERY_ASSIGNED", response.getBody().get("status"));
        assertEquals(courierUserId, response.getBody().get("selectedCourierUserId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-012: POST /accept - orderId パラメータ形式エラー")
    void testAcceptDelivery_MissingOrderId() {
        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, "", selectionRequestId
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("MSG-ORDER-001", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-013: POST /accept - selectionRequestId パラメータ形式エラー")
    void testAcceptDelivery_MissingSelectionRequestId() {
        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, null
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("MSG-ORDER-001", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-014: POST /accept - JWT が無効")
    void testAcceptDelivery_UnauthorizedJWT() {
        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            null, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals("MSG-AUTH-002", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-015: POST /accept - 割り当てられていない依頼（認可エラー）")
    void testAcceptDelivery_AuthorizationError() {
        // Arrange
        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenThrow(new DeliveryOperationException(
                DeliveryOperationException.ErrorType.ORDER_NOT_FOUND,
                "MSG-AUTH-003",
                "この操作を実行する権限がありません。",
                HttpStatus.FORBIDDEN
            ));

        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals("MSG-AUTH-003", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-016: POST /accept - 既に受諾済み（重複受諾）")
    void testAcceptDelivery_DuplicateAcceptance() {
        // Arrange
        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenThrow(new DeliveryOperationException(
                DeliveryOperationException.ErrorType.DUPLICATE_ACCEPTANCE,
                "MSG-DELIVERY-002",
                "この配達依頼はすでに受諾されています。",
                HttpStatus.CONFLICT
            ));

        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("MSG-DELIVERY-002", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-020: POST /accept - 担当上限到達時は専用409")
    void shouldReturnCapacityExceededConflict() {
        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenThrow(new DeliveryOperationException(
                DeliveryOperationException.ErrorType.COURIER_CAPACITY_EXCEEDED,
                "MSG-DELIVERY-006",
                "担当可能件数の上限（3件）に達しています。担当中の配達を完了してから再度お試しください。",
                HttpStatus.CONFLICT));

        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("MSG-DELIVERY-006", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-017: POST /accept - orders.status が DELIVERY_SELECTION_IN_PROGRESS でない")
    void testAcceptDelivery_InvalidOrderStatus() {
        // Arrange
        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenThrow(new DeliveryOperationException(
                DeliveryOperationException.ErrorType.INVALID_STATUS_TRANSITION,
                "MSG-ORDER-005",
                "現在の状態ではこの操作を実行できません。",
                HttpStatus.CONFLICT
            ));

        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("MSG-ORDER-005", response.getBody().get("messageId"));
    }

    @Test
    @DisplayName("UT-REQ-006-DA-021: POST /accept - RDS 接続エラー")
    void testAcceptDelivery_RDSError() {
        // Arrange
        when(deliveryService.acceptDelivery(courierUserId, orderId, selectionRequestId))
            .thenThrow(new RuntimeException("Database connection failed"));

        // Act & Assert
        ResponseEntity<Map<String, Object>> response = controller.acceptDelivery(
            courierUserId, orderId, selectionRequestId
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("MSG-SYSTEM-ERROR", response.getBody().get("messageId"));
    }
}
