package com.nttdata.eats.orderproxyai.mandate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

/** Issue #128のMandate取得・注文実行API DTO。 */
public final class AiOrderDtos {

    private AiOrderDtos() {}

    public record MandateResponse(IntentView intent, WalletView wallet) {}

    public record IntentView(
            long maxPerCart,
            Set<String> allowedMerchants,
            Set<String> allowedCategories,
            OffsetDateTime expiry,
            Set<String> allowedActions) {}

    public record WalletView(String currency, long balancePt, long budgetPt) {}

    public record ExecuteRequest(
            @NotBlank @Size(max = 128) String candidateId,
            boolean approved) {}

    public record ExecuteResponse(
            String status,
            String orderId,
            Long chargedPt,
            Long walletAfter,
            String rejectReason) {

        static ExecuteResponse executed(String orderId, long chargedPt, long walletAfter) {
            return new ExecuteResponse("EXECUTED", orderId, chargedPt, walletAfter, null);
        }

        static ExecuteResponse rejected(MandateValidationService.RejectReason reason) {
            return new ExecuteResponse("REJECTED", null, null, null, reason.name());
        }
    }

    public record CandidateRequest(
            @NotBlank @Size(max = 500) String promptText,
            @NotBlank @Size(max = 64) String merchantId) {}

    public record CandidateResponse(
            String candidateId,
            String merchantId,
            List<CartMandateStore.CartItem> items,
            long totalPt,
            int predictedDeliveryMinutes) {}
}