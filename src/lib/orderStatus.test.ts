import { describe, expect, it } from "vitest";
import { ORDER_STATUSES, toOrderStatusLabel } from "./orderStatus";

describe("toOrderStatusLabel", () => {
  it.each([
    ["STORE_PENDING", "店舗受付中"],
    ["STORE_ACCEPTED", "店舗受付完了"],
    ["DELIVERY_SELECTION_IN_PROGRESS", "配達員選定中"],
    ["DELIVERY_ASSIGNED", "配達員選定完了"],
    ["COOKING_COMPLETED", "調理完了"],
    ["OUT_FOR_DELIVERY", "配達中"],
    ["DELIVERED", "完了"],
    ["RECEIVED", "受け取り完了"],
    ["SYSTEM_CANCELLED", "キャンセル"],
    ["USER_CANCELLED", "ユーザーキャンセル"]
  ] as const)("should_returnJapaneseLabel_when_statusIs%s", (status, expected) => {
    expect(toOrderStatusLabel(status)).toBe(expected);
  });

  it("should_defineAllOpenApiOrderStatuses", () => {
    expect(ORDER_STATUSES).toHaveLength(10);
  });
});
