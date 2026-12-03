package com.nttdata.eats.deliveryapp.delivery.entity;

import jakarta.persistence.*;

/**
 * restaurants テーブルエンティティ（delivery-app 参照用）。
 * REQ-006: GET /api/delivery-app/assignments で店舗名を取得するために参照のみ使用。
 */
@Entity
@Table(name = "restaurants")
public class RestaurantEntity {

    @Id
    @Column(name = "restaurant_id")
    private String restaurantId;

    @Column(name = "restaurant_name", nullable = false)
    private String restaurantName;

    @Column(name = "address", nullable = false)
    private String address;

    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }

    public String getRestaurantName() { return restaurantName; }
    public void setRestaurantName(String restaurantName) { this.restaurantName = restaurantName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
