package com.nttdata.eats.orderinfo.order.controller;

import com.nttdata.eats.orderinfo.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** delivery-selection からの内部通知を受け付けるController。 */
@RestController
@RequestMapping("/internal/orders")
public class InternalDeliverySelectionController {

    private final OrderService orderService;

    public InternalDeliverySelectionController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/{orderId}/delivery-selection/no-candidate")
    public ResponseEntity<Void> notifyNoCandidate(
            @PathVariable String orderId,
            @Valid @RequestBody NoCandidateRequest request) {
        orderService.cancelDeliverySelection(
                orderId, request.selectionRequestId(), request.reasonCode());
        return ResponseEntity.noContent().build();
    }

    public record NoCandidateRequest(
            @NotBlank String selectionRequestId,
            @NotBlank String reasonCode) {
    }
}