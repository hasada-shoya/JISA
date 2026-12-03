package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * users テーブルエンティティ（order-info 参照用）。
 * 店舗担当者・配達員のメールアドレス参照、およびログイン時のメールアドレス同期に使用する。
 */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(name = "user_id", length = 128)
    private String userId;

    @Column(name = "role", nullable = false, length = 32)
    private String role;

    @Column(name = "store_id", length = 64)
    private String storeId;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
