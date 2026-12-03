package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** consumer_delivery_profiles テーブルエンティティ。TODO: REQ-003 消費者配達先プロフィール取得 */
@Entity
@Table(name = "consumer_delivery_profiles")
public class ConsumerDeliveryProfileEntity {

    @Id
    @Column(name = "consumer_user_id", length = 128)
    private String userId;

    @Column(name = "default_delivery_address", nullable = false, length = 512)
    private String deliveryAddress;

    @Column(name = "customer_lat", nullable = false)
    private Double deliveryLat;

    @Column(name = "customer_lon", nullable = false)
    private Double deliveryLon;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(String deliveryAddress) { this.deliveryAddress = deliveryAddress; }
    public Double getDeliveryLat() { return deliveryLat; }
    public void setDeliveryLat(Double deliveryLat) { this.deliveryLat = deliveryLat; }
    public Double getDeliveryLon() { return deliveryLon; }
    public void setDeliveryLon(Double deliveryLon) { this.deliveryLon = deliveryLon; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
