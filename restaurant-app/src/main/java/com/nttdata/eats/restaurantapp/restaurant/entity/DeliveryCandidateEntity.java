package com.nttdata.eats.restaurantapp.restaurant.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** delivery_candidates テーブルの店舗画面参照用エンティティ。 */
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

    @Column(name = "candidate_distance_km", precision = 8, scale = 3)
    private BigDecimal candidateDistanceKm;

    public String getOrderId() { return orderId; }
    public String getCourierUserId() { return courierUserId; }
    public Integer getRank() { return rank; }
    public BigDecimal getCandidateDistanceKm() { return candidateDistanceKm; }
}
