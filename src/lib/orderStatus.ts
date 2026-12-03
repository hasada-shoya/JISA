export const ORDER_STATUSES = [
  "STORE_PENDING",
  "STORE_ACCEPTED",
  "DELIVERY_SELECTION_IN_PROGRESS",
  "DELIVERY_ASSIGNED",
  "COOKING_COMPLETED",
  "OUT_FOR_DELIVERY",
  "DELIVERED",
  "RECEIVED",
  "SYSTEM_CANCELLED",
  "USER_CANCELLED"
] as const;

export type OrderStatus = (typeof ORDER_STATUSES)[number];

const ORDER_STATUS_LABELS: Record<OrderStatus, string> = {
  STORE_PENDING: "店舗受付中",
  STORE_ACCEPTED: "店舗受付完了",
  DELIVERY_SELECTION_IN_PROGRESS: "配達員選定中",
  DELIVERY_ASSIGNED: "配達員選定完了",
  COOKING_COMPLETED: "調理完了",
  OUT_FOR_DELIVERY: "配達中",
  DELIVERED: "完了",
  RECEIVED: "受け取り完了",
  SYSTEM_CANCELLED: "キャンセル",
  USER_CANCELLED: "ユーザーキャンセル"
};

export function toOrderStatusLabel(orderStatus: OrderStatus): string {
  return ORDER_STATUS_LABELS[orderStatus];
}
