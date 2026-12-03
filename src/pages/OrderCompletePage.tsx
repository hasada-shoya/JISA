import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { ApiClientError, apiClient, ORDER_API_TIMEOUT_MS } from "../services/apiClient";
import { type OrderStatus, toOrderStatusLabel } from "../lib/orderStatus";
import { toPaymentMethodLabel } from "../lib/paymentMethod";

type OrderCompleteLocationState = {
  orderId?: string;
};

type OrderDetail = {
  orderId: string;
  status: OrderStatus;
  deliveryAddress?: string;
  paymentMethod?: string;
  predictedDeliveryMinutes?: number | null;
  restaurantName?: string | null;
  restaurantEmail?: string | null;
  items?: Array<{
    itemId: string;
    itemName: string;
    unitPrice: number;
    quantity: number;
  }>;
};

const MSG_AUTH_003 = "セッションの有効期限が切れました。再度ログインしてください。";
const MSG_ORDER_005 = "注文情報の取得に失敗しました。注文一覧から再度選択してください。";
const MSG_ORDER_009 = "注文詳細の取得に失敗しました。時間をおいて再取得してください。";

function statusTagClass(status: OrderStatus): string {
  switch (status) {
    case "STORE_PENDING":
    case "STORE_ACCEPTED":
      return "tag tag-accent";
    case "DELIVERY_SELECTION_IN_PROGRESS":
    case "DELIVERY_ASSIGNED":
    case "COOKING_COMPLETED":
    case "OUT_FOR_DELIVERY":
      return "tag tag-accent-2";
    case "DELIVERED":
    case "RECEIVED":
      return "tag tag-neutral";
    case "SYSTEM_CANCELLED":
    case "USER_CANCELLED":
      return "tag tag-outline";
    default:
      return "tag tag-neutral";
  }
}

export function OrderCompletePage(): JSX.Element {
  const location = useLocation();
  const navigate = useNavigate();
  const state = location.state as OrderCompleteLocationState | null;
  const orderId = typeof state?.orderId === "string" && state.orderId !== "" ? state.orderId : null;

  const [orderDetail, setOrderDetail] = useState<OrderDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    if (!orderId) {
      navigate("/consumer/top", { replace: true });
      return;
    }

    const fetchOrderDetail = async () => {
      try {
        const data = await apiClient.fetchJson<OrderDetail>(
          `/api/orders/${orderId}`,
          { method: "GET", requiresAuth: true, timeoutMs: ORDER_API_TIMEOUT_MS }
        );
        setOrderDetail(data);
      } catch (error: unknown) {
        if (error instanceof ApiClientError) {
          if (error.payload.messageId === "MSG-AUTH-003" || error.payload.status === 401) {
            setErrorMessage(MSG_AUTH_003);
            navigate("/login");
            return;
          }
          if (error.payload.messageId === "MSG-ORDER-005" || error.payload.status === 404) {
            setErrorMessage(MSG_ORDER_005);
            return;
          }
          if (error.payload.messageId === "MSG-ORDER-009") {
            setErrorMessage(MSG_ORDER_009);
            return;
          }
          if (error.payload.status === 404) {
            setErrorMessage(MSG_ORDER_005);
            return;
          }
          if (error.payload.status >= 500) {
            setErrorMessage(MSG_ORDER_009);
            return;
          }
          setErrorMessage(error.payload.message || MSG_ORDER_009);
          return;
        }
        setErrorMessage("通信エラーが発生しました。");
      } finally {
        setLoading(false);
      }
    };

    fetchOrderDetail();
  }, [orderId, navigate]);

  const handleViewOrderStatus = () => {
    navigate("/consumer/status");
  };

  return (
    <section className="order-complete-page" style={{ padding: "44px 22px" }}>
      {errorMessage && (
        <div className="banner banner-error" style={{ marginBottom: "var(--space-3)" }}>
          {errorMessage}
        </div>
      )}
      {loading ? (
        <p className="spinner-row">
          <span className="spinner" aria-hidden="true" />
          読み込み中...
        </p>
      ) : (
        <div>
          {orderDetail ? (
            <div>
              <h1
                style={{
                  fontFamily: "var(--font-heading)",
                  fontWeight: 800,
                  fontSize: "var(--fs-display)",
                  lineHeight: 1.05,
                }}
              >
                注文完了
              </h1>

              <hr className="hr" />

              <h2
                style={{
                  fontFamily: "var(--font-heading)",
                  fontWeight: 800,
                  fontSize: "var(--fs-strong)",
                  margin: "0 0 var(--space-3)",
                }}
              >
                注文が完了しました
              </h2>

              <div className="eyebrow">orderId</div>
              <div className="mono" style={{ fontSize: "var(--fs-strong)" }}>
                {orderDetail.orderId}
              </div>

              <div className="eyebrow" style={{ marginTop: "12px" }}>
                orderStatus
              </div>
              <div style={{ marginTop: "4px" }}>
                <span className={statusTagClass(orderDetail.status)}>
                  {toOrderStatusLabel(orderDetail.status)}
                </span>
              </div>

              <hr className="hr" />

              <div className="order-summary">
                <dl
                  style={{
                    display: "grid",
                    gridTemplateColumns: "auto 1fr",
                    columnGap: "var(--space-3)",
                    rowGap: "var(--space-2)",
                    margin: 0,
                  }}
                >
                  <dt className="text-muted">注文状態:</dt>
                  <dd style={{ margin: 0 }}>{toOrderStatusLabel(orderDetail.status)}</dd>
                  <dt className="text-muted">店舗名:</dt>
                  <dd style={{ margin: 0 }}>{orderDetail.restaurantName ?? '未取得'}</dd>
                  <dt className="text-muted">店舗メールアドレス:</dt>
                  <dd style={{ margin: 0 }}>{orderDetail.restaurantEmail ?? '未取得'}</dd>
                  <dt className="text-muted">配達先住所:</dt>
                  <dd style={{ margin: 0 }}>{orderDetail.deliveryAddress ?? '未取得'}</dd>
                  <dt className="text-muted">支払い方法:</dt>
                  <dd style={{ margin: 0 }}>{toPaymentMethodLabel(orderDetail.paymentMethod)}</dd>
                  {orderDetail.predictedDeliveryMinutes !== null && (
                    <>
                      <dt className="text-muted">予測配達時間:</dt>
                      <dd style={{ margin: 0 }}>{orderDetail.predictedDeliveryMinutes}分</dd>
                    </>
                  )}
                </dl>

                <div className="section-label" style={{ marginTop: "var(--space-4)" }}>
                  注文商品
                </div>
                <div className="table-scroll" style={{ marginTop: "var(--space-2)" }}>
                  <table className="table">
                    <thead>
                      <tr>
                        <th>商品名</th>
                        <th>単価</th>
                        <th>数量</th>
                        <th>小計</th>
                      </tr>
                    </thead>
                    <tbody>
                      {orderDetail.items?.map((line) => (
                        <tr key={line.itemId}>
                          <td>{line.itemName}</td>
                          <td className="money">¥{line.unitPrice}</td>
                          <td>{line.quantity}</td>
                          <td className="money">¥{line.unitPrice * line.quantity}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div
                  className="total"
                  style={{
                    display: "flex",
                    justifyContent: "space-between",
                    alignItems: "baseline",
                    marginTop: "var(--space-3)",
                  }}
                >
                  <span className="text-muted">合計</span>
                  <strong className="money" style={{ fontSize: "var(--fs-strong)" }}>
                    ¥
                    {(orderDetail.items ?? []).reduce(
                      (sum, line) => sum + line.unitPrice * line.quantity,
                      0
                    )}
                  </strong>
                </div>
              </div>

              <button
                className="btn btn-primary btn-block"
                style={{ marginTop: "var(--space-5)" }}
                onClick={handleViewOrderStatus}
              >
                注文状況を見る
              </button>
              <button
                className="btn btn-secondary btn-block"
                onClick={() => navigate("/consumer/top")}
              >
                店舗一覧に戻る
              </button>
            </div>
          ) : (
            <p className="text-muted">注文情報を取得できませんでした。</p>
          )}
        </div>
      )}
    </section>
  );
}
