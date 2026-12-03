package com.nttdata.eats.deliveryapp.delivery.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * orders テーブルエンティティ（delivery-app 参照用）。
 * REQ-006 では以下カラムを更新：
 * - status: DELIVERY_SELECTION_IN_PROGRESS → DELIVERY_ASSIGNED
 * - selected_courier_user_id: 受諾配達者の user_id
 * - selection_completed_at: 受諾完了時刻
 * - updated_at: 更新時刻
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

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "order_datetime", nullable = false)
    private LocalDateTime orderDateTime;

    @Column(name = "delivery_address")
    private String deliveryAddress;

    @Column(name = "selected_courier_user_id")
    private String selectedCourierUserId;

    @Column(name = "selection_request_id")
    private String selectionRequestId;

    @Column(name = "selection_completed_at")
    private LocalDateTime selectionCompletedAt;

    @Column(name = "delivery_started_at")
    private LocalDateTime deliveryStartedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "delivery_time_min", precision = 8, scale = 2)
    private BigDecimal deliveryTimeMin;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ========== Getters & Setters ==========
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getConsumerUserId() { return consumerUserId; }
    public void setConsumerUserId(String consumerUserId) { this.consumerUserId = consumerUserId; }

    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getOrderDateTime() { return orderDateTime; }
    public void setOrderDateTime(LocalDateTime orderDateTime) { this.orderDateTime = orderDateTime; }

    public String getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(String deliveryAddress) { this.deliveryAddress = deliveryAddress; }

    public String getSelectedCourierUserId() { return selectedCourierUserId; }
    public void setSelectedCourierUserId(String selectedCourierUserId) { this.selectedCourierUserId = selectedCourierUserId; }

    public String getSelectionRequestId() { return selectionRequestId; }
    public void setSelectionRequestId(String selectionRequestId) { this.selectionRequestId = selectionRequestId; }

    public LocalDateTime getSelectionCompletedAt() { return selectionCompletedAt; }
    public void setSelectionCompletedAt(LocalDateTime selectionCompletedAt) { this.selectionCompletedAt = selectionCompletedAt; }

    public LocalDateTime getDeliveryStartedAt() { return deliveryStartedAt; }
    public void setDeliveryStartedAt(LocalDateTime deliveryStartedAt) { this.deliveryStartedAt = deliveryStartedAt; }

    public LocalDateTime getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(LocalDateTime deliveredAt) { this.deliveredAt = deliveredAt; }

    public BigDecimal getDeliveryTimeMin() { return deliveryTimeMin; }
    public void setDeliveryTimeMin(BigDecimal deliveryTimeMin) { this.deliveryTimeMin = deliveryTimeMin; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
