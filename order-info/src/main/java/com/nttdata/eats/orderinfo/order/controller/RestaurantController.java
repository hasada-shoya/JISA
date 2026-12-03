package com.nttdata.eats.orderinfo.order.controller;

import com.nttdata.eats.orderinfo.order.dto.ProductSummary;
import com.nttdata.eats.orderinfo.order.dto.RestaurantAvailability;
import com.nttdata.eats.orderinfo.order.dto.RestaurantSummary;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.exception.OrderNotFoundException;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.order.service.ProductImageUrlService;
import com.nttdata.eats.orderinfo.order.dbaccess.RestaurantSearchDbAccess;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 飲食店・商品コントローラー。
 * パス: /api/restaurants*
 * ALB ルール: /api/restaurants* → order-info (ポート 8080)
 * TODO: REQ-001 飲食店一覧・商品一覧取得
 */
@RestController
@RequestMapping("/api/restaurants")
public class RestaurantController {

    private final RestaurantRepository restaurantRepository;
    private final ProductRepository productRepository;
    private final ProductImageUrlService productImageUrlService;
    private final RestaurantSearchDbAccess restaurantSearchDbAccess;

    public RestaurantController(
            RestaurantRepository restaurantRepository,
            ProductRepository productRepository,
            ProductImageUrlService productImageUrlService,
            RestaurantSearchDbAccess restaurantSearchDbAccess) {
        this.restaurantRepository = restaurantRepository;
        this.productRepository = productRepository;
        this.productImageUrlService = productImageUrlService;
        this.restaurantSearchDbAccess = restaurantSearchDbAccess;
    }

        /** GET /api/restaurants - 検索条件に一致する飲食店一覧取得。 */
    @GetMapping
        public ResponseEntity<List<RestaurantSummary>> getRestaurants(
                        @RequestParam(required = false) String keyword) {
                String normalizedKeyword = keyword == null ? "" : keyword.trim();
                List<RestaurantEntity> restaurants = normalizedKeyword.isEmpty()
                                ? restaurantRepository.findByStatus("ACTIVE")
                                : restaurantSearchDbAccess.searchByStatusAndKeyword("ACTIVE", normalizedKeyword);
                List<RestaurantSummary> result = restaurants.stream()
                .map(r -> new RestaurantSummary(
                        r.getRestaurantId(), r.getRestaurantName(), r.getAddress(),
                    r.getMainCategory(), r.getStoreCategory(), r.getStoreAvgPrepTime(), r.getStatus(),
                    true))
                .toList();
        return ResponseEntity.ok(result);
    }

            /** GET /api/restaurants/{restaurantId}/availability - 店舗の注文受付可否。 */
            @GetMapping("/{restaurantId}/availability")
            public ResponseEntity<RestaurantAvailability> getAvailability(@PathVariable String restaurantId) {
            RestaurantEntity restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new OrderNotFoundException(restaurantId));
            boolean acceptingOrders = "ACTIVE".equals(restaurant.getStatus());
            return ResponseEntity.ok(new RestaurantAvailability(restaurantId, acceptingOrders));
            }

    /** GET /api/restaurants/{restaurantId}/products - 商品一覧取得。TODO: REQ-001 */
    @GetMapping("/{restaurantId}/products")
    public ResponseEntity<List<ProductSummary>> getProducts(@PathVariable String restaurantId) {
        // TODO: REQ-001 available_flag = true の商品のみ返却
        List<ProductSummary> result = productRepository.findByRestaurantIdAndAvailableFlagTrue(restaurantId).stream()
                .map(p -> new ProductSummary(
                        p.getProductId(), p.getProductName(), p.getUnitPrice(),
                        p.getStockQuantity() != null ? p.getStockQuantity() : 0,
                        Boolean.TRUE.equals(p.getAvailableFlag()),
                        productImageUrlService.createPresignedGetUrl(p.getProductId())))
                .toList();
        return ResponseEntity.ok(result);
    }
}
