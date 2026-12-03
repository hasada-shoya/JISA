package com.nttdata.eats.orderproxyai.mandate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/** 注文実行前にMandateと年齢ポリシーを決定論的に検証する。 */
@Service
public class MandateValidationService {

    private static final String AUTHORIZE_PAYMENT = "authorize_payment";
    private static final String ALCOHOL_CATEGORY = "alcohol";
    private static final int LEGAL_DRINKING_AGE = 20;
    private static final ZoneId POLICY_ZONE = ZoneId.of("Asia/Tokyo");

    private final Clock clock;

    public MandateValidationService() {
        this(Clock.system(POLICY_ZONE));
    }

    MandateValidationService(Clock clock) {
        this.clock = clock;
    }

    /** 設計で定めた順序に従い、最初の拒否理由または許可を返す。 */
    public ValidationResult validate(ValidationContext context) {
        CartMandate cart = context.cart();
        IntentMandate intent = context.intent();
        PaymentMandate payment = context.payment();

        if (!cart.userApproved()) {
            return ValidationResult.rejected(RejectReason.NOT_APPROVED);
        }
        if (!cart.ownerUserId().equals(context.authenticatedUserId())) {
            return ValidationResult.rejected(RejectReason.CANDIDATE_OWNER_MISMATCH);
        }
        if (context.alreadyExecuted()) {
            return ValidationResult.rejected(RejectReason.DUPLICATE_EXECUTION);
        }
        if (containsAlcohol(cart.items()) && !isAdultVerified(context.consumerPolicy())) {
            return ValidationResult.rejected(RejectReason.ALCOHOL_AGE_RESTRICTED);
        }
        if (!intent.allowedActions().contains(AUTHORIZE_PAYMENT)) {
            return ValidationResult.rejected(RejectReason.ACTION_NOT_ALLOWED);
        }
        if (!intent.expiry().isAfter(OffsetDateTime.now(clock))) {
            return ValidationResult.rejected(RejectReason.MANDATE_EXPIRED);
        }
        if (!intent.allowedMerchants().contains(cart.merchantId())) {
            return ValidationResult.rejected(RejectReason.MERCHANT_NOT_ALLOWED);
        }

        RejectReason itemRejection = validateItems(cart.items(), intent.allowedCategories());
        if (itemRejection != null) {
            return ValidationResult.rejected(itemRejection);
        }
        if (cart.totalPt() > intent.maxPerCart()) {
            return ValidationResult.rejected(RejectReason.MAX_PER_CART_EXCEEDED);
        }
        if (payment.amountPt() != cart.totalPt()) {
            return ValidationResult.rejected(RejectReason.PAYMENT_AMOUNT_MISMATCH);
        }
        if (cart.totalPt() > payment.budgetPt()) {
            return ValidationResult.rejected(RejectReason.BUDGET_EXCEEDED);
        }
        if (cart.totalPt() > payment.availableBalancePt()) {
            return ValidationResult.rejected(RejectReason.INSUFFICIENT_BALANCE);
        }
        return ValidationResult.permitted();
    }

    private RejectReason validateItems(List<CartItem> items, Set<String> allowedCategories) {
        for (CartItem item : items) {
            if (!item.knownItem()) {
                return RejectReason.UNKNOWN_ITEM;
            }
            if (!allowedCategories.contains(item.category())) {
                return RejectReason.CATEGORY_NOT_ALLOWED;
            }
        }
        return null;
    }

    private boolean containsAlcohol(List<CartItem> items) {
        return items.stream().anyMatch(item -> ALCOHOL_CATEGORY.equals(item.category()));
    }

    private boolean isAdultVerified(ConsumerPolicy consumerPolicy) {
        if (!consumerPolicy.ageVerified() || consumerPolicy.birthDate() == null) {
            return false;
        }
        LocalDate today = LocalDate.now(clock.withZone(POLICY_ZONE));
        return ChronoUnit.YEARS.between(consumerPolicy.birthDate(), today) >= LEGAL_DRINKING_AGE;
    }

    public record ValidationContext(
            String authenticatedUserId,
            IntentMandate intent,
            CartMandate cart,
            PaymentMandate payment,
            ConsumerPolicy consumerPolicy,
            boolean alreadyExecuted) {}

    public record IntentMandate(
            long maxPerCart,
            Set<String> allowedMerchants,
            Set<String> allowedCategories,
            OffsetDateTime expiry,
            Set<String> allowedActions) {}

    public record CartMandate(
            String ownerUserId,
            String merchantId,
            List<CartItem> items,
            long totalPt,
            boolean userApproved) {}

    public record CartItem(String itemId, String category, boolean knownItem) {}

    public record PaymentMandate(long amountPt, long budgetPt, long availableBalancePt) {}

    public record ConsumerPolicy(LocalDate birthDate, boolean ageVerified) {}

    public record ValidationResult(boolean allowed, RejectReason rejectReason) {
        private static ValidationResult permitted() {
            return new ValidationResult(true, null);
        }

        private static ValidationResult rejected(RejectReason rejectReason) {
            return new ValidationResult(false, rejectReason);
        }
    }

    public enum RejectReason {
        NOT_APPROVED,
        CANDIDATE_NOT_FOUND,
        CANDIDATE_OWNER_MISMATCH,
        ALCOHOL_AGE_RESTRICTED,
        ACTION_NOT_ALLOWED,
        MANDATE_EXPIRED,
        MERCHANT_NOT_ALLOWED,
        CATEGORY_NOT_ALLOWED,
        UNKNOWN_ITEM,
        MAX_PER_CART_EXCEEDED,
        PAYMENT_AMOUNT_MISMATCH,
        BUDGET_EXCEEDED,
        INSUFFICIENT_BALANCE,
        DUPLICATE_EXECUTION,
        CANDIDATE_MISMATCH,
        ORDER_SERVICE_FAILED
    }
}