// 支払い方法は credit_card / cash のみ。points は運用上存在しないため UI では扱わない。
const PAYMENT_METHOD_LABELS: Readonly<Record<string, string>> = {
  credit_card: "クレジットカード",
  cash: "現金"
};

export function toPaymentMethodLabel(paymentMethod: string | null | undefined): string {
  if (paymentMethod == null || paymentMethod.trim() === "") {
    return "未登録";
  }
  return PAYMENT_METHOD_LABELS[paymentMethod] ?? "その他";
}