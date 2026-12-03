package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** restaurants テーブルエンティティ。TODO: REQ-001 飲食店一覧取得 */
@Entity
@Table(name = "restaurants")
public class RestaurantEntity {

    @Id
    @Column(name = "restaurant_id")
    private String restaurantId;

    @Column(name = "cognito_sub", unique = true)
    private String cognitoSub;

    @Column(name = "restaurant_name", nullable = false)
    private String restaurantName;

    @Column(name = "address")
    private String address;

    @Column(name = "store_lat")
    private Double storeLat;

    @Column(name = "store_lon")
    private Double storeLon;

    @Column(name = "main_category")
    private String mainCategory;

    @Column(name = "store_category")
    private String storeCategory;

    @Column(name = "store_avg_prep_time")
    private Integer storeAvgPrepTime;

    @Column(name = "is_chain_store")
    private Integer isChainStore;

    @Column(name = "area_code")
    private String areaCode;

    @Column(name = "status")
    private String status;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getCognitoSub() { return cognitoSub; }
    public void setCognitoSub(String cognitoSub) { this.cognitoSub = cognitoSub; }
    public String getRestaurantName() { return restaurantName; }
    public void setRestaurantName(String restaurantName) { this.restaurantName = restaurantName; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public Double getStoreLat() { return storeLat; }
    public void setStoreLat(Double storeLat) { this.storeLat = storeLat; }
    public Double getStoreLon() { return storeLon; }
    public void setStoreLon(Double storeLon) { this.storeLon = storeLon; }
    public String getMainCategory() { return mainCategory; }
    public void setMainCategory(String mainCategory) { this.mainCategory = mainCategory; }
    public String getStoreCategory() { return storeCategory; }
    public void setStoreCategory(String storeCategory) { this.storeCategory = storeCategory; }
    public Integer getStoreAvgPrepTime() { return storeAvgPrepTime; }
    public void setStoreAvgPrepTime(Integer storeAvgPrepTime) { this.storeAvgPrepTime = storeAvgPrepTime; }
    public Integer getIsChainStore() { return isChainStore; }
    public void setIsChainStore(Integer isChainStore) { this.isChainStore = isChainStore; }
    public String getAreaCode() { return areaCode; }
    public void setAreaCode(String areaCode) { this.areaCode = areaCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
