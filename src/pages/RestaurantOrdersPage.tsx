import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { ApiClientError, apiClient } from "../services/apiClient";
import { getAuthenticatedRestaurantId } from "../services/authSession";
import { formatDateTimeInJst } from "../lib/dateTime";
import { type OrderStatus, toOrderStatusLabel } from "../lib/orderStatus";

type RestaurantOrderItem = {
  productId: string;
  productName: string;
  quantity: number;
  unitPrice: number;
};

type RestaurantOrderResponse = {
  orderId: string;
  status: OrderStatus;
  totalAmount?: number;
  items?: RestaurantOrderItem[];
  createdAt?: string | null;
  orderedAt?: string;
  consumerEmail?: string | null;
  courierEmail?: string | null;
  courierCandidates?: Array<{
    rank: number;
    courierEmail: string | null;
    distanceKm: number | null;
  }>;
};

type OrderSummary = {
  orderId: string;
  orderStatus: OrderStatus;
  orderedAt: string;
  totalAmount: number;
  items: RestaurantOrderItem[];
  consumerEmail: string | null;
  courierEmail: string | null;
  courierCandidates: Array<{
    rank: number;
    courierEmail: string | null;
    distanceKm: number | null;
  }>;
};

type AlertKind = "info" | "warn" | "error";

type Alert = {
  kind: AlertKind;
  messageId: string;
  text: string;
};

type ErrorBody = { errorCode?: string; messageId?: string; message?: string };

type ActionResponse = {
  messageId?: string;
  message?: string;
};

type ActionType = "accept" | "markCookingComplete";

const ACCEPTANCE_BLOCKING_STATUSES: OrderStatus[] = [
  "STORE_ACCEPTED",
  "DELIVERY_SELECTION_IN_PROGRESS",
  "DELIVERY_ASSIGNED"
];
const MAX_CONCURRENT_ORDERS = 10;

function toStatusTagClass(status: OrderStatus): string {
  switch (status) {
    case "STORE_PENDING":
    case "STORE_ACCEPTED":
      return "tag-accent";
    case "DELIVERY_SELECTION_IN_PROGRESS":
    case "DELIVERY_ASSIGNED":
    case "COOKING_COMPLETED":
    case "OUT_FOR_DELIVERY":
      return "tag-accent-2";
    case "DELIVERED":
    case "RECEIVED":
      return "tag-neutral";
    case "SYSTEM_CANCELLED":
    case "USER_CANCELLED":
      return "tag-outline";
    default:
      return "tag-neutral";
  }
}

function toOrderSummary(order: RestaurantOrderResponse): OrderSummary {
  return {
    orderId: order.orderId,
    orderStatus: order.status,
    orderedAt: order.createdAt ?? order.orderedAt ?? "",
    totalAmount: order.totalAmount ?? 0,
    items: order.items ?? [],
    consumerEmail: order.consumerEmail ?? null,
    courierEmail: order.courierEmail ?? null,
    courierCandidates: order.courierCandidates ?? []
  };
}

function resolveErrorMessage(body: ErrorBody, fallbackMessageId: string): string {
  if (body.message !== undefined && body.message !== "") {
    return body.message;
  }
  const messageId = body.messageId ?? fallbackMessageId;
  return MESSAGE_FALLBACKS[messageId] ?? MESSAGE_FALLBACKS[fallbackMessageId];
}

export const MESSAGE_FALLBACKS: Record<string, string> = {
  "MSG-AUTH-003": "セッションの有効期限が切れました。再度ログインしてください。",
  "MSG-REST-001": "注文を承諾しました。現在の状態を一覧で確認できます。",
  "MSG-REST-002": "すでに承諾済みの注文です。注文一覧を更新してください。",
  "MSG-REST-003": "この注文を操作する権限がありません。",
  "MSG-REST-005": "注文一覧の取得に失敗しました。手動更新で再取得してください。",
  "MSG-REST-006": "注文状態の更新に失敗しました。時間をおいて再試行してください。",
  "MSG-STATUS-005": "現在の注文状態ではこの操作を実行できません。注文状態を確認してください。"
};

export function RestaurantOrdersPage(): JSX.Element {
  const navigate = useNavigate();
  const restaurantId = getAuthenticatedRestaurantId();
  const [orders, setOrders] = useState<OrderSummary[]>([]);
  const [selectedOrder, setSelectedOrder] = useState<OrderSummary | null>(null);
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [processingOrderId, setProcessingOrderId] = useState<string | null>(null);
  const [processingAction, setProcessingAction] = useState<ActionType | null>(null);
  const processingOrderCount = orders.filter((order) =>
    ACCEPTANCE_BLOCKING_STATUSES.includes(order.orderStatus)
  ).length;
  const hasReachedProcessingLimit = processingOrderCount >= MAX_CONCURRENT_ORDERS;

  const addAlert = useCallback((kind: AlertKind, messageId: string, text: string) => {
    setAlerts((prev) => [...prev, { kind, messageId, text }]);
  }, []);

  const fetchOrders = useCallback(async () => {
    if (restaurantId == null) {
      addAlert("error", "MSG-REST-003", MESSAGE_FALLBACKS["MSG-REST-003"]);
      navigate("/login");
      return;
    }
    try {
      const data = await apiClient.fetchJson<RestaurantOrderResponse[]>(
        `/api/restaurant-app/${restaurantId}/orders`,
        { method: "GET", requiresAuth: true }
      );
      const latestOrders = data.map(toOrderSummary);
      setOrders(latestOrders);
      setSelectedOrder((current) => current == null
        ? null
        : latestOrders.find((order) => order.orderId === current.orderId) ?? null);
    } catch (error: unknown) {
      if (!(error instanceof ApiClientError)) {
        addAlert("error", "MSG-REST-005", MESSAGE_FALLBACKS["MSG-REST-005"]);
        return;
      }
      if (error.payload.status === 401) {
        addAlert("info", "MSG-AUTH-003", MESSAGE_FALLBACKS["MSG-AUTH-003"]);
        navigate("/login");
        return;
      }
      const body: ErrorBody = {
        errorCode: error.payload.errorCode,
        messageId: error.payload.messageId,
        message: error.payload.message
      };
      const messageId = body.messageId != null && body.messageId !== "" ? body.messageId : "MSG-REST-005";
      addAlert("error", messageId, resolveErrorMessage(body, "MSG-REST-005"));
      return;
    }
  }, [addAlert, navigate, restaurantId]);

  const handleOrderAction = useCallback(async (orderId: string, actionType: ActionType) => {
    if (restaurantId == null) {
      addAlert("error", "MSG-REST-003", MESSAGE_FALLBACKS["MSG-REST-003"]);
      navigate("/login");
      return;
    }
    setProcessingOrderId(orderId);
    setProcessingAction(actionType);
    const endpoint = actionType === "accept"
      ? `/api/restaurant-app/${restaurantId}/accept/${orderId}`
      : `/api/restaurant-app/${restaurantId}/cooking-complete/${orderId}`;

    try {
      const result = await apiClient.fetchJson<ActionResponse>(
        endpoint,
        { method: "POST", requiresAuth: true }
      );
      if (actionType === "accept") {
        const messageId = result.messageId ?? "MSG-REST-001";
        addAlert("info", messageId, result.message ?? MESSAGE_FALLBACKS["MSG-REST-001"]);
      }
      await fetchOrders();
    } catch (error: unknown) {
      if (!(error instanceof ApiClientError)) {
        addAlert("error", "MSG-REST-006", MESSAGE_FALLBACKS["MSG-REST-006"]);
        return;
      }
      const body: ErrorBody = {
        errorCode: error.payload.errorCode,
        messageId: error.payload.messageId,
        message: error.payload.message
      };
      if (error.payload.status === 401) {
          addAlert("info", "MSG-AUTH-003", MESSAGE_FALLBACKS["MSG-AUTH-003"]);
          navigate("/login");
          return;
        }
      if (error.payload.status === 403) {
          addAlert("error", body.messageId ?? "MSG-REST-003", resolveErrorMessage(body, "MSG-REST-003"));
          return;
        }
      if (error.payload.status === 409) {
          await fetchOrders();
          if (body.errorCode === "DUPLICATE_ACCEPTANCE") {
            addAlert("error", body.messageId ?? "MSG-REST-002", resolveErrorMessage(body, "MSG-REST-002"));
          } else {
            addAlert("error", body.messageId ?? "MSG-STATUS-005", resolveErrorMessage(body, "MSG-STATUS-005"));
          }
          return;
        }
      addAlert("error", body.messageId ?? "MSG-REST-006", resolveErrorMessage(body, "MSG-REST-006"));
    } finally {
      setProcessingOrderId(null);
      setProcessingAction(null);
    }
  }, [addAlert, fetchOrders, navigate, restaurantId]);

  const handleAccept = useCallback(async (orderId: string) => {
    if (!window.confirm(`注文 ${orderId} を承諾しますか？`)) {
      return;
    }
    await handleOrderAction(orderId, "accept");
  }, [handleOrderAction]);

  const handleMarkCookingComplete = useCallback(async (orderId: string) => {
    if (!window.confirm(`注文 ${orderId} を調理完了に更新しますか？`)) {
      return;
    }
    await handleOrderAction(orderId, "markCookingComplete");
  }, [handleOrderAction]);

  useEffect(() => {
    void fetchOrders();
  }, [fetchOrders]);

  return (
    <section
      style={{
        width: "100%",
        maxWidth: "1160px",
        margin: "0 auto",
        border: "2px solid var(--color-divider)",
        background: "var(--color-bg)",
        boxShadow: "var(--shadow-md)"
      }}
    >
      <div className="nav">
        <span className="nav-brand">EATs 店舗管理</span>
        <h2
          className="section-label"
          style={{ margin: 0, marginRight: "auto" }}
        >
          店舗の注文管理
        </h2>
        <span className="tag tag-accent" style={{ flex: "none" }}>
          {orders.length}件
        </span>
      </div>

      <div style={{ padding: "20px 24px 28px" }}>
        {alerts.map((a, i) => (
          <div
            key={i}
            role="alert"
            className={`banner ${a.kind === "error" ? "banner-error" : "banner-toast"}`}
            style={{ marginBottom: "var(--space-2)" }}
          >
            <span className="banner-code">[{a.messageId}]</span>
            <span> {a.text}</span>
          </div>
        ))}

        <div
          style={{
            display: "flex",
            justifyContent: "flex-end",
            marginBottom: "var(--space-3)"
          }}
        >
          <button
            className="btn btn-secondary"
            onClick={() => { void fetchOrders(); }}
          >
            読み込み
          </button>
        </div>

        {orders.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-title">未処理の注文はありません</div>
            <div className="empty-state-body">
              新しい注文が届くとここに表示されます。最新の状態は読み込みで取得できます。
            </div>
            <button
              className="btn btn-primary"
              style={{ marginTop: "var(--space-3)" }}
              onClick={() => { void fetchOrders(); }}
            >
              再読み込み
            </button>
          </div>
        ) : (
          <div className="table-scroll">
            <table className="table" style={{ minWidth: "1060px" }}>
              <thead>
                <tr>
                  <th>注文ID</th>
                  <th>状態</th>
                  <th>注文日時</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((order) => (
                  <tr key={order.orderId}>
                    <td style={{ whiteSpace: "nowrap" }}>
                      <button
                        type="button"
                        className="btn btn-ghost mono"
                        style={{ padding: 0 }}
                        onClick={() => setSelectedOrder(order)}
                      >
                        {order.orderId}
                      </button>
                    </td>
                    <td style={{ whiteSpace: "nowrap" }}>
                      <span className={`tag ${toStatusTagClass(order.orderStatus)}`}>
                        {toOrderStatusLabel(order.orderStatus)}
                      </span>
                    </td>
                    <td style={{ whiteSpace: "nowrap", color: "var(--color-neutral-700)" }}>
                      {formatDateTimeInJst(order.orderedAt)}
                    </td>
                    <td style={{ whiteSpace: "nowrap" }}>
                      {order.orderStatus === "STORE_PENDING" && (
                        <button
                          className="btn btn-primary"
                          disabled={processingOrderId !== null || hasReachedProcessingLimit}
                          title={hasReachedProcessingLimit
                            ? "同時処理上限の10件に達しています。"
                            : undefined}
                          onClick={(e) => {
                            e.stopPropagation();
                            void handleAccept(order.orderId);
                          }}
                        >
                          {processingOrderId === order.orderId && processingAction === "accept" ? "処理中..." : "承諾"}
                        </button>
                      )}
                      {order.orderStatus === "DELIVERY_ASSIGNED" && (
                        <button
                          className="btn btn-primary"
                          disabled={processingOrderId === order.orderId}
                          onClick={(e) => {
                            e.stopPropagation();
                            void handleMarkCookingComplete(order.orderId);
                          }}
                        >
                          {processingOrderId === order.orderId && processingAction === "markCookingComplete" ? "更新中..." : "調理完了"}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {selectedOrder !== null && (
          <div className="card elev-sm" style={{ marginTop: "var(--space-4)" }}>
            <div className="section-label">注文詳細</div>
            <div className="card-title mono">{selectedOrder.orderId}</div>
            <hr className="hr" />
            <p style={{ margin: 0 }}>
              状態:{" "}
              <span className={`tag ${toStatusTagClass(selectedOrder.orderStatus)}`}>
                {toOrderStatusLabel(selectedOrder.orderStatus)}
              </span>
            </p>
            <p style={{ margin: 0 }} className="text-muted">
              注文日時: {formatDateTimeInJst(selectedOrder.orderedAt)}
            </p>
            <p style={{ margin: 0 }} className="text-muted">
              注文者メールアドレス: {selectedOrder.consumerEmail ?? "未取得"}
            </p>
            {selectedOrder.courierEmail != null ? (
              <p style={{ margin: 0 }} className="text-muted">
                配達者メールアドレス: {selectedOrder.courierEmail}
              </p>
            ) : selectedOrder.courierCandidates.length > 0 ? (
              <div>
                <div className="section-label" style={{ marginTop: "var(--space-2)" }}>
                  配達員候補(受諾待ち):
                </div>
                <ul style={{ margin: "var(--space-1) 0 0", paddingLeft: "1.2em" }}>
                  {selectedOrder.courierCandidates.map((candidate) => (
                    <li key={candidate.rank} style={{ fontSize: "var(--fs-body)" }}>
                      {candidate.rank}位: {candidate.courierEmail ?? "未取得"}
                      {candidate.distanceKm != null ? ` (${candidate.distanceKm}km)` : ""}
                    </li>
                  ))}
                </ul>
              </div>
            ) : (
              <p style={{ margin: 0 }} className="text-muted">配達者: 候補選定中</p>
            )}
            <hr className="hr" />
            <div className="table-scroll">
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
                  {selectedOrder.items.map((item) => (
                    <tr key={item.productId}>
                      <td>{item.productName}</td>
                      <td className="money" style={{ whiteSpace: "nowrap" }}>¥{item.unitPrice.toLocaleString("ja-JP")}</td>
                      <td>{item.quantity}</td>
                      <td className="money" style={{ whiteSpace: "nowrap" }}>¥{(item.unitPrice * item.quantity).toLocaleString("ja-JP")}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p style={{ margin: "var(--space-2) 0 0", textAlign: "right" }}>
              <strong className="money" style={{ fontSize: "var(--fs-title)" }}>合計: ¥{selectedOrder.totalAmount.toLocaleString("ja-JP")}</strong>
            </p>
          </div>
        )}
      </div>
    </section>
  );
}
