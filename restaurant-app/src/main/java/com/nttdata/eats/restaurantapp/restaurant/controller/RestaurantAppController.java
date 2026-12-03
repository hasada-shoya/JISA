package com.nttdata.eats.restaurantapp.restaurant.controller;

import com.nttdata.eats.restaurantapp.restaurant.dto.ActionResult;
import com.nttdata.eats.restaurantapp.restaurant.dto.RestaurantIdentity;
import com.nttdata.eats.restaurantapp.restaurant.dto.RestaurantOrderSummary;
import com.nttdata.eats.restaurantapp.restaurant.service.RestaurantService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 飲食店向け業務コントローラー。
 * パス: /api/restaurant-app*
 * ALB: InternalAlbRestaurantAppRule, Priority 60
 * TODO: REQ-005 注文一覧・承諾
 * TODO: REQ-007 調理完了
 */
@RestController
@RequestMapping("/api/restaurant-app")
public class RestaurantAppController {

    private final RestaurantService restaurantService;

    public RestaurantAppController(RestaurantService restaurantService) {
        this.restaurantService = restaurantService;
    }

    @GetMapping("/me")
    public ResponseEntity<RestaurantIdentity> getAuthenticatedRestaurant() {
        return ResponseEntity.ok(restaurantService.getAuthenticatedRestaurant());
    }

    /**
     * GET /api/restaurant-app/{restaurantId}/orders - 注文一覧取得。
     * PENDING 状態の注文を取得する。
     * TODO: REQ-005
     */
    @GetMapping("/{restaurantId}/orders")
    public ResponseEntity<List<RestaurantOrderSummary>> listOrders(
            @AuthenticationPrincipal String userId,
            @PathVariable String restaurantId) {
        return ResponseEntity.ok(restaurantService.listOrders(userId, restaurantId));
    }

    /**
     * POST /api/restaurant-app/{restaurantId}/accept/{orderId} - 注文承諾。
     * PENDING → ACCEPTED、その後 REQ-010 で SQS 送信（order-info側）。
     * TODO: REQ-005
     */
    @PostMapping("/{restaurantId}/accept/{orderId}")
    public ResponseEntity<ActionResult> acceptOrder(
            @AuthenticationPrincipal String userId,
            @PathVariable String restaurantId,
            @PathVariable String orderId) {
        return ResponseEntity.ok(restaurantService.acceptOrder(userId, restaurantId, orderId));
    }

    /**
     * POST /api/restaurant-app/{restaurantId}/cooking-complete/{orderId} - 調理完了。
     * ACCEPTED → COOKING_COMPLETED
     * TODO: REQ-007
     */
    @PostMapping("/{restaurantId}/cooking-complete/{orderId}")
    public ResponseEntity<ActionResult> completeCooking(
            @AuthenticationPrincipal String userId,
            @PathVariable String restaurantId,
            @PathVariable String orderId) {
        return ResponseEntity.ok(restaurantService.completeCooking(userId, restaurantId, orderId));
    }
}
