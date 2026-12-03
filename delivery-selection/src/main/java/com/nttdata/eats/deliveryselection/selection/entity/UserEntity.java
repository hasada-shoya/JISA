package com.nttdata.eats.deliveryselection.selection.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * users テーブルエンティティ（読み取り専用）。
 * REQ-010: role='courier' かつ is_active=true の配達員取得に使用する。
 */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(name = "user_id", length = 128)
    private String userId;

    @Column(name = "cognito_sub", length = 255, unique = true)
    private String cognitoSub;

    /** ロール: 'consumer' / 'restaurant' / 'courier' */
    @Column(name = "role", nullable = false, length = 32)
    private String role;

    @Column(name = "display_name", length = 255)
    private String displayName;

    @Column(name = "store_id", length = 64)
    private String storeId;

    /** 稼働中フラグ（配達員選定フィルタに使用） */
    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getCognitoSub() { return cognitoSub; }
    public void setCognitoSub(String cognitoSub) { this.cognitoSub = cognitoSub; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
