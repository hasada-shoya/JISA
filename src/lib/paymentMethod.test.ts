import { describe, expect, it } from "vitest";
import { toPaymentMethodLabel } from "./paymentMethod";

describe("toPaymentMethodLabel", () => {
  it.each([
    ["credit_card", "クレジットカード"],
    ["cash", "現金"],
    ["points", "その他"],
    [null, "未登録"],
    ["bank_transfer", "その他"]
  ])("should_returnJapaneseLabel_when_paymentMethodIs%j", (paymentMethod, expected) => {
    expect(toPaymentMethodLabel(paymentMethod)).toBe(expected);
  });
});