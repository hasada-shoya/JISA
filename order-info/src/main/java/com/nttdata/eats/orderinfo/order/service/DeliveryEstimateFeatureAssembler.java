package com.nttdata.eats.orderinfo.order.service;

import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryRequest;
import com.nttdata.eats.orderinfo.order.entity.ConsumerDeliveryProfileEntity;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.DeliveryEstimateInputException;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 注文候補とDB参照値からSageMaker入力を組み立てる。 */
@Component
public class DeliveryEstimateFeatureAssembler {

    private static final DateTimeFormatter ORDER_DATETIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    public DeliveryEstimateFeatureAssembler(
            ProductRepository productRepository,
            OrderRepository orderRepository) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
    }

    public DeliveryEstimateInferenceRequest assemble(
            EstimateDeliveryRequest request,
            ConsumerDeliveryProfileEntity profile,
            RestaurantEntity restaurant,
            String correlationId,
            String consumerUserId) {
        List<String> productIds = request.items().stream()
                .map(EstimateDeliveryRequest.ItemRequest::productId)
                .distinct()
                .toList();
        Map<String, ProductEntity> productsById = new HashMap<>();
        productRepository.findAllById(productIds)
                .forEach(product -> productsById.put(product.getProductId(), product));

        int itemCount = 0;
        int menuTypeHeavy = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;
        for (EstimateDeliveryRequest.ItemRequest item : request.items()) {
            ProductEntity product = productsById.get(item.productId());
            validateProduct(product, item.productId(), request.storeId());
            itemCount += item.quantity();
            totalPrice = totalPrice.add(
                    product.getUnitPrice().multiply(BigDecimal.valueOf(item.quantity())));
            if (Integer.valueOf(1).equals(product.getMenuTypeHeavy())) {
                menuTypeHeavy = 1;
            }
        }

        LocalDateTime orderDateTime = request.orderDateTime() == null
                ? LocalDateTime.now()
                : request.orderDateTime();
        return new DeliveryEstimateInferenceRequest(
                correlationId,
                orderDateTime.format(ORDER_DATETIME_FORMATTER),
                request.storeId(),
                profile.getDeliveryLat(),
                profile.getDeliveryLon(),
                request.paymentMethod(),
                request.deliveryFee() == null ? 0.0 : request.deliveryFee(),
                itemCount,
                totalPrice,
                menuTypeHeavy,
                orderRepository.existsByConsumerUserId(consumerUserId) ? 0 : 1,
                request.deviceType() == null ? "pc" : request.deviceType(),
                Boolean.TRUE.equals(request.isAppChannel()) ? 1 : 0,
                restaurant.getStoreLat(),
                restaurant.getStoreLon(),
                restaurant.getMainCategory(),
                restaurant.getStoreCategory(),
                restaurant.getStoreAvgPrepTime(),
                restaurant.getIsChainStore(),
                restaurant.getAreaCode());
    }

    private void validateProduct(ProductEntity product, String productId, String storeId) {
        if (product == null) {
            throw new DeliveryEstimateInputException("商品情報が見つかりません: productId=" + productId);
        }
        if (!storeId.equals(product.getRestaurantId())) {
            throw new DeliveryEstimateInputException("異なる店舗の商品は予測できません: productId=" + productId);
        }
    }
}