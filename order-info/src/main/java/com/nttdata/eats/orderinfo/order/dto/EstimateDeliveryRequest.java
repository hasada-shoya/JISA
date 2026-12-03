package com.nttdata.eats.orderinfo.order.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;
import java.util.List;

/**
 * POST /api/orders/delivery-estimate リクエスト。REQ-003 SageMaker 配達時間予測
 * リクエストボディ仕様は LS設計書 api-detail-design.md の 6.1 節参照
 */
public record EstimateDeliveryRequest(
        @NotEmpty(message = "storeId は必須です")
        String storeId,
        
        @NotNull(message = "items は必須です")
        @NotEmpty(message = "items は1件以上必須です")
        @jakarta.validation.Valid
        List<ItemRequest> items,

        @Pattern(regexp = "credit_card|cash|points", message = "paymentMethod が不正です")
        String paymentMethod,
        
        String deviceType,
        
        Boolean isAppChannel,
        
        Double deliveryFee,
        
        LocalDateTime orderDateTime) {

        public EstimateDeliveryRequest(
                        String storeId,
                        List<ItemRequest> items,
                        String deviceType,
                        Boolean isAppChannel,
                        Double deliveryFee,
                        LocalDateTime orderDateTime) {
                this(storeId, items, null, deviceType, isAppChannel, deliveryFee, orderDateTime);
        }

    /**
     * 注文品目リクエスト
     */
    public record ItemRequest(
            @NotEmpty(message = "productId は必須です")
            String productId,
            
            @NotNull(message = "quantity は必須です")
            @Positive(message = "quantity は 1 以上で指定してください")
            Integer quantity) {
    }
}
