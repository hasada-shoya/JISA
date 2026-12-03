package com.nttdata.eats.orderinfo.sagemaker;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** SageMaker配達時間予測モデルへ渡す注文特徴量。 */
public record DeliveryEstimateInferenceRequest(
        @JsonProperty("order_id") String orderId,
        @JsonProperty("order_datetime") String orderDateTime,
        @JsonProperty("store_id") String storeId,
        @JsonProperty("customer_lat") Double customerLat,
        @JsonProperty("customer_lon") Double customerLon,
        @JsonProperty("payment_method") String paymentMethod,
        @JsonProperty("delivery_fee") Double deliveryFee,
        @JsonProperty("item_count") int itemCount,
        @JsonProperty("total_price") BigDecimal totalPrice,
        @JsonProperty("menu_type_heavy") int menuTypeHeavy,
        @JsonProperty("is_first_order") int isFirstOrder,
        @JsonProperty("device_type") String deviceType,
        @JsonProperty("is_app_channel") int isAppChannel,
        @JsonProperty("store_lat") Double storeLat,
        @JsonProperty("store_lon") Double storeLon,
        @JsonProperty("main_category") String mainCategory,
        @JsonProperty("store_category") String storeCategory,
        @JsonProperty("store_avg_prep_time") int storeAvgPrepTime,
        @JsonProperty("is_chain_store") int isChainStore,
        @JsonProperty("area_code") String areaCode) {}