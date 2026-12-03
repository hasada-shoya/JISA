package com.nttdata.eats.orderinfo.order.controller;

import com.nttdata.eats.orderinfo.common.logging.LogDataMasker;
import com.nttdata.eats.orderinfo.order.dto.*;
import com.nttdata.eats.orderinfo.order.service.OrderService;
import com.nttdata.eats.orderinfo.order.service.DeliveryTimeService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 注文コントローラー。
 * パス: /api/orders*, /api/orders/delivery-estimate
 * TODO: REQ-003 注文作成・配達時間予測、REQ-009 ステータス照会・受取完了
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    private final OrderService orderService;
    private final DeliveryTimeService deliveryTimeService;
    private final com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;

    public OrderController(
            OrderService orderService,
            DeliveryTimeService deliveryTimeService,
            com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository) {
        this.orderService = orderService;
        this.deliveryTimeService = deliveryTimeService;
        this.userRepository = userRepository;
    }

    /** GET /api/orders - 消費者の注文一覧取得。REQ-004 */
    @GetMapping
    public ResponseEntity<java.util.List<OrderSummaryResponse>> getOrders(
            @AuthenticationPrincipal String consumerUserId) {
        return ResponseEntity.ok(orderService.getOrders(consumerUserId));
    }

    /** POST /api/orders/auth-events - Cognito ログイン成功の監査イベント。あわせて users.email を同期する。 */
    @PostMapping("/auth-events")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<Void> recordLoginSuccess(
            @AuthenticationPrincipal String userId,
            org.springframework.security.core.Authentication authentication) {
        String role = authentication.getAuthorities().stream()
                .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                .sorted()
                .findFirst()
                .orElse("ROLE_UNKNOWN");
        Object emailClaim = authentication.getDetails();
        if (emailClaim instanceof String email && !email.isBlank() && userId != null) {
            userRepository.updateEmailIfChanged(userId, email);
        }
        log.info("event=LOGIN result=SUCCESS userRef={} role={} email={}",
                LogDataMasker.pseudonymize(userId), role, emailClaim);
        return ResponseEntity.noContent().build();
    }

    /** POST /api/orders - 注文作成。TODO: REQ-003 */
    @PostMapping
    public ResponseEntity<CreateOrderResponse> createOrder(
            @AuthenticationPrincipal String consumerUserId,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        CreateOrderResponse response = orderService.createOrder(consumerUserId, request,idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** POST /api/orders/delivery-estimate - SageMaker 配達時間予測。TODO: REQ-003 */
    @PostMapping("/delivery-estimate")
    public ResponseEntity<EstimateDeliveryResponse> estimateDelivery(
            @Valid @RequestBody EstimateDeliveryRequest request) {
        return ResponseEntity.ok(deliveryTimeService.estimate(request));
    }

    /** GET /api/orders/{orderId} - 注文ステータス照会。TODO: REQ-009 */
    @GetMapping("/{orderId}")
    public ResponseEntity<OrderStatusResponse> getOrderStatus(
            @AuthenticationPrincipal String consumerUserId,
            @PathVariable String orderId) {
        return ResponseEntity.ok(orderService.getOrderStatus(consumerUserId, orderId));
    }

    /** GET /api/orders/delivery-address - 注文確認画面向けの既定配達先住所取得。 */
    @GetMapping("/delivery-address")
    public ResponseEntity<DeliveryAddressResponse> getDeliveryAddress(
            @AuthenticationPrincipal String consumerUserId) {
        return ResponseEntity.ok(orderService.getDefaultDeliveryAddress(consumerUserId));
    }

    /** POST /api/orders/{orderId}/receive-complete - 受取完了。REQ-007 */
    @PostMapping("/{orderId}/receive-complete")
    public ResponseEntity<ReceiveCompleteResponse> receiveComplete(
            @AuthenticationPrincipal String consumerUserId,
            @PathVariable String orderId) {
        ReceiveCompleteResponse response = orderService.receiveComplete(consumerUserId, orderId);
        return ResponseEntity.ok(response);
    }

    /** POST /api/orders/{orderId}/cancel - 消費者による注文キャンセル。 */
    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<CancelOrderResponse> cancelOrder(
            @AuthenticationPrincipal String consumerUserId,
            @PathVariable String orderId) {
        return ResponseEntity.ok(orderService.cancelOrderByConsumer(consumerUserId, orderId));
    }

    /** POST /api/orders/{orderId}/restaurant-accept - 店舗承諾と配達員選定開始。REQ-010 */
    @PostMapping("/{orderId}/restaurant-accept")
    public ResponseEntity<Void> restaurantAccept(
            @AuthenticationPrincipal String cognitoSub,
            @PathVariable String orderId) {
        orderService.acceptOrderFromRestaurant(cognitoSub, orderId);
        return ResponseEntity.accepted().build();
    }
}
