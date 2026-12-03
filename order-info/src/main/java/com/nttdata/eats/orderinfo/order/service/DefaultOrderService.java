package com.nttdata.eats.orderinfo.order.service;

import com.nttdata.eats.orderinfo.common.logging.LogDataMasker;
import com.nttdata.eats.orderinfo.order.dto.*;
import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderEntity;
import com.nttdata.eats.orderinfo.order.entity.OrderItemEntity;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.*;
import com.nttdata.eats.orderinfo.order.repository.*;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionMessage;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 注文サービス実装クラス。
 * TODO: REQ-003 注文作成・SQS送信実装
 * TODO: REQ-009 受取完了実装
 */
@Service
public class DefaultOrderService implements OrderService {

    private static final String RESTAURANT_ORDERS_CACHE_VERSION = "v3";
    private static final Logger log = LoggerFactory.getLogger(DefaultOrderService.class);
    private static final BigDecimal MAX_TOTAL_PRICE = new BigDecimal("9999999.99");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final RestaurantRepository restaurantRepository;
    private final ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository;
    private final com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository;
    private final com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository;
    private final DeliverySelectionQueueSender queueSender;
    private final RedisTemplate<String, Object> redisTemplate;

    public DefaultOrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            RestaurantRepository restaurantRepository,
            ConsumerDeliveryProfileRepository consumerDeliveryProfileRepository,
            com.nttdata.eats.orderinfo.order.repository.UserRepository userRepository,
            com.nttdata.eats.orderinfo.order.repository.DeliveryCandidateRepository deliveryCandidateRepository,
            DeliverySelectionQueueSender queueSender,
            RedisTemplate<String, Object> redisTemplate) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.restaurantRepository = restaurantRepository;
        this.consumerDeliveryProfileRepository = consumerDeliveryProfileRepository;
        this.userRepository = userRepository;
        this.deliveryCandidateRepository = deliveryCandidateRepository;
        this.queueSender = queueSender;
        this.redisTemplate = redisTemplate;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderSummaryResponse> getOrders(String consumerUserId) {
        return orderRepository.findByConsumerUserIdOrderByCreatedAtDesc(consumerUserId).stream()
                .map(order -> new OrderSummaryResponse(
                        order.getOrderId(),
                        normalizeStatus(order.getStatus()),
                        order.getCreatedAt() != null ? order.getCreatedAt().toString() : ""))
                .toList();
    }

    @Override
    @Transactional
    public CreateOrderResponse createOrder(String consumerUserId, CreateOrderRequest request) {
        return createOrder(consumerUserId, request, null);
    }

    @Override
    @Transactional    
    public CreateOrderResponse createOrder(
            String consumerUserId,
            CreateOrderRequest request,
            String idempotencyKey) {
        if (consumerUserId == null || consumerUserId.isBlank()) {
            throw new OrderCreateException("ログイン情報が取得できませんでした。");
        }

        String normalizedIdempotencyKey = normalizeIdempotencyKey(idempotencyKey);
        if (normalizedIdempotencyKey != null) {
            orderRepository.lockIdempotencyKey(normalizedIdempotencyKey);
            OrderEntity existingOrder = orderRepository.findByIdempotencyKey(normalizedIdempotencyKey)
                    .orElse(null);
            if (existingOrder != null) {
                if (!consumerUserId.equals(existingOrder.getConsumerUserId())) {
                    throw new DuplicateSubmissionException("冪等キーが既に使用されています。");
                }
                return new CreateOrderResponse(
                    existingOrder.getOrderId(), normalizeStatus(existingOrder.getStatus()));
            }
        }

        String restaurantId = request.restaurantId();
        LocalDateTime now = LocalDateTime.now();

        RestaurantEntity restaurant = restaurantRepository.findByRestaurantIdForUpdate(restaurantId)
                .orElseThrow(() -> new OrderCreateException("店舗情報が見つかりません: restaurantId=" + restaurantId));
        if (!"ACTIVE".equals(restaurant.getStatus())) {
            throw new OrderCreateException("店舗は現在営業していません: restaurantId=" + restaurantId);
        }

        ConsumerDeliveryProfileEntity profile = consumerDeliveryProfileRepository.findById(consumerUserId)
                .orElse(null);  // ローカル開発時はプロフィール未登録でも継続

        String deliveryAddress = resolveDeliveryAddress(request, profile);
        Double deliveryLat = resolveDeliveryLat(request, profile);
        Double deliveryLon = resolveDeliveryLon(request, profile);

        String orderId = UUID.randomUUID().toString();
        BigDecimal totalPrice = BigDecimal.ZERO;
        int itemCount = 0;
        int menuTypeHeavy = 0;
        List<OrderItemEntity> orderItems = new ArrayList<>();
        int lineNo = 1;

        for (CreateOrderRequest.OrderItemRequest itemRequest : request.items()) {
            ProductEntity product = productRepository.findById(itemRequest.productId())
                    .orElseThrow(() -> new StockShortageException(
                            "在庫が不足しているか、商品が対象店舗に存在しません: " + itemRequest.productId()));

            if (!restaurantId.equals(product.getRestaurantId())) {
                throw new MultiStoreOrderException("異なる店舗の商品を同一注文に追加できません。店舗を1つ選択して再度注文してください。");
            }

            if (product.getAvailableFlag() == null || !product.getAvailableFlag()) {
                throw new StockShortageException("在庫が不足しているか、商品が対象店舗に存在しません: " + itemRequest.productId());
            }

            int stockQuantity = product.getStockQuantity();
            if (stockQuantity < itemRequest.quantity()) {
                throw new StockShortageException("在庫が不足しているか、商品が対象店舗に存在しません: " + itemRequest.productId());
            }

            int updatedRows = productRepository.decrementStockIfEnough(
                    product.getProductId(),
                    itemRequest.quantity(),
                    now);
            if (updatedRows == 0) {
                throw new StockShortageException("在庫が不足しているか、商品が対象店舗に存在しません: " + itemRequest.productId());
            }

            totalPrice = totalPrice.add(product.getUnitPrice().multiply(BigDecimal.valueOf(itemRequest.quantity())));
            itemCount += itemRequest.quantity();
            if (Integer.valueOf(1).equals(product.getMenuTypeHeavy())) {
                menuTypeHeavy = 1;
            }

            OrderItemEntity orderItem = new OrderItemEntity();
            orderItem.setOrderId(orderId);
            orderItem.setLineNo(lineNo++);
            orderItem.setProductId(product.getProductId());
            orderItem.setProductName(product.getProductName());
            orderItem.setUnitPrice(product.getUnitPrice());
            orderItem.setQuantity(itemRequest.quantity());
            orderItem.setEstimatedCookingMinutes(product.getEstimatedCookingMinutes());
            orderItem.setCreatedAt(now);
            orderItems.add(orderItem);
        }
        
        if (totalPrice.compareTo(MAX_TOTAL_PRICE) > 0) {
            throw new OrderCreateException("注文金額が上限を超えています。");
        }

        try {
            OrderEntity order = new OrderEntity();
            order.setOrderId(orderId);
            order.setConsumerUserId(consumerUserId);
            order.setRestaurantId(restaurant.getRestaurantId());
            order.setOrderDateTime(now);
            order.setStatus("STORE_PENDING");
            order.setPaymentMethod(request.paymentMethod());
            order.setTotalPrice(totalPrice);
            order.setDeliveryFee(request.deliveryFee() != null ? request.deliveryFee() : BigDecimal.ZERO);
            order.setItemCount(itemCount);
            order.setMenuTypeHeavy(menuTypeHeavy);
            order.setIsFirstOrder(orderRepository.existsByConsumerUserId(consumerUserId) ? 0 : 1);
            order.setDeviceType(request.deviceType() != null ? request.deviceType() : "other");
            order.setIsAppChannel(Boolean.TRUE.equals(request.isAppChannel()) ? 1 : 0);
            order.setDeliveryAddress(deliveryAddress);
            order.setDeliveryLat(deliveryLat);
            order.setDeliveryLon(deliveryLon);
            order.setEstimatedDeliveryMinutes(request.predictedDeliveryMinutes());
            order.setIdempotencyKey(normalizedIdempotencyKey);
            order.setCreatedAt(now);
            order.setUpdatedAt(now);
            orderRepository.save(order);
            orderItemRepository.saveAll(orderItems);
        } catch (DuplicateSubmissionException
            | StockShortageException
            | MultiStoreOrderException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new OrderCreateException("注文登録に失敗しました。", ex);
        }

        log.info(
            "event=ORDER_CREATED result=SUCCESS orderId={} userRef={} restaurantId={} itemCount={} totalPrice={}",
            orderId,
            LogDataMasker.pseudonymize(consumerUserId),
            restaurantId,
            itemCount,
            totalPrice);
        invalidateRestaurantOrdersCacheAfterCommit(restaurantId);

        return new CreateOrderResponse(orderId, "STORE_PENDING");
    }

    private void invalidateRestaurantOrdersCacheAfterCommit(String restaurantId) {
        Runnable invalidate = () -> {
            String cacheKey = "restaurant:" + restaurantId + ":pending_orders:"
                    + RESTAURANT_ORDERS_CACHE_VERSION;
            try {
                redisTemplate.delete(cacheKey);
            } catch (RuntimeException ex) {
                log.warn("店舗注文一覧キャッシュの無効化に失敗: cacheKey={}", cacheKey, ex);
            }
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidate.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidate.run();
            }
        });
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return null;
        }
        if (idempotencyKey.length() > 128) {
            throw new IdempotencyKeyValidationException("冪等キーは128文字以下で指定してください。");
        }
        if (idempotencyKey.isBlank()) {
            return null;
        }
        return idempotencyKey.trim();
    }

    @Override
    @Transactional(readOnly = true)
    public OrderStatusResponse getOrderStatus(String consumerUserId, String orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (!consumerUserId.equals(order.getConsumerUserId())) {
            throw new OrderAccessForbiddenException(orderId);
        }

        return toOrderStatusResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryAddressResponse getDefaultDeliveryAddress(String consumerUserId) {
        return consumerDeliveryProfileRepository.findById(consumerUserId)
                .map(profile -> new DeliveryAddressResponse(profile.getDeliveryAddress()))
                .orElse(new DeliveryAddressResponse(null));
    }

    @Override
    @Transactional
    public ReceiveCompleteResponse receiveComplete(String consumerUserId, String orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (!consumerUserId.equals(order.getConsumerUserId())) {
            throw new OrderAccessForbiddenException(orderId);
        }

        if (!"DELIVERED".equals(order.getStatus())) {
            throw new InvalidOrderStatusTransitionException(order.getStatus(), "RECEIVED");
        }

        LocalDateTime now = LocalDateTime.now();
        order.setStatus("RECEIVED");
        order.setReceivedAt(now);
        order.setUpdatedAt(now);
        orderRepository.save(order);

        return new ReceiveCompleteResponse(
                orderId,
                "RECEIVED",
                "MSG-ORDER-007",
                "受取完了を登録しました。",
                now.toString(),
                now);
    }

    @Override
    @Transactional
    public CancelOrderResponse cancelOrderByConsumer(String consumerUserId, String orderId) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (!consumerUserId.equals(order.getConsumerUserId())) {
            throw new OrderAccessForbiddenException(orderId);
        }
        if (!isConsumerCancelableStatus(order.getStatus())) {
            throw new InvalidOrderStatusTransitionException(order.getStatus(), "USER_CANCELLED");
        }

        LocalDateTime now = LocalDateTime.now();
        String assignedCourierUserId = order.getSelectedCourierUserId();
        restoreStock(orderId, now);
        orderRepository.deleteDeliveryCandidatesByOrderId(orderId);
        order.setSelectedCourierUserId(null);
        order.setStatus("USER_CANCELLED");
        order.setCancelledAt(now);
        order.setUpdatedAt(now);
        orderRepository.save(order);
        invalidateCourierAssignmentsCacheAfterCommit(assignedCourierUserId);
        log.info("消費者により注文をキャンセル: orderId={}, consumerUserId={}", orderId, consumerUserId);
        return new CancelOrderResponse(
            orderId,
            "USER_CANCELLED",
            "MSG-ORDER-012",
            "注文をキャンセルしました。",
            now);
    }

    private void invalidateCourierAssignmentsCacheAfterCommit(String courierUserId) {
        if (courierUserId == null || courierUserId.isBlank()) {
            return;
        }
        Runnable invalidate = () -> {
            String cacheKey = "delivery:courier:" + courierUserId;
            try {
                redisTemplate.delete(cacheKey);
            } catch (RuntimeException ex) {
                log.warn("配達者担当一覧キャッシュの無効化に失敗: cacheKey={}", cacheKey, ex);
            }
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidate.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidate.run();
            }
        });
    }

    /**
     * {@inheritDoc}
     * restaurant-app が受付枠確保時に STORE_PENDING から STORE_ACCEPTED へ更新済みの場合は、
     * その状態をそのまま受理して配達員選定へ進む（受付枠確保と本メソッドの間で状態が
     * 進んでいない限り冪等に処理できる）。従来どおり STORE_PENDING で渡された場合は、
     * このメソッド内で STORE_ACCEPTED への遷移を行う。
     */
    @Override
    @Transactional
    public void acceptOrderFromRestaurant(String cognitoSub, String orderId) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        String restaurantId = restaurantRepository.findByCognitoSub(cognitoSub)
                .map(RestaurantEntity::getRestaurantId)
                .orElseThrow(() -> new OrderAccessForbiddenException(orderId));
        if (!restaurantId.equals(order.getRestaurantId())) {
            throw new OrderAccessForbiddenException(orderId);
        }

        if (isPendingStatus(order.getStatus())) {
            LocalDateTime now = LocalDateTime.now();
            order.setStatus("STORE_ACCEPTED");
            order.setAcceptedAt(now);
            order.setUpdatedAt(now);
        } else if (!isStoreAcceptedStatus(order.getStatus())) {
            throw new InvalidOrderStatusTransitionException(order.getStatus(), "DELIVERY_SELECTION_IN_PROGRESS");
        }
        startDeliverySelection(order);
    }

    /**
     * {@inheritDoc}
     * REQ-010: 店舗承諾後（STORE_ACCEPTED）に呼び出される。
     * 1. 注文を取得し STORE_ACCEPTED であることを検証
     * 2. selectionRequestId を UUID で生成
     * 3. 注文ステータスを DELIVERY_SELECTION_IN_PROGRESS に更新
     * 4. 店舗情報、配達先情報、注文品目を取得して SQS メッセージを構築・送信
     */
    @Override
    @Transactional
    public void startDeliverySelection(String orderId) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        startDeliverySelection(order);
        }

        private void startDeliverySelection(OrderEntity order) {
        String orderId = order.getOrderId();

        String currentStatus = order.getStatus();
        if (!isStoreAcceptedStatus(currentStatus)) {
            throw new InvalidOrderStatusTransitionException(currentStatus, "DELIVERY_SELECTION_IN_PROGRESS");
        }

        String selectionRequestId = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();

        order.setStatus("DELIVERY_SELECTION_IN_PROGRESS");
        order.setSelectionStartedAt(now);
        order.setSelectionRequestId(selectionRequestId);
        orderRepository.save(order);

        RestaurantEntity restaurant = restaurantRepository.findById(order.getRestaurantId())
                .orElseThrow(() -> new RuntimeException("店舗情報が見つかりません: restaurantId=" + order.getRestaurantId()));

        ConsumerDeliveryProfileEntity profile = consumerDeliveryProfileRepository
                .findById(order.getConsumerUserId())
                .orElseThrow(() -> new RuntimeException("配達先プロフィールが見つかりません: userId=" + order.getConsumerUserId()));

        List<OrderItemEntity> orderItems = orderItemRepository.findByOrderIdOrderByLineNoAsc(orderId);
        List<DeliverySelectionMessage.OrderItem> items = orderItems.stream()
                .map(item -> new DeliverySelectionMessage.OrderItem(
                        item.getProductId(),
                        item.getProductName(),
                        item.getQuantity()))
                .toList();

        DeliverySelectionMessage message = new DeliverySelectionMessage(
                orderId,
                selectionRequestId,
                restaurant.getAddress(),
                restaurant.getStoreLat() != null ? restaurant.getStoreLat() : 0.0,
                restaurant.getStoreLon() != null ? restaurant.getStoreLon() : 0.0,
                profile.getDeliveryAddress(),
                profile.getDeliveryLat() != null ? profile.getDeliveryLat() : 0.0,
                profile.getDeliveryLon() != null ? profile.getDeliveryLon() : 0.0,
                items,
                now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        queueSender.send(message);
        log.info("配達員選定開始: orderId={}, selectionRequestId={}", orderId, selectionRequestId);
    }

        @Override
        @Transactional
        public boolean cancelDeliverySelection(String orderId, String selectionRequestId, String reasonCode) {
        OrderEntity order = orderRepository.findByOrderIdForUpdate(orderId)
            .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (!"DELIVERY_SELECTION_IN_PROGRESS".equals(order.getStatus())
            || !selectionRequestId.equals(order.getSelectionRequestId())) {
            log.warn(
                "配達員選定キャンセル通知を無視: orderId={}, selectionRequestId={}, status={}, currentSelectionRequestId={}",
                orderId,
                selectionRequestId,
                order.getStatus(),
                order.getSelectionRequestId());
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        restoreStock(orderId, now);

        order.setStatus("SYSTEM_CANCELLED");
        order.setCancelledAt(now);
        order.setUpdatedAt(now);
        orderRepository.save(order);
        log.info(
            "配達員選定失敗により注文をシステムキャンセル: orderId={}, selectionRequestId={}, reasonCode={}",
            orderId,
            selectionRequestId,
            reasonCode);
        return true;
        }

    private boolean isPendingStatus(String status) {
        return "STORE_PENDING".equals(status);
    }

    private boolean isStoreAcceptedStatus(String status) {
        return "STORE_ACCEPTED".equals(status);
    }

    private boolean isConsumerCancelableStatus(String status) {
        return "STORE_PENDING".equals(status);
    }

    private void restoreStock(String orderId, LocalDateTime now) {
        Map<String, Integer> quantitiesByProduct = new HashMap<>();
        orderItemRepository.findByOrderIdOrderByLineNoAsc(orderId)
                .forEach(item -> quantitiesByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum));
        quantitiesByProduct.forEach((productId, quantity) -> {
            int updatedRows = productRepository.incrementStock(productId, quantity, now);
            if (updatedRows != 1) {
                throw new IllegalStateException("在庫復元対象の商品が見つかりません: productId=" + productId);
            }
        });
    }

    private OrderStatusResponse toOrderStatusResponse(OrderEntity order) {
        String status = normalizeStatus(order.getStatus());
        List<OrderItemEntity> orderItems = orderItemRepository.findByOrderIdOrderByLineNoAsc(order.getOrderId());
        List<OrderStatusResponse.OrderItemSummary> items = orderItems.stream()
                .map(i -> new OrderStatusResponse.OrderItemSummary(
                        i.getProductId(), i.getProductName(), i.getUnitPrice(), i.getQuantity()))
                .toList();
        String restaurantName = restaurantRepository.findById(order.getRestaurantId())
                .map(RestaurantEntity::getRestaurantName)
                .orElse(null);
        String restaurantEmail = userRepository.findFirstByStoreIdAndRole(order.getRestaurantId(), "restaurant")
                .map(com.nttdata.eats.orderinfo.order.entity.UserEntity::getEmail)
                .orElse(null);
        String courierEmail = order.getSelectedCourierUserId() != null
                ? userRepository.findById(order.getSelectedCourierUserId())
                        .map(com.nttdata.eats.orderinfo.order.entity.UserEntity::getEmail)
                        .orElse(null)
                : null;
        List<OrderStatusResponse.CourierCandidateSummary> courierCandidates =
                "DELIVERY_SELECTION_IN_PROGRESS".equals(status) && order.getSelectedCourierUserId() == null
                        ? deliveryCandidateRepository.findByOrderIdOrderByRankAsc(order.getOrderId()).stream()
                                .map(candidate -> new OrderStatusResponse.CourierCandidateSummary(
                                        candidate.getRank(),
                                        userRepository.findById(candidate.getCourierUserId())
                                                .map(com.nttdata.eats.orderinfo.order.entity.UserEntity::getEmail)
                                                .orElse(null),
                                        candidate.getCandidateDistanceKm()))
                                .toList()
                        : List.of();
        return new OrderStatusResponse(
                order.getOrderId(),
                status,
                order.getRestaurantId(),
                isConsumerCancelableStatus(status),
                buildStatusTimeline(order, status),
                order.getSelectedCourierUserId(),
                isCancelled(status) ? "MSG-ORDER-008" : null,
                order.getDeliveryAddress(),
                order.getPaymentMethod(),
                order.getEstimatedDeliveryMinutes(),
                restaurantName,
                restaurantEmail,
                courierEmail,
                courierCandidates,
                items);
    }

    private List<OrderStatusResponse.StatusTimelineEntry> buildStatusTimeline(OrderEntity order, String currentStatus) {
        List<OrderStatusResponse.StatusTimelineEntry> timeline = new ArrayList<>();
        addTimelineEntry(timeline, currentStatus, "STORE_PENDING", order.getCreatedAt());
        addTimelineEntry(timeline, currentStatus, "STORE_ACCEPTED", order.getAcceptedAt());
        addTimelineEntry(timeline, currentStatus, "DELIVERY_SELECTION_IN_PROGRESS", order.getSelectionStartedAt());
        addTimelineEntry(timeline, currentStatus, "DELIVERY_ASSIGNED", order.getSelectionCompletedAt());
        addTimelineEntry(timeline, currentStatus, "COOKING_COMPLETED", order.getCookingCompletedAt());
        addTimelineEntry(timeline, currentStatus, "OUT_FOR_DELIVERY", order.getDeliveryStartedAt());
        addTimelineEntry(timeline, currentStatus, "DELIVERED", order.getDeliveredAt());
        addTimelineEntry(timeline, currentStatus, "RECEIVED", order.getReceivedAt());
        if ("SYSTEM_CANCELLED".equals(currentStatus)) {
            addTimelineEntry(timeline, currentStatus, "SYSTEM_CANCELLED", order.getCancelledAt());
        } else if ("USER_CANCELLED".equals(currentStatus)) {
            addTimelineEntry(timeline, currentStatus, "USER_CANCELLED", order.getCancelledAt());
        }

        int currentIndex = statusOrder(currentStatus);
        return timeline.stream()
                .filter(entry -> statusOrder(entry.status()) <= currentIndex)
                .toList();
    }

    private void addTimelineEntry(
            List<OrderStatusResponse.StatusTimelineEntry> timeline,
            String currentStatus,
            String status,
            LocalDateTime changedAt) {
        if (changedAt != null || status.equals(currentStatus)) {
            timeline.add(new OrderStatusResponse.StatusTimelineEntry(status, changedAt));
        }
    }

    private String normalizeStatus(String storedStatus) {
        if (storedStatus == null || storedStatus.isBlank()) {
            throw new IllegalStateException("注文状態が不正です。status が未設定です。");
        }
        return switch (storedStatus) {
            case "STORE_PENDING",
                    "STORE_ACCEPTED",
                    "DELIVERY_SELECTION_IN_PROGRESS",
                    "DELIVERY_ASSIGNED",
                    "COOKING_COMPLETED",
                    "OUT_FOR_DELIVERY",
                    "DELIVERED",
                    "RECEIVED",
                    "SYSTEM_CANCELLED",
                    "USER_CANCELLED" -> storedStatus;
            default -> throw new IllegalStateException("注文状態が不正です。status=" + storedStatus);
        };
    }

    private int statusOrder(String status) {
        return switch (status) {
            case "STORE_PENDING" -> 0;
            case "STORE_ACCEPTED" -> 1;
            case "DELIVERY_SELECTION_IN_PROGRESS" -> 2;
            case "DELIVERY_ASSIGNED" -> 3;
            case "COOKING_COMPLETED" -> 4;
            case "OUT_FOR_DELIVERY" -> 5;
            case "DELIVERED" -> 6;
            case "RECEIVED" -> 7;
            case "SYSTEM_CANCELLED" -> 8;
            case "USER_CANCELLED" -> 8;
            default -> 99;
        };
    }

    private boolean isCancelled(String status) {
        return "SYSTEM_CANCELLED".equals(status);
    }

    private String resolveDeliveryAddress(CreateOrderRequest request, ConsumerDeliveryProfileEntity profile) {
        if (profile != null && profile.getDeliveryAddress() != null && !profile.getDeliveryAddress().isBlank()) {
            return profile.getDeliveryAddress();
        }
        if (request.deliveryAddress() != null && !request.deliveryAddress().isBlank()) {
            return request.deliveryAddress();
        }
        return "配達先不明";  // ローカル開発時のフォールバック
    }

    private Double resolveDeliveryLat(CreateOrderRequest request, ConsumerDeliveryProfileEntity profile) {
        if (profile != null && profile.getDeliveryLat() != null) {
            return profile.getDeliveryLat();
        }
        return request.deliveryLat();
    }

    private Double resolveDeliveryLon(CreateOrderRequest request, ConsumerDeliveryProfileEntity profile) {
        if (profile != null && profile.getDeliveryLon() != null) {
            return profile.getDeliveryLon();
        }
        return request.deliveryLon();
    }
}
