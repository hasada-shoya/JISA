package com.nttdata.eats.deliveryapp.delivery.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * delivery_candidates テーブルエンティティ。
 * 配達員候補の管理と受諾状態を保持する。
 * - selection_status: CANDIDATE → ACCEPTED（受諾時）
 * - 複合主キー: (selection_request_id, rank)
 * - ロック対象: REQ-006 受諾時に FOR UPDATE で取得
 */
@Entity
@Table(name = "delivery_candidates")
@IdClass(DeliveryCandidateId.class)
public class DeliveryCandidateEntity {

    @Column(name = "order_id", nullable = false)
    private String orderId;

    @Id
    @Column(name = "selection_request_id", nullable = false)
    private String selectionRequestId;

    @Column(name = "courier_user_id", nullable = false)
    private String courierUserId;

    @Id
    @Column(name = "rank", nullable = false)
    private Integer rank;

    /** CANDIDATE / ACCEPTED（REQ-006 対象） */
    @Column(name = "selection_status", nullable = false)
    private String selectionStatus;

    /** 配達距離（km）、小数点以下3位（例: 2.500） */
    @Column(name = "candidate_distance_km", nullable = false, precision = 8, scale = 3)
    private BigDecimal candidateDistanceKm;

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

    // ========== Getters & Setters ==========

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getSelectionRequestId() { return selectionRequestId; }
    public void setSelectionRequestId(String selectionRequestId) { this.selectionRequestId = selectionRequestId; }

    public String getCourierUserId() { return courierUserId; }
    public void setCourierUserId(String courierUserId) { this.courierUserId = courierUserId; }

    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }

    public String getSelectionStatus() { return selectionStatus; }
    public void setSelectionStatus(String selectionStatus) { this.selectionStatus = selectionStatus; }

    public BigDecimal getCandidateDistanceKm() { return candidateDistanceKm; }
    public void setCandidateDistanceKm(BigDecimal candidateDistanceKm) { this.candidateDistanceKm = candidateDistanceKm; }

    public Integer getEstimatedPickupTravelSeconds() { return estimatedPickupTravelSeconds; }
    public void setEstimatedPickupTravelSeconds(Integer value) { this.estimatedPickupTravelSeconds = value; }

    public Integer getEstimatedDeliveryTravelSeconds() { return estimatedDeliveryTravelSeconds; }
    public void setEstimatedDeliveryTravelSeconds(Integer value) { this.estimatedDeliveryTravelSeconds = value; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
