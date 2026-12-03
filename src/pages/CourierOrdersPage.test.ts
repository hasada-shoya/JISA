import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, describe, expect, it, vi } from "vitest";
import { CourierOrdersPage, MESSAGE_FALLBACKS, toDisplayMessage, toFallbackMessage } from "./CourierOrdersPage";
import { clearAuthSession, saveAuthSession } from "../services/authSession";

function createJsonResponse(payload: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => payload
  } as Response;
}

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

function queryButtonByText(container: HTMLElement, label: string): HTMLButtonElement {
  const candidates = Array.from(container.querySelectorAll("button"));
  const button = candidates.find((candidate) => candidate.textContent === label);
  if (button === undefined) {
    throw new Error(`button not found: ${label}`);
  }
  return button as HTMLButtonElement;
}

describe("CourierOrdersPage component", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;
  let fetchMock: ReturnType<typeof vi.fn>;

  afterEach(() => {
    root?.unmount();
    container?.remove();
    clearAuthSession();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    root = null;
    container = null;
  });

  it("should_showRestaurantDetailsAndHideInternalInformation_when_pageDisplayed", async () => {
    saveAuthSession({ userId: "courier-001", role: "courier", email: "courier01@example.com" });
    fetchMock = vi.fn().mockResolvedValue(createJsonResponse([{
      orderId: "O-100",
      orderStatus: "DELIVERY_SELECTION_IN_PROGRESS",
      restaurantId: "restaurant-001",
      restaurantName: "東京カレー食堂",
      deliveryAddress: "東京都千代田区1-1",
      distance: 2.5,
      selectionRequestId: "SEL-100"
    }], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    expect(container.textContent).toContain("店舗名: 東京カレー食堂");
    expect(container.textContent).toContain("配達先: 東京都千代田区1-1");
    expect(container.textContent).toContain("配達距離: 2.5 km");
    expect(container.textContent).not.toContain("REQ-006");
    expect(container.textContent).not.toContain("/api/delivery-app");
    expect(container.textContent).not.toContain("courier-001");
  });

  it("UT-REQ-006-FE-007 should_refetchAssignments_when_manualRefreshClicked", async () => {
    fetchMock = vi.fn().mockResolvedValue(createJsonResponse([], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const initialFetchCount = fetchMock.mock.calls.length;

    const refreshButton = queryButtonByText(container, "手動更新");
    await act(async () => {
      refreshButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.length).toBeGreaterThan(initialFetchCount);
    const latestCall = fetchMock.mock.calls[fetchMock.mock.calls.length - 1];
    expect(latestCall[0]).toBe("/api/delivery-app/assignments");
  });

  it("UT-REQ-006-FE-009 should_callAcceptApi_when_acceptButtonClicked", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-201", orderStatus: "DELIVERY_SELECTION_IN_PROGRESS", selectionRequestId: "SEL-201", estimatedTravelMinutes: 15 }], 200))
      .mockResolvedValueOnce(createJsonResponse({ orderId: "O-201", orderStatus: "DELIVERY_ASSIGNED" }, 200))
      .mockResolvedValueOnce(createJsonResponse([], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "受諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.some((call) => call[0] === "/api/delivery-app/accept/O-201?selectionRequestId=SEL-201")).toBe(true);
  });

  it("UT-REQ-006-FE-012 should_enableAccept_when_activeDeliveriesAreBelowConfiguredLimit", async () => {
    fetchMock = vi.fn().mockResolvedValue(createJsonResponse([
      { orderId: "O-301", orderStatus: "DELIVERY_ASSIGNED", maxConcurrentDeliveries: 3 },
      { orderId: "O-302", orderStatus: "OUT_FOR_DELIVERY", maxConcurrentDeliveries: 3 },
      { orderId: "O-303", orderStatus: "DELIVERY_SELECTION_IN_PROGRESS", selectionRequestId: "SEL-303", maxConcurrentDeliveries: 3 }
    ], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    expect(container.textContent).toContain("担当中 2 / 3件");
    const acceptButtons = Array.from(container.querySelectorAll("button"))
      .filter((button) => button.textContent === "受諾") as HTMLButtonElement[];
    expect(acceptButtons.some((button) => !button.disabled)).toBe(true);
  });

  it("UT-REQ-006-FE-013 should_disableAccept_when_activeDeliveriesReachConfiguredLimit", async () => {
    fetchMock = vi.fn().mockResolvedValue(createJsonResponse([
      { orderId: "O-304", orderStatus: "DELIVERY_ASSIGNED", maxConcurrentDeliveries: 3 },
      { orderId: "O-305", orderStatus: "COOKING_COMPLETED", maxConcurrentDeliveries: 3 },
      { orderId: "O-306", orderStatus: "OUT_FOR_DELIVERY", maxConcurrentDeliveries: 3 },
      { orderId: "O-307", orderStatus: "DELIVERY_SELECTION_IN_PROGRESS", selectionRequestId: "SEL-307", maxConcurrentDeliveries: 3 }
    ], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const acceptButton = Array.from(container.querySelectorAll("button"))
      .find((button) => button.title.includes("担当可能件数の上限")) as HTMLButtonElement;
    expect(container.textContent).toContain("担当中 3 / 3件");
    expect(acceptButton.disabled).toBe(true);
    expect(acceptButton.title).toBe("担当可能件数の上限（3件）に達しています。");
  });

  it("UT-REQ-006-FE-015 should_refetchAssignments_when_acceptReturnsCapacityExceeded", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{
        orderId: "O-308",
        orderStatus: "DELIVERY_SELECTION_IN_PROGRESS",
        selectionRequestId: "SEL-308",
        maxConcurrentDeliveries: 3
      }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        errorCode: "COURIER_CAPACITY_EXCEEDED",
        messageId: "MSG-DELIVERY-006",
        message: "",
        traceId: "trace-capacity"
      }, 409))
      .mockResolvedValueOnce(createJsonResponse([], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "受諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-DELIVERY-006"]);
    expect(fetchMock.mock.calls.filter((call) => call[0] === "/api/delivery-app/assignments")).toHaveLength(2);
  });

  it("UT-REQ-006-FE-010 should_callMarkPickedUpApi_when_pickedUpButtonClicked", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-202", orderStatus: "COOKING_COMPLETED", estimatedTravelMinutes: 9 }], 200))
      .mockResolvedValueOnce(createJsonResponse({ orderId: "O-202", orderStatus: "OUT_FOR_DELIVERY" }, 200))
      .mockResolvedValueOnce(createJsonResponse([], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "商品受け取り完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.some((call) => call[0] === "/api/delivery-app/start-delivery/O-202")).toBe(true);
  });

  it("UT-REQ-006-FE-011 should_callMarkDeliveredApi_when_deliveredButtonClicked", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-203", orderStatus: "OUT_FOR_DELIVERY", estimatedTravelMinutes: 7 }], 200))
      .mockResolvedValueOnce(createJsonResponse({ orderId: "O-203", orderStatus: "DELIVERED" }, 200))
      .mockResolvedValueOnce(createJsonResponse([], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "配達完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.some((call) => call[0] === "/api/delivery-app/delivery-complete/O-203")).toBe(true);
  });

  it("UT-REQ-007-FE-004 should_showAuthMessage_when_acceptReturns401", async () => {
    vi.useFakeTimers();
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-204", orderStatus: "DELIVERY_SELECTION_IN_PROGRESS", selectionRequestId: "SEL-204", estimatedTravelMinutes: 11 }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 401,
        errorCode: "UNAUTHORIZED",
        messageId: "MSG-AUTH-003",
        message: "",
        traceId: "trace-401"
      }, 401));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "受諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-AUTH-003"]);
    vi.useRealTimers();
  });

  it("UT-REQ-007-FE-005 should_showForbiddenMessage_when_markPickedUpReturns403", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-205", orderStatus: "COOKING_COMPLETED", estimatedTravelMinutes: 8 }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 403,
        errorCode: "FORBIDDEN",
        messageId: "MSG-DELI-003",
        message: "",
        traceId: "trace-403"
      }, 403));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "商品受け取り完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-DELI-003"]);
  });

  it("UT-REQ-007-FE-006 should_showStatusTransitionMessage_when_markDeliveredReturns409", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-206", orderStatus: "OUT_FOR_DELIVERY", estimatedTravelMinutes: 6 }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        errorCode: "INVALID_ORDER_STATUS_TRANSITION",
        messageId: "MSG-STATUS-005",
        message: "",
        traceId: "trace-409"
      }, 409));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "配達完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-STATUS-005"]);
  });

  it("should_explainCookingWaitAndRefresh_when_markPickedUpReturns409", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-207", orderStatus: "COOKING_COMPLETED" }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        errorCode: "INVALID_ORDER_STATUS_TRANSITION",
        messageId: "MSG-STATUS-005",
        message: "",
        traceId: "trace-409"
      }, 409))
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-207", orderStatus: "DELIVERY_ASSIGNED" }], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "商品受け取り完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain("店舗の調理完了を確認できませんでした");
    expect(fetchMock.mock.calls.filter((call) => call[0] === "/api/delivery-app/assignments")).toHaveLength(2);
  });

  it("UT-REQ-007-FE-007 should_showUpdateFailedMessage_when_markDeliveredReturns500", async () => {
    fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{ orderId: "O-207", orderStatus: "OUT_FOR_DELIVERY", estimatedTravelMinutes: 10 }], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 500,
        errorCode: "ORDER_STATUS_UPDATE_FAILED",
        messageId: "MSG-DELI-006",
        message: "",
        traceId: "trace-500"
      }, 500));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(CourierOrdersPage));
    });
    await flushPromises();

    const button = queryButtonByText(container, "配達完了");
    await act(async () => {
      button.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-DELI-006"]);
  });
});

describe("CourierOrdersPage helper functions", () => {
  it("UT-REQ-006-FE-001 should_returnApiMessage_when_messageProvided", () => {
    const actual = toDisplayMessage({
      status: 500,
      errorCode: "ORDER_STATUS_UPDATE_FAILED",
      messageId: "MSG-DELI-006",
      message: "配達状態の更新に失敗しました。時間をおいて再試行してください。",
      traceId: "trace-1"
    });

    expect(actual).toBe("配達状態の更新に失敗しました。時間をおいて再試行してください。");
  });

  it("UT-REQ-006-FE-002 should_returnMessageIdFallback_when_apiMessageMissing", () => {
    const actual = toDisplayMessage({
      status: 409,
      errorCode: "DUPLICATE_ACCEPTANCE",
      messageId: "MSG-DELI-002",
      message: "",
      traceId: "trace-2"
    });

    expect(actual).toBe(MESSAGE_FALLBACKS["MSG-DELI-002"]);
  });

  it("UT-REQ-006-FE-014 should_returnCapacityLimitFallback_when_apiMessageMissing", () => {
    const actual = toDisplayMessage({
      status: 409,
      errorCode: "COURIER_CAPACITY_EXCEEDED",
      messageId: "MSG-DELIVERY-006",
      message: "",
      traceId: "trace-capacity"
    });

    expect(actual).toBe(MESSAGE_FALLBACKS["MSG-DELIVERY-006"]);
  });

  it("UT-REQ-006-FE-003 should_returnAuthFallback_when_statusIs401", () => {
    expect(toFallbackMessage(401, "MSG-DELI-005")).toBe(MESSAGE_FALLBACKS["MSG-AUTH-003"]);
    expect(toFallbackMessage(401, "MSG-DELI-006")).toBe(MESSAGE_FALLBACKS["MSG-AUTH-003"]);
  });

  it("UT-REQ-006-FE-004 should_returnDefaultFallback_when_statusIsNot401", () => {
    expect(toFallbackMessage(500, "MSG-DELI-005")).toBe(MESSAGE_FALLBACKS["MSG-DELI-005"]);
    expect(toFallbackMessage(500, "MSG-DELI-006")).toBe(MESSAGE_FALLBACKS["MSG-DELI-006"]);
  });

  it("UT-REQ-007-FE-003 should_returnStatusTransitionFallback_when_statusIs409", () => {
    expect(toFallbackMessage(409, "MSG-DELI-006")).toBe(MESSAGE_FALLBACKS["MSG-STATUS-005"]);
  });
});
