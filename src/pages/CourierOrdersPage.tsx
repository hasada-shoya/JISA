import { useCallback, useEffect, useState } from "react";
import { ApiClientError, apiClient } from "../services/apiClient";
import { type OrderStatus, toOrderStatusLabel } from "../lib/orderStatus";

export { toOrderStatusLabel } from "../lib/orderStatus";

type CourierAssignment = {
  orderId: string;
  orderStatus: OrderStatus;
  restaurantId?: string;
  restaurantName?: string;
  // API は返すが、現行版に合わせて UI では表示しない（レビュー指摘 2026-08-26）
  restaurantEmail?: string;
  consumerEmail?: string;
  deliveryAddress?: string;
  distance?: number;
  selectionRequestId?: string;
  // API は返すが、現行版に合わせて UI では表示しない（レビュー指摘 2026-08-26）
  estimatedTravelMinutes?: number;
  maxConcurrentDeliveries?: number;
};

type ErrorResponse = {
  status: number;
  errorCode: string;
  messageId: string;
  message: string;
  traceId: string;
};

export const MESSAGE_FALLBACKS: Record<string, string> = {
  "MSG-AUTH-003": "セッションの有効期限が切れました。再度ログインしてください。",
  "MSG-DELI-002": "すでに受諾済みの依頼です。配達依頼一覧を更新してください。",
  "MSG-DELI-003": "この配達依頼を操作する権限がありません。",
  "MSG-DELI-005": "配達依頼一覧の取得に失敗しました。手動更新で再取得してください。",
  "MSG-DELI-006": "配達状態の更新に失敗しました。時間をおいて再試行してください。",
  "MSG-DELIVERY-006": "担当可能件数の上限に達しています。担当中の配達を完了してから再度お試しください。",
  "MSG-STATUS-005": "現在の注文状態ではこの操作を実行できません。注文状態を確認してください。"
};

type CourierActionType = "accept" | "pickedUp" | "delivered";

export function toDisplayMessage(error: ErrorResponse): string {
  return error.message || MESSAGE_FALLBACKS[error.messageId] || "予期しないエラーが発生しました。";
}

export function toFallbackMessage(
  status: number,
  defaultMessageId: "MSG-DELI-005" | "MSG-DELI-006" | "MSG-STATUS-005"
): string {
  if (status === 401) {
    return MESSAGE_FALLBACKS["MSG-AUTH-003"];
  }
  if (status === 409) {
    return MESSAGE_FALLBACKS["MSG-STATUS-005"];
  }
  return MESSAGE_FALLBACKS[defaultMessageId];
}

export function CourierOrdersPage(): JSX.Element {
  const [assignments, setAssignments] = useState<CourierAssignment[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [refreshing, setRefreshing] = useState<boolean>(false);
  const [processingAction, setProcessingAction] = useState<{ orderId: string; action: CourierActionType } | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const maxConcurrentDeliveries = assignments[0]?.maxConcurrentDeliveries ?? 3;
  const activeDeliveryCount = assignments.filter((assignment) =>
    ["DELIVERY_ASSIGNED", "COOKING_COMPLETED", "OUT_FOR_DELIVERY"].includes(assignment.orderStatus)
  ).length;
  const hasReachedDeliveryLimit = activeDeliveryCount >= maxConcurrentDeliveries;

  const navigateToLogin = useCallback(() => {
    window.setTimeout(() => {
      window.location.assign("/login");
    }, 0);
  }, []);

  const fetchAssignments = useCallback(async (manualRefresh: boolean) => {
    if (manualRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }

    setErrorMessage(null);

    try {
      const responseBody = await apiClient.fetchJson<CourierAssignment[]>(
        "/api/delivery-app/assignments",
        { method: "GET", requiresAuth: true }
      );
      setAssignments(responseBody);
    } catch (error: unknown) {
      if (error instanceof ApiClientError) {
        const apiError = error.payload as ErrorResponse;
        setErrorMessage(toDisplayMessage(apiError));
        if (apiError.messageId === "MSG-AUTH-003" || apiError.status === 401) {
          navigateToLogin();
        }
      } else {
      setErrorMessage(MESSAGE_FALLBACKS["MSG-DELI-005"]);
      }
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [navigateToLogin]);

  const executeCourierAction = useCallback(async (assignment: CourierAssignment, action: CourierActionType) => {
    const orderId = assignment.orderId;
    // REQ-007: start-delivery / delivery-complete は orderId がパス中間に入る形式
    const resolveEndpoint = (
      action: CourierActionType,
      targetAssignment: CourierAssignment
    ): string | null => {
      switch (action) {
        case "accept": {
          const selectionRequestId = targetAssignment.selectionRequestId;
          if (selectionRequestId == null || selectionRequestId === "") {
            return null;
          }
          return `/api/delivery-app/accept/${targetAssignment.orderId}?selectionRequestId=${encodeURIComponent(selectionRequestId)}`;
        }
        case "pickedUp": return `/api/delivery-app/start-delivery/${orderId}`;
        case "delivered": return `/api/delivery-app/delivery-complete/${orderId}`;
      }
    };

    const endpoint = resolveEndpoint(action, assignment);
    if (endpoint == null) {
      setErrorMessage("受諾に必要な選定IDを取得できませんでした。手動更新して再試行してください。");
      return;
    }

    setProcessingAction({ orderId, action });
    setErrorMessage(null);

    try {
      await apiClient.fetchJson<{ orderId: string; orderStatus: OrderStatus }>(
        endpoint,
        { method: "POST", requiresAuth: true }
      );
      await fetchAssignments(false);
    } catch (error: unknown) {
      if (error instanceof ApiClientError) {
        const apiError = error.payload as ErrorResponse;
        if (action === "accept" && apiError.messageId === "MSG-DELIVERY-006") {
          await fetchAssignments(true);
          setErrorMessage(toDisplayMessage(apiError));
          return;
        }
        if (action === "pickedUp" && apiError.status === 409) {
          await fetchAssignments(true);
          setErrorMessage("店舗の調理完了を確認できませんでした。一覧を更新しましたので、調理完了後に再試行してください。");
          return;
        }
        setErrorMessage(toDisplayMessage(apiError));
        if (apiError.messageId === "MSG-AUTH-003" || apiError.status === 401) {
          navigateToLogin();
        }
      } else {
        setErrorMessage(MESSAGE_FALLBACKS["MSG-DELI-006"]);
      }
    } finally {
      setProcessingAction(null);
    }
  }, [fetchAssignments, navigateToLogin]);

  useEffect(() => {
    void fetchAssignments(false);
  }, [fetchAssignments]);

  return (
    <section className="courier-orders">
      <div className="nav">
        <span className="nav-brand">EATs 配達アプリ</span>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => void fetchAssignments(true)}
          disabled={refreshing || loading}
        >
          {refreshing ? "更新中..." : "手動更新"}
        </button>
      </div>

      <div style={{ padding: "var(--space-4)", display: "flex", flexDirection: "column", gap: "var(--space-3)" }}>
        <h2 style={{ fontFamily: "var(--font-heading)", fontWeight: 800, fontSize: "var(--fs-title)", margin: 0 }}>配達依頼</h2>

        {!loading && (
          <div className="section-label">
            担当中 {activeDeliveryCount} / {maxConcurrentDeliveries}件
          </div>
        )}

        {errorMessage !== null && (
          <div className="banner banner-error" role="alert">
            {errorMessage}
          </div>
        )}

        {loading ? (
          <div className="spinner-row">
            <span className="spinner" aria-hidden="true" />
            配達依頼を読み込んでいます...
          </div>
        ) : assignments.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-title">配達依頼はありません。</div>
            <div className="empty-state-body">
              近隣の店舗が注文を承諾すると配達依頼が届きます（Redis 60秒キャッシュ）。
            </div>
          </div>
        ) : (
          <ul
            className="assignment-list"
            style={{
              listStyle: "none",
              margin: 0,
              padding: 0,
              display: "grid",
              gridTemplateColumns: "repeat(auto-fill, minmax(340px, 1fr))",
              gap: 16
            }}
          >
            {assignments.map((assignment) => {
              const canAccept = assignment.orderStatus === "DELIVERY_SELECTION_IN_PROGRESS";
              const canMarkPickedUp = assignment.orderStatus === "COOKING_COMPLETED";
              const canMarkDelivered = assignment.orderStatus === "OUT_FOR_DELIVERY";
              const isProcessingCurrentAssignment = processingAction?.orderId === assignment.orderId;
              return (
                <li key={assignment.orderId} className="card elev-sm assignment-card">
                  <div style={{ display: "flex", alignItems: "baseline", gap: 8 }}>
                    <span className="card-kicker" style={{ whiteSpace: "nowrap" }}>
                      配達依頼
                    </span>
                    <span
                      className={`tag ${toTagClass(assignment.orderStatus)}`}
                      style={{ marginLeft: "auto", whiteSpace: "nowrap", flex: "none" }}
                    >
                      {toOrderStatusLabel(assignment.orderStatus)}
                    </span>
                  </div>

                  <div className="card-title">店舗名: {assignment.restaurantName ?? "未取得"}</div>
                  <div style={{ fontSize: "var(--fs-caption)", color: "var(--color-neutral-700)" }}>
                    配達先: {assignment.deliveryAddress ?? "未取得"}
                  </div>

                  <div
                    style={{
                      display: "flex",
                      gap: 14,
                      fontSize: "var(--fs-caption)",
                      padding: "8px 0",
                      borderTop: "1px solid var(--color-divider)",
                      borderBottom: "1px solid var(--color-divider)",
                      whiteSpace: "nowrap"
                    }}
                  >
                    <span>
                      配達距離: <b>{assignment.distance != null ? `${assignment.distance} km` : "未取得"}</b>
                    </span>
                  </div>

                  <div className="card-meta mono">注文ID: {assignment.orderId}</div>

                  <button
                    type="button"
                    className="btn btn-primary btn-block"
                    disabled={!canAccept || hasReachedDeliveryLimit || isProcessingCurrentAssignment}
                    title={canAccept && hasReachedDeliveryLimit
                      ? `担当可能件数の上限（${maxConcurrentDeliveries}件）に達しています。`
                      : undefined}
                    onClick={() => void executeCourierAction(assignment, "accept")}
                  >
                    {isProcessingCurrentAssignment && processingAction?.action === "accept" ? "受諾処理中..." : "受諾"}
                  </button>
                  <button
                    type="button"
                    className="btn btn-primary btn-block"
                    disabled={!canMarkPickedUp || isProcessingCurrentAssignment}
                    onClick={() => void executeCourierAction(assignment, "pickedUp")}
                  >
                    {isProcessingCurrentAssignment && processingAction?.action === "pickedUp"
                      ? "商品受け取り更新中..."
                      : "商品受け取り完了"}
                  </button>
                  <button
                    type="button"
                    className="btn btn-primary btn-block"
                    disabled={!canMarkDelivered || isProcessingCurrentAssignment}
                    onClick={() => void executeCourierAction(assignment, "delivered")}
                  >
                    {isProcessingCurrentAssignment && processingAction?.action === "delivered"
                      ? "配達完了更新中..."
                      : "配達完了"}
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </section>
  );
}

function toTagClass(status: OrderStatus): string {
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
