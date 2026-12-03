package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** products テーブルエンティティ。TODO: REQ-001 商品一覧取得 */
@Entity
@Table(name = "products")
public class ProductEntity {

    @Id
    @Column(name = "product_id", length = 64)
    private String productId;

    @Column(name = "restaurant_id", nullable = false, length = 64)
    private String restaurantId;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity;

    @Column(name = "available_flag", nullable = false)
    private Boolean availableFlag;

    @Column(name = "menu_type_heavy", nullable = false)
    private Integer menuTypeHeavy;

    @Column(name = "estimated_cooking_minutes", nullable = false)
    private Integer estimatedCookingMinutes = 0;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public Integer getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(Integer stockQuantity) { this.stockQuantity = stockQuantity; }
    public Boolean getAvailableFlag() { return availableFlag; }
    public void setAvailableFlag(Boolean availableFlag) { this.availableFlag = availableFlag; }
    public Integer getMenuTypeHeavy() { return menuTypeHeavy; }
    public void setMenuTypeHeavy(Integer menuTypeHeavy) { this.menuTypeHeavy = menuTypeHeavy; }
    public Integer getEstimatedCookingMinutes() { return estimatedCookingMinutes; }
    public void setEstimatedCookingMinutes(Integer value) { this.estimatedCookingMinutes = value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
