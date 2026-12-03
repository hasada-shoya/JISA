package com.nttdata.eats.orderproxyai.mandate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.CartItem;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.CartMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.ConsumerPolicy;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.IntentMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.PaymentMandate;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.RejectReason;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.ValidationContext;
import com.nttdata.eats.orderproxyai.mandate.MandateValidationService.ValidationResult;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MandateValidationServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-08-10T00:00:00Z"), ZoneId.of("Asia/Tokyo"));

    private MandateValidationService service;

    @BeforeEach
    void setUp() {
        service = new MandateValidationService(CLOCK);
    }

    @Test
    void should_allow_when_allConditionsAreSatisfied() {
        ValidationResult result = service.validate(validContext());

        assertTrue(result.allowed());
        assertNull(result.rejectReason());
    }

    @Test
    void should_rejectNotApproved_beforeOtherChecks() {
        assertRejected(contextWithCart(cart -> new CartMandate(
                cart.ownerUserId(), "STORE-NG", cart.items(), 5000, false)), RejectReason.NOT_APPROVED);
    }

    @Test
    void should_rejectCandidateOwnerMismatch() {
        assertRejected(contextWithCart(cart -> new CartMandate(
                "OTHER-USER", cart.merchantId(), cart.items(), cart.totalPt(), true)),
                RejectReason.CANDIDATE_OWNER_MISMATCH);
    }

    @Test
    void should_rejectDuplicateExecution() {
        ValidationContext context = validContext();
        assertRejected(new ValidationContext(
                context.authenticatedUserId(), context.intent(), context.cart(), context.payment(),
                context.consumerPolicy(), true), RejectReason.DUPLICATE_EXECUTION);
    }

    @Test
    void should_rejectAlcohol_when_ageIsNotVerified() {
        ValidationContext context = withItems(List.of(new CartItem("BEER-1", "alcohol", true)));
        assertRejected(new ValidationContext(
                context.authenticatedUserId(), context.intent(), context.cart(), context.payment(),
                new ConsumerPolicy(LocalDate.of(1990, 1, 1), false), false),
                RejectReason.ALCOHOL_AGE_RESTRICTED);
    }

    @Test
    void should_rejectAlcohol_when_consumerIsUnder20() {
        ValidationContext context = withItems(List.of(new CartItem("BEER-1", "alcohol", true)));
        assertRejected(new ValidationContext(
                context.authenticatedUserId(), context.intent(), context.cart(), context.payment(),
                new ConsumerPolicy(LocalDate.of(2007, 8, 11), true), false),
                RejectReason.ALCOHOL_AGE_RESTRICTED);
    }

    @Test
    void should_rejectActionNotAllowed() {
        assertRejected(contextWithIntent(intent -> new IntentMandate(
                intent.maxPerCart(), intent.allowedMerchants(), intent.allowedCategories(),
                intent.expiry(), Set.of("assemble_cart"))), RejectReason.ACTION_NOT_ALLOWED);
    }

    @Test
    void should_rejectExpiredMandate() {
        assertRejected(contextWithIntent(intent -> new IntentMandate(
                intent.maxPerCart(), intent.allowedMerchants(), intent.allowedCategories(),
                OffsetDateTime.parse("2026-08-10T08:59:59+09:00"), intent.allowedActions())),
                RejectReason.MANDATE_EXPIRED);
    }

    @Test
    void should_rejectMerchantNotAllowed() {
        assertRejected(contextWithCart(cart -> new CartMandate(
                cart.ownerUserId(), "STORE-NG", cart.items(), cart.totalPt(), true)),
                RejectReason.MERCHANT_NOT_ALLOWED);
    }

    @Test
    void should_rejectUnknownItem_beforeCategoryCheck() {
        ValidationContext context = withItems(List.of(new CartItem("UNKNOWN", "unknown", false)));
        assertRejected(context, RejectReason.UNKNOWN_ITEM);
    }

    @Test
    void should_rejectCategoryNotAllowed() {
        ValidationContext context = withItems(List.of(new CartItem("ITEM-2", "dessert", true)));
        assertRejected(context, RejectReason.CATEGORY_NOT_ALLOWED);
    }

    @Test
    void should_rejectMaxPerCartExceeded() {
        assertRejected(contextWithCart(cart -> new CartMandate(
                cart.ownerUserId(), cart.merchantId(), cart.items(), 2001, true)),
                RejectReason.MAX_PER_CART_EXCEEDED);
    }

    @Test
    void should_rejectPaymentAmountMismatch() {
        assertRejected(contextWithPayment(payment -> new PaymentMandate(
                999, payment.budgetPt(), payment.availableBalancePt())),
                RejectReason.PAYMENT_AMOUNT_MISMATCH);
    }

    @Test
    void should_rejectBudgetExceeded() {
        assertRejected(contextWithPayment(payment -> new PaymentMandate(
                payment.amountPt(), 999, payment.availableBalancePt())), RejectReason.BUDGET_EXCEEDED);
    }

    @Test
    void should_rejectInsufficientBalance() {
        assertRejected(contextWithPayment(payment -> new PaymentMandate(
                payment.amountPt(), payment.budgetPt(), 999)), RejectReason.INSUFFICIENT_BALANCE);
    }

    private ValidationContext validContext() {
        return new ValidationContext(
                "USER-1",
                new IntentMandate(
                        2000,
                        Set.of("STORE-7"),
                        Set.of("curry", "alcohol"),
                        OffsetDateTime.parse("2026-12-31T23:59:59+09:00"),
                        Set.of("assemble_cart", "authorize_payment")),
                new CartMandate(
                        "USER-1", "STORE-7", List.of(new CartItem("ITEM-1", "curry", true)), 1000, true),
                new PaymentMandate(1000, 3000, 3000),
                new ConsumerPolicy(LocalDate.of(1990, 1, 1), true),
                false);
    }

    private ValidationContext withItems(List<CartItem> items) {
        ValidationContext context = validContext();
        CartMandate cart = new CartMandate(
                context.cart().ownerUserId(), context.cart().merchantId(), items, context.cart().totalPt(), true);
        return new ValidationContext(
                context.authenticatedUserId(), context.intent(), cart, context.payment(),
                context.consumerPolicy(), false);
    }

    private ValidationContext contextWithCart(UnaryOperator<CartMandate> transform) {
        ValidationContext context = validContext();
        return new ValidationContext(
                context.authenticatedUserId(), context.intent(), transform.apply(context.cart()), context.payment(),
                context.consumerPolicy(), context.alreadyExecuted());
    }

    private ValidationContext contextWithIntent(UnaryOperator<IntentMandate> transform) {
        ValidationContext context = validContext();
        return new ValidationContext(
                context.authenticatedUserId(), transform.apply(context.intent()), context.cart(), context.payment(),
                context.consumerPolicy(), context.alreadyExecuted());
    }

    private ValidationContext contextWithPayment(UnaryOperator<PaymentMandate> transform) {
        ValidationContext context = validContext();
        return new ValidationContext(
                context.authenticatedUserId(), context.intent(), context.cart(), transform.apply(context.payment()),
                context.consumerPolicy(), context.alreadyExecuted());
    }

    private void assertRejected(ValidationContext context, RejectReason expected) {
        ValidationResult result = service.validate(context);

        assertEquals(false, result.allowed());
        assertEquals(expected, result.rejectReason());
    }
}