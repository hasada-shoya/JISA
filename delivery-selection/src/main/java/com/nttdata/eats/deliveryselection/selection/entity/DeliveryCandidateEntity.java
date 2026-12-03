package com.nttdata.eats.deliveryselection.selection.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * delivery_candidates テーブルエンティティ。
 * REQ-010 配達員候補の保存・選定管理。
 */
@Entity
@Table(name = "delivery_candidates")
@IdClass(DeliveryCandidateId.class)
public class DeliveryCandidateEntity {

    @Column(name = "order_id", nullable = false, length = 64)
    private String orderId;

    @Id
    @Column(name = "selection_request_id", nullable = false, length = 64)
    private String selectionRequestId;

    @Column(name = "courier_user_id", nullable = false, length = 128)
    private String courierUserId;

    /** selection_status: CANDIDATE / ACCEPTED */
    @Column(name = "selection_status", nullable = false, length = 32)
    private String selectionStatus;

    @Id
    @Column(name = "rank", nullable = false)
    private Integer rank;

    /** 配達員基準位置から店舗を経由して配達先へ至る距離（km）。 */
    @Column(name = "candidate_distance_km", nullable = false, precision = 8, scale = 3)
    private java.math.BigDecimal candidateDistanceKm;

    @Column(name = "estimated_pickup_travel_seconds", nullable = false)
    private Integer estimatedPickupTravelSeconds = 0;

    @Column(name = "estimated_delivery_travel_seconds", nullable = false)
    private Integer estimatedDeliveryTravelSeconds = 0;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getSelectionRequestId() { return selectionRequestId; }
    public void setSelectionRequestId(String selectionRequestId) { this.selectionRequestId = selectionRequestId; }
    public String getCourierUserId() { return courierUserId; }
    public void setCourierUserId(String courierUserId) { this.courierUserId = courierUserId; }
    public String getSelectionStatus() { return selectionStatus; }
    public void setSelectionStatus(String selectionStatus) { this.selectionStatus = selectionStatus; }
    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }
    public java.math.BigDecimal getCandidateDistanceKm() { return candidateDistanceKm; }
    public void setCandidateDistanceKm(java.math.BigDecimal v) { this.candidateDistanceKm = v; }
    public Integer getEstimatedPickupTravelSeconds() { return estimatedPickupTravelSeconds; }
    public void setEstimatedPickupTravelSeconds(Integer value) { this.estimatedPickupTravelSeconds = value; }
    public Integer getEstimatedDeliveryTravelSeconds() { return estimatedDeliveryTravelSeconds; }
    public void setEstimatedDeliveryTravelSeconds(Integer value) { this.estimatedDeliveryTravelSeconds = value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
