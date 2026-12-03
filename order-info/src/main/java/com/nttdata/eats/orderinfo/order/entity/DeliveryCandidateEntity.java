package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * delivery_candidates テーブルエンティティ（order-info 参照用、読み取り専用）。
 * REQ-004: 注文状況画面で配達員選定中の候補一覧を表示するために使用する。
 */
@Entity
@Table(name = "delivery_candidates")
@IdClass(DeliveryCandidateId.class)
public class DeliveryCandidateEntity {

    @Column(name = "order_id")
    private String orderId;

    @Id
    @Column(name = "selection_request_id")
    private String selectionRequestId;

    @Column(name = "courier_user_id")
    private String courierUserId;

    @Id
    @Column(name = "rank")
    private Integer rank;

    @Column(name = "selection_status")
    private String selectionStatus;

    @Column(name = "candidate_distance_km", precision = 8, scale = 3)
    private BigDecimal candidateDistanceKm;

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
}
