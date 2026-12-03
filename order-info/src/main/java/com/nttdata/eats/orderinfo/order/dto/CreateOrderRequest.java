package com.nttdata.eats.orderinfo.order.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;

/** POST /api/orders リクエスト。REQ-002 注文受付 */
public record CreateOrderRequest(
        @JsonAlias("storeId")
        @NotBlank(message = "storeId は必須です")
        String restaurantId,
        @NotBlank(message = "paymentMethod は必須です")
        @Pattern(regexp = "credit_card|cash|points", message = "paymentMethod が不正です")
        String paymentMethod,
        String deliveryAddress,
        Double deliveryLat,
        Double deliveryLon,
        /** 配達時間予測（任意：SageMaker取得不可時はnullを許容） */
        @Positive(message = "predictedDeliveryMinutes は正の値を指定してください")
        Integer predictedDeliveryMinutes,
                @PositiveOrZero(message = "deliveryFee は0以上を指定してください")
                BigDecimal deliveryFee,
                @Pattern(regexp = "pc|android|iphone|other", message = "deviceType が不正です")
                String deviceType,
                Boolean isAppChannel,
        @NotEmpty(message = "items は1件以上必須です")
        @Valid
        List<OrderItemRequest> items) {

        public CreateOrderRequest(
                        String restaurantId,
                        String paymentMethod,
                        String deliveryAddress,
                        Double deliveryLat,
                        Double deliveryLon,
                        Integer predictedDeliveryMinutes,
                        List<OrderItemRequest> items) {
                this(
                                restaurantId,
                                paymentMethod,
                                deliveryAddress,
                                deliveryLat,
                                deliveryLon,
                                predictedDeliveryMinutes,
                                BigDecimal.ZERO,
                                "other",
                                false,
                                items);
        }

        public record OrderItemRequest(
                @NotBlank(message = "productId は必須です")
                String productId,
                @NotNull(message = "quantity は必須です")
                @Positive(message = "quantity は1以上を指定してください")
                // @PositiveOrZero(message = "quantity は0以上を指定してください")
                Integer quantity) {}
}
