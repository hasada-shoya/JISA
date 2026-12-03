package com.nttdata.eats.deliveryselection.selection.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * orders テーブルエンティティ（読み取り専用）。
 * REQ-010: 配達員の進行中配達数カウントに使用する。
 * 更新操作は行わない。
 */
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    @Column(name = "order_id", length = 64)
    private String orderId;

    @Column(name = "consumer_user_id", length = 128)
    private String consumerUserId;

    @Column(name = "restaurant_id", length = 64)
    private String restaurantId;

    /**
     * 注文ステータス。
     * 進行中とみなすステータス: DELIVERY_ASSIGNED / COOKING_COMPLETED / OUT_FOR_DELIVERY
     */
    @Column(name = "status", nullable = false, length = 32)
    private String status;

    /** 選定済み配達員ユーザーID（配達中件数カウント用）。 */
    @Column(name = "selected_courier_user_id", length = 128)
    private String selectedCourierUserId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getConsumerUserId() { return consumerUserId; }
    public void setConsumerUserId(String consumerUserId) { this.consumerUserId = consumerUserId; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSelectedCourierUserId() { return selectedCourierUserId; }
    public void setSelectedCourierUserId(String selectedCourierUserId) { this.selectedCourierUserId = selectedCourierUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(LocalDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
}
