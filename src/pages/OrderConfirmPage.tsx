
import { ChangeEvent, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
  ApiClientError,
  apiClient,
  DELIVERY_PREDICT_TIMEOUT_MS,
  ORDER_API_TIMEOUT_MS
} from "../services/apiClient";
import type { OrderStatus } from "../lib/orderStatus";

type OrderConfirmLocationState = {
  storeId?: string;
  items?: Array<{
    itemId: string;
    itemName?: string;
    unitPrice?: number;
    quantity: number;
  }>;
};

type DeliveryTimePredictRequest = {
  storeId: string;
  paymentMethod: string;
  items: Array<{ productId: string; quantity: number }>;
  deviceType: string;
  isAppChannel: boolean;
  orderDateTime: string;
};

type DeliveryTimePredictResponse = {
  estimatedDeliveryMinutes: number;
  fallbackUsed?: boolean;
  messageId?: string | null;
};

type CreateOrderResponse = {
  orderId: string;
  orderStatus: OrderStatus;
};

type DeliveryAddressResponse = {
  deliveryAddress: string | null;
};

const MSG_ORDER_001 = "入力内容を確認してください。";
const MSG_ORDER_004 = "在庫が不足しているため注文を確定できません。商品または数量を変更してください。";
const MSG_ORDER_006 = "注文登録に失敗しました。入力内容を確認して再試行してください。";
const MSG_ORDER_010 = "異なる店舗の商品を同一注文に追加できません。店舗を1つ選択して再度注文してください。";
const MSG_AUTH_002 = "ログインしてください。";
const MSG_AIO_003 = "送信中です。注文ボタンは 1 回だけ押してください。";
const DEFAULT_PREDICTED_DELIVERY_MINUTES = 45;

function normalizePredictedMinutes(predictedMinutes: number): number {
  if (!Number.isFinite(predictedMinutes) || predictedMinutes <= 0) {
    throw new Error("Invalid predicted delivery minutes");
  }
  return Math.round(predictedMinutes);
}

function formatEstimatedDeliveryTime(predictedMinutes: number): string {
  const estimated = new Date(Date.now() + predictedMinutes * 60_000);
  const hours = estimated.getHours().toString().padStart(2, "0");
  const minutes = estimated.getMinutes().toString().padStart(2, "0");
  return `${hours}:${minutes}`;
}

function resolveDeviceType(): "pc" | "android" | "iphone" | "other" {
  const userAgent = window.navigator?.userAgent?.toLowerCase() ?? "";
  if (userAgent.includes("iphone") || userAgent.includes("ipad") || userAgent.includes("ios")) {
    return "iphone";
  }
  if (userAgent.includes("android")) {
    return "android";
  }
  if (userAgent.includes("windows") || userAgent.includes("macintosh") || userAgent.includes("linux")) {
    return "pc";
  }
  return "other";
}

function resolveErrorMessage(error: unknown, defaultMessage: string): string {
  if (error instanceof ApiClientError) {
    if (error.payload.errorCode === "API_TIMEOUT") {
      return defaultMessage;
    }
    switch (error.payload.messageId) {
      case "MSG-AUTH-002":
        return MSG_AUTH_002;
      case "MSG-ORDER-001":
        return MSG_ORDER_001;
      case "MSG-ORDER-004":
        return MSG_ORDER_004;
      case "MSG-ORDER-006":
        return MSG_ORDER_006;
      case "MSG-ORDER-010":
        return MSG_ORDER_010;
      case "MSG-AIO-003":
        return MSG_AIO_003;
      default:
        return error.payload.message || defaultMessage;
    }
  }
  return defaultMessage;
}

export function OrderConfirmPage(): JSX.Element {
  const location = useLocation();
  const navigate = useNavigate();
  const state = location.state as OrderConfirmLocationState | null;
  const storeId = typeof state?.storeId === "string" ? state.storeId : null;
  const items = Array.isArray(state?.items) ? state.items : [];
  const totalAmount = items.reduce((total, item) => {
    const unitPrice = Number.isFinite(item.unitPrice) ? item.unitPrice ?? 0 : 0;
    return total + unitPrice * item.quantity;
  }, 0);

  const [formData, setFormData] = useState({
    paymentMethod: "credit_card"
  });

  const [predictedMinutes, setPredictedMinutes] = useState<number | null>(null);
  const [fallbackUsed, setFallbackUsed] = useState<boolean>(false);
  const [predictionLoading, setPredictionLoading] = useState<boolean>(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [predictMessage, setPredictMessage] = useState<string | null>(null);
  const [defaultAddress, setDefaultAddress] = useState<string | null>(null);
  const idempotencyKeyRef = useRef<string | null>(null);

  useEffect(() => {
    if (!storeId || items.length === 0) {
      navigate("/consumer/products");
      return;
    }
    void handlePredictDeliveryTime();
  }, [storeId, items, navigate, formData.paymentMethod]);

  useEffect(() => {
    if (!storeId || items.length === 0) {
      return;
    }
    let active = true;
    apiClient.fetchJson<DeliveryAddressResponse>(
      "/api/orders/delivery-address",
      { method: "GET", requiresAuth: true, timeoutMs: ORDER_API_TIMEOUT_MS }
    )
      .then((response) => {
        if (active) {
          setDefaultAddress(response?.deliveryAddress ?? null);
        }
      })
      .catch(() => {
        if (active) {
          setDefaultAddress(null);
        }
      });
    return () => {
      active = false;
    };
  }, [storeId, items]);

  const handleInputChange = (
    e: ChangeEvent<HTMLInputElement | HTMLSelectElement>
  ) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: value
    }));
  };

  const handlePredictDeliveryTime = async () => {
    if (!formData.paymentMethod || !storeId || items.length === 0) {
      setPredictMessage(MSG_ORDER_001);
      setFallbackUsed(false);
      setPredictedMinutes(null);
      return;
    }

    setPredictionLoading(true);
    setPredictMessage(null);

    try {
      const request: DeliveryTimePredictRequest = {
        storeId,
        paymentMethod: formData.paymentMethod,
        items: items.map((item) => ({ productId: item.itemId, quantity: item.quantity })),
        deviceType: resolveDeviceType(),
        isAppChannel: false,
        orderDateTime: new Date().toISOString()
      };

      const response = await apiClient.fetchJson<DeliveryTimePredictResponse>("/api/orders/delivery-estimate", {
        method: "POST",
        body: JSON.stringify(request),
        requiresAuth: true,
        timeoutMs: DELIVERY_PREDICT_TIMEOUT_MS
      });

      setPredictedMinutes(normalizePredictedMinutes(response.estimatedDeliveryMinutes));
      setFallbackUsed(response.fallbackUsed === true);
    } catch (error: unknown) {
      const message = resolveErrorMessage(error, MSG_ORDER_001);
      setPredictMessage(message);
      setPredictedMinutes(null);
      setFallbackUsed(false);
      if (message === MSG_AUTH_002) {
        navigate("/login");
      }
    } finally {
      setPredictionLoading(false);
    }
  };

  const handleSubmitOrder = async () => {
    if (!formData.paymentMethod) {
      setErrorMessage(MSG_ORDER_001);
      return;
    }

    setSubmitting(true);
    setErrorMessage(null);

    try {
      idempotencyKeyRef.current ??= typeof crypto.randomUUID === "function"
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random()}`;
      const predictedMinutesForOrder = predictedMinutes ?? DEFAULT_PREDICTED_DELIVERY_MINUTES;
      const payload = {
        storeId,
        paymentMethod: formData.paymentMethod,
        items: items.map((item) => ({ productId: item.itemId, quantity: item.quantity })),
        predictedDeliveryMinutes: predictedMinutesForOrder,
        deliveryFee: 0,
        deviceType: resolveDeviceType(),
        isAppChannel: false
      };

      const response = await apiClient.fetchJson<CreateOrderResponse>("/api/orders", {
        method: "POST",
        headers: { "X-Idempotency-Key": idempotencyKeyRef.current },
        body: JSON.stringify(payload),
        requiresAuth: true,
        timeoutMs: ORDER_API_TIMEOUT_MS
      });

      navigate("/consumer/complete", {
        state: { orderId: response.orderId }
      });
    } catch (error: unknown) {
      const message = resolveErrorMessage(error, MSG_ORDER_006);
      setErrorMessage(message);
      if (message === MSG_AUTH_002) {
        navigate("/login");
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="order-confirm-page" style={{ padding: "var(--space-4)" }}>
      <h1
        style={{
          fontFamily: "var(--font-heading)",
          fontWeight: 800,
          fontSize: "var(--fs-title)",
          margin: "0 0 var(--space-4)"
        }}
      >
        注文確認
      </h1>

      {errorMessage && (
        <div className="banner banner-error" role="alert" style={{ marginBottom: "var(--space-3)" }}>
          {errorMessage}
        </div>
      )}
      {predictMessage && (
        <div className="banner banner-toast" style={{ marginBottom: "var(--space-3)" }}>
          {predictMessage}
        </div>
      )}

      <form>
        <div style={{ marginBottom: "var(--space-3)" }}>
          <div className="section-label">配達先（既定）</div>
          <p style={{ fontSize: "var(--fs-body)", margin: "var(--space-1) 0 0" }}>{defaultAddress ?? "未登録"}</p>
          <p className="text-muted" style={{ fontSize: "var(--fs-caption)", margin: "var(--space-1) 0 0" }}>
            ログイン利用者の既定配達先を使用します（変更不可）。
          </p>
        </div>

        <hr className="hr" />

        <div style={{ marginBottom: "var(--space-3)" }}>
          <div className="section-label" style={{ marginBottom: "var(--space-2)" }}>支払い方法</div>
          <label htmlFor="paymentMethod" className="text-muted" style={{ display: "none" }}>支払い方法 *</label>
          <div className="seg" style={{ width: "100%" }}>
            <label className="seg-opt" style={{ flex: 1 }}>
              <input
                type="radio"
                id="paymentMethod"
                name="paymentMethod"
                value="credit_card"
                checked={formData.paymentMethod === "credit_card"}
                onChange={handleInputChange}
              />
              クレジットカード
            </label>
            <label className="seg-opt" style={{ flex: 1 }}>
              <input
                type="radio"
                name="paymentMethod"
                value="cash"
                checked={formData.paymentMethod === "cash"}
                onChange={handleInputChange}
              />
              現金
            </label>
          </div>
        </div>

        <div
          style={{
            marginBottom: "var(--space-3)",
            padding: "12px",
            background: "var(--color-surface)"
          }}
        >
          <div
            className="text-muted"
            style={{ fontSize: "var(--fs-caption)", letterSpacing: "0.08em", textTransform: "uppercase" }}
          >
            予測配達時間
          </div>

          {predictionLoading && (
            <div className="spinner-row" style={{ marginTop: "var(--space-2)" }}>
              <div className="spinner" />
              <span style={{ fontSize: "var(--fs-body)" }}>配達予測を計算中...</span>
            </div>
          )}

          {!predictionLoading && predictedMinutes !== null && (
            <>
              <div style={{ display: "flex", alignItems: "baseline", gap: "8px", marginTop: "2px" }}>
                <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800, fontSize: "var(--fs-display)", lineHeight: 1 }}>
                  {predictedMinutes}
                </span>
                <span style={{ fontSize: "var(--fs-body)" }}>分</span>
              </div>
              <p style={{ fontSize: "var(--fs-body)", margin: "var(--space-1) 0 0" }}>
                {formatEstimatedDeliveryTime(predictedMinutes)}頃にお届け予定です{fallbackUsed ? "（目安）" : ""}
              </p>
              {fallbackUsed && (
                <div style={{ fontSize: "var(--fs-caption)", color: "var(--color-accent-700)", marginTop: "var(--space-1)" }}>
                  外部情報の取得状況により、推定値を表示しています。
                </div>
              )}
            </>
          )}

          {!predictionLoading && predictedMinutes === null && (
            <p style={{ fontSize: "var(--fs-body)", margin: "var(--space-2) 0 0" }}>配達予測時間: 取得不可</p>
          )}

          {predictMessage && (
            <div style={{ fontSize: "var(--fs-caption)", color: "var(--color-accent-700)", marginTop: "var(--space-1)" }}>
              配達予測が取得不可でも注文は継続可能です。
            </div>
          )}

          <button
            type="button"
            className="btn btn-secondary"
            onClick={handlePredictDeliveryTime}
            disabled={submitting || predictionLoading}
            style={{ marginTop: "var(--space-2)" }}
          >
            {predictionLoading ? "配達予測を計算中..." : "配達予測時間を確認"}
          </button>
        </div>

        <hr className="hr" />

        <div style={{ marginBottom: "var(--space-3)" }}>
          <div className="section-label" style={{ marginBottom: "var(--space-1)" }}>注文内容</div>
          {items.map((item) => {
            const unitPrice = Number.isFinite(item.unitPrice) ? item.unitPrice ?? 0 : 0;
            return (
              <div
                key={item.itemId}
                style={{
                  display: "flex",
                  gap: "10px",
                  padding: "8px 0",
                  borderBottom: "1px solid var(--color-divider)",
                  fontSize: "var(--fs-body)"
                }}
              >
                <span style={{ flex: 1 }}>{item.itemName ?? item.itemId}</span>
                <span className="text-muted">¥{unitPrice.toLocaleString("ja-JP")}</span>
                <span style={{ color: "var(--color-neutral-700)" }}>×{item.quantity}</span>
                <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800 }}>
                  ¥{(unitPrice * item.quantity).toLocaleString("ja-JP")}
                </span>
              </div>
            );
          })}

          <div style={{ display: "flex", justifyContent: "space-between", fontSize: "var(--fs-body)", padding: "8px 0 2px" }}>
            <span>小計</span>
            <span>¥{totalAmount.toLocaleString("ja-JP")}</span>
          </div>
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: "var(--fs-body)" }}>
            <span>配送料</span>
            <span>¥{(0).toLocaleString("ja-JP")}</span>
          </div>
          <div
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "baseline",
              paddingTop: "8px",
              marginTop: "8px",
              borderTop: "2px solid var(--color-divider)"
            }}
          >
            <span style={{ fontSize: "var(--fs-body)" }}>合計</span>
            <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800, fontSize: "var(--fs-title)" }}>
              ¥{totalAmount.toLocaleString("ja-JP")}
            </span>
          </div>
        </div>

        <button
          type="button"
          className="btn btn-primary btn-block"
          onClick={handleSubmitOrder}
          disabled={submitting}
        >
          {submitting ? "処理中..." : "注文を確定"}
        </button>
        <p className="text-muted" style={{ fontSize: "var(--fs-caption)", marginTop: "var(--space-2)" }}>
          注文は店舗の受付順に処理されます。
        </p>
      </form>
    </section>
  );
}
