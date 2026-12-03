package com.nttdata.eats.deliveryapp.delivery.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * users テーブルエンティティ（delivery-app 参照用）。
 * REQ-006: 配達依頼一覧で注文者・店舗担当者のメールアドレスを取得するために参照のみ使用する。
 */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(name = "user_id")
    private String userId;

    @Column(name = "role", nullable = false)
    private String role;

    @Column(name = "store_id")
    private String storeId;

    @Column(name = "email")
    private String email;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
