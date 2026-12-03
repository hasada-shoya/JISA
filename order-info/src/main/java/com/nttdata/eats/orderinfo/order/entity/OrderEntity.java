package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * orders テーブルエンティティ。
 * REQ-003 注文作成、REQ-004 注文状況照会、REQ-007 受取完了で使用
 */
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    @Column(name = "order_id")
    private String orderId;

    @Column(name = "consumer_user_id", nullable = false)
    private String consumerUserId;

    @Column(name = "restaurant_id", nullable = false)
    private String restaurantId;

    @Column(name = "order_datetime", nullable = false)
    private LocalDateTime orderDateTime;

    /** 注文ステータス。 */
    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "payment_method")
    private String paymentMethod;

    @Column(name = "total_price", precision = 10, scale = 2)
    private BigDecimal totalPrice;

    @Column(name = "delivery_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal deliveryFee;

    @Column(name = "item_count", nullable = false)
    private Integer itemCount;

    @Column(name = "menu_type_heavy", nullable = false)
    private Integer menuTypeHeavy;

    @Column(name = "is_first_order", nullable = false)
    private Integer isFirstOrder;

    @Column(name = "device_type", nullable = false)
    private String deviceType;

    @Column(name = "is_app_channel", nullable = false)
    private Integer isAppChannel;

    @Column(name = "delivery_time_min", precision = 8, scale = 2)
    private BigDecimal deliveryTimeMin;

    @Column(name = "delivery_address")
    private String deliveryAddress;

    @Column(name = "delivery_lat")
    private Double deliveryLat;

    @Column(name = "delivery_lon")
    private Double deliveryLon;

    @Column(name = "selected_courier_user_id")
    private String selectedCourierUserId;

    @Column(name = "selection_request_id")
    private String selectionRequestId;

    @Column(name = "idempotency_key", unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "selection_started_at")
    private LocalDateTime selectionStartedAt;

    @Column(name = "selection_completed_at")
    private LocalDateTime selectionCompletedAt;

    @Column(name = "cooking_completed_at")
    private LocalDateTime cookingCompletedAt;

    @Column(name = "delivery_started_at")
    private LocalDateTime deliveryStartedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "estimated_delivery_minutes")
    private Integer estimatedDeliveryMinutes;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getConsumerUserId() { return consumerUserId; }
    public void setConsumerUserId(String consumerUserId) { this.consumerUserId = consumerUserId; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public LocalDateTime getOrderDateTime() { return orderDateTime; }
    public void setOrderDateTime(LocalDateTime orderDateTime) { this.orderDateTime = orderDateTime; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public BigDecimal getTotalPrice() { return totalPrice; }
    public void setTotalPrice(BigDecimal totalPrice) { this.totalPrice = totalPrice; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public void setDeliveryFee(BigDecimal deliveryFee) { this.deliveryFee = deliveryFee; }
    public Integer getItemCount() { return itemCount; }
    public void setItemCount(Integer itemCount) { this.itemCount = itemCount; }
    public Integer getMenuTypeHeavy() { return menuTypeHeavy; }
    public void setMenuTypeHeavy(Integer menuTypeHeavy) { this.menuTypeHeavy = menuTypeHeavy; }
    public Integer getIsFirstOrder() { return isFirstOrder; }
    public void setIsFirstOrder(Integer isFirstOrder) { this.isFirstOrder = isFirstOrder; }
    public String getDeviceType() { return deviceType; }
    public void setDeviceType(String deviceType) { this.deviceType = deviceType; }
    public Integer getIsAppChannel() { return isAppChannel; }
    public void setIsAppChannel(Integer isAppChannel) { this.isAppChannel = isAppChannel; }
    public BigDecimal getDeliveryTimeMin() { return deliveryTimeMin; }
    public void setDeliveryTimeMin(BigDecimal deliveryTimeMin) { this.deliveryTimeMin = deliveryTimeMin; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(String deliveryAddress) { this.deliveryAddress = deliveryAddress; }
    public Double getDeliveryLat() { return deliveryLat; }
    public void setDeliveryLat(Double deliveryLat) { this.deliveryLat = deliveryLat; }
    public Double getDeliveryLon() { return deliveryLon; }
    public void setDeliveryLon(Double deliveryLon) { this.deliveryLon = deliveryLon; }
    public String getSelectedCourierUserId() { return selectedCourierUserId; }
    public void setSelectedCourierUserId(String selectedCourierUserId) { this.selectedCourierUserId = selectedCourierUserId; }
    public String getSelectionRequestId() { return selectionRequestId; }
    public void setSelectionRequestId(String selectionRequestId) { this.selectionRequestId = selectionRequestId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getAcceptedAt() { return acceptedAt; }
    public void setAcceptedAt(LocalDateTime acceptedAt) { this.acceptedAt = acceptedAt; }
    public LocalDateTime getSelectionStartedAt() { return selectionStartedAt; }
    public void setSelectionStartedAt(LocalDateTime selectionStartedAt) { this.selectionStartedAt = selectionStartedAt; }
    public LocalDateTime getSelectionCompletedAt() { return selectionCompletedAt; }
    public void setSelectionCompletedAt(LocalDateTime selectionCompletedAt) { this.selectionCompletedAt = selectionCompletedAt; }
    public LocalDateTime getCookingCompletedAt() { return cookingCompletedAt; }
    public void setCookingCompletedAt(LocalDateTime cookingCompletedAt) { this.cookingCompletedAt = cookingCompletedAt; }
    public LocalDateTime getDeliveryStartedAt() { return deliveryStartedAt; }
    public void setDeliveryStartedAt(LocalDateTime deliveryStartedAt) { this.deliveryStartedAt = deliveryStartedAt; }
    public LocalDateTime getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(LocalDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
    public Integer getEstimatedDeliveryMinutes() { return estimatedDeliveryMinutes; }
    public void setEstimatedDeliveryMinutes(Integer estimatedDeliveryMinutes) { this.estimatedDeliveryMinutes = estimatedDeliveryMinutes; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
