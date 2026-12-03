package com.nttdata.eats.orderinfo.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** order_items テーブルエンティティ。TODO: REQ-003 注文明細保存 */
@Entity
@Table(name = "order_items")
@IdClass(OrderItemId.class)
public class OrderItemEntity {

    @Id
    @Column(name = "order_id", length = 64)
    private String orderId;

    @Id
    @Column(name = "line_no")
    private Integer lineNo;

    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;

    @Column(name = "product_name_snapshot", nullable = false)
    private String productName;

    @Column(name = "unit_price_snapshot", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "estimated_cooking_minutes_snapshot", nullable = false)
    private Integer estimatedCookingMinutes = 0;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public Integer getLineNo() { return lineNo; }
    public void setLineNo(Integer lineNo) { this.lineNo = lineNo; }
    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public Integer getEstimatedCookingMinutes() { return estimatedCookingMinutes; }
    public void setEstimatedCookingMinutes(Integer value) { this.estimatedCookingMinutes = value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
