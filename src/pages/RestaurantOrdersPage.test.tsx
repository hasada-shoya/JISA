import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, describe, expect, it, vi } from "vitest";
import { MESSAGE_FALLBACKS, RestaurantOrdersPage } from "./RestaurantOrdersPage";
import { clearAuthSession, saveAuthSession } from "../services/authSession";

const navigateMock = vi.fn();

vi.mock("react-router-dom", () => ({
  useNavigate: () => navigateMock
}));

type MockResponseOptions = {
  status?: number;
  body?: unknown;
};

function createJsonResponse(options: MockResponseOptions): Response {
  const status = options.status ?? 200;
  const body = options.body ?? {};
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body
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

function setRestaurantSession(): void {
  saveAuthSession({
    userId: "sub-restaurant-001",
    role: "restaurant",
    restaurantId: "restaurant-001"
  });
}

describe("RestaurantOrdersPage component", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  afterEach(() => {
    root?.unmount();
    container?.remove();
    clearAuthSession();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    navigateMock.mockReset();
    root = null;
    container = null;
  });

  it("UT-REQ-005-FE-001 should_showLoadButtonAndFetchOnMount_when_pageDisplayed", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({ status: 200, body: [] }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    expect(fetchMock).toHaveBeenCalled();
    expect(container.textContent).toContain("読み込み");
    expect(container.textContent).toContain("店舗の注文管理");
    expect(container.textContent).not.toContain("店舗ID: restaurant-001");
  });

  it("should_showOrderDateTimeInJst_when_apiReturnsUtc", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [{ orderId: "O-JST", status: "STORE_PENDING", orderedAt: "2026-08-17T02:53:45" }]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    expect(container.textContent).toContain("2026/8/17 11:53:45");
  });

  it("UT-REQ-005-FE-002 should_refetchOrders_when_loadButtonClicked", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({ status: 200, body: [] }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const initialFetchCount = fetchMock.mock.calls.length;
    const refreshButton = queryButtonByText(container, "読み込み");

    await act(async () => {
      refreshButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.length).toBeGreaterThan(initialFetchCount);
    const latestCall = fetchMock.mock.calls[fetchMock.mock.calls.length - 1];
    expect(latestCall[0]).toBe("/api/restaurant-app/restaurant-001/orders");
  });

  it("should_enableAcceptButtons_when_concurrentOrderCountIsBelowLimit", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [
        { orderId: "O-ACTIVE", status: "DELIVERY_ASSIGNED", orderedAt: "2026-08-13T16:40:00+09:00" },
        { orderId: "O-PENDING", status: "STORE_PENDING", orderedAt: "2026-08-13T16:49:00+09:00" }
      ]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    expect(acceptButton.disabled).toBe(false);
    expect(acceptButton.title).toBe("");
  });

  it("should_disableAcceptButtons_when_concurrentOrderCountReachesLimit", async () => {
    setRestaurantSession();
    const processingOrders = Array.from({ length: 10 }, (_, index) => ({
      orderId: `O-ACTIVE-${index + 1}`,
      status: "DELIVERY_ASSIGNED",
      orderedAt: "2026-08-13T16:40:00+09:00"
    }));
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [
        ...processingOrders,
        { orderId: "O-PENDING", status: "STORE_PENDING", orderedAt: "2026-08-13T16:49:00+09:00" }
      ]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    expect(acceptButton.disabled).toBe(true);
    expect(acceptButton.title).toBe("同時処理上限の10件に達しています。");
  });

  it("should_enableAllAcceptButtons_when_multipleOrdersArePending", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [
        { orderId: "O-FIRST", status: "STORE_PENDING", orderedAt: "2026-08-13T16:40:00+09:00" },
        { orderId: "O-SECOND", status: "STORE_PENDING", orderedAt: "2026-08-13T16:49:00+09:00" }
      ]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButtons = Array.from(container.querySelectorAll("button"))
      .filter((button) => button.textContent === "承諾") as HTMLButtonElement[];
    expect(acceptButtons).toHaveLength(2);
    expect(acceptButtons[0].disabled).toBe(false);
    expect(acceptButtons[1].disabled).toBe(false);
  });

  it("should_showCourierCandidates_when_orderIsWaitingForAcceptance", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [{
        orderId: "O-CANDIDATE",
        status: "DELIVERY_SELECTION_IN_PROGRESS",
        orderedAt: "2026-08-18T05:00:00",
        consumerEmail: "consumer01@example.com",
        courierCandidates: [
          { rank: 1, courierEmail: "courier01@example.com", distanceKm: 2.5 },
          { rank: 2, courierEmail: "courier02@example.com", distanceKm: 3.1 }
        ]
      }]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const orderButton = queryButtonByText(container, "O-CANDIDATE");
    await act(async () => {
      orderButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });

    expect(orderButton.type).toBe("button");
    expect(container.textContent).toContain("配達員候補(受諾待ち)");
    expect(container.textContent).toContain("1位: courier01@example.com (2.5km)");
    expect(container.textContent).toContain("2位: courier02@example.com (3.1km)");
  });

  it("should_showProductNameInsteadOfProductId_when_orderDetailsAreSelected", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({
      status: 200,
      body: [{
        orderId: "O-PRODUCT",
        status: "STORE_PENDING",
        orderedAt: "2026-08-18T05:00:00",
        items: [{
          productId: "P-001",
          productName: "カレー",
          quantity: 1,
          unitPrice: 1200
        }]
      }]
    }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();
    await act(async () => {
      queryButtonByText(container!, "O-PRODUCT")
        .dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });

    expect(container.textContent).toContain("商品名");
    expect(container.textContent).toContain("カレー");
    expect(container.textContent).not.toContain("商品ID");
    expect(container.textContent).not.toContain("P-001");
  });

  it("should_keepAcceptedOrderVisibleWithStatus_when_acceptSucceeds", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-ACCEPTED", status: "STORE_PENDING", orderedAt: "2026-08-13T17:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: {
          messageId: "MSG-REST-001",
          message: "注文を承諾しました。"
        }
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-ACCEPTED", status: "STORE_ACCEPTED", orderedAt: "2026-08-13T17:00:00+09:00" }]
      }));
    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain("[MSG-REST-001] 注文を承諾しました。");
    expect(container.textContent).toContain("O-ACCEPTED");
    expect(container.textContent).toContain("店舗受付完了");
    expect(Array.from(container.querySelectorAll("button")).some((button) => button.textContent === "承諾")).toBe(false);
  });

  it("UT-REQ-005-FE-003 should_showDuplicateAcceptanceMessage_when_acceptReturns409Duplicate", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-103", status: "STORE_PENDING", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        body: {
          status: 409,
          errorCode: "DUPLICATE_ACCEPTANCE",
          messageId: "MSG-REST-002",
          message: "",
          traceId: "trace-1"
        }
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-103", status: "STORE_PENDING", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }));

    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-REST-002"]);
    expect(container.textContent).toContain("O-103");
    expect(fetchMock.mock.calls.filter((call) => call[0] === "/api/restaurant-app/restaurant-001/orders")).toHaveLength(2);
  });

  it("UT-REQ-005-FE-004 should_callMarkCookingCompleteApi_when_markCookingCompleteClicked", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-301", status: "DELIVERY_ASSIGNED", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: {
          orderId: "O-301",
          orderStatus: "COOKING_COMPLETED",
          updatedAt: "2026-07-21T10:10:00+09:00"
        }
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-301", status: "COOKING_COMPLETED", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }));

    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const completeButton = queryButtonByText(container, "調理完了");
    await act(async () => {
      completeButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(
      fetchMock.mock.calls.some((call) => {
        return call[0] === "/api/restaurant-app/restaurant-001/cooking-complete/O-301"
          && (call[1] as RequestInit | undefined)?.method === "POST";
      })
    ).toBe(true);
  });

  it("UT-REQ-005-FE-006 should_showForbiddenMessage_when_acceptReturns403", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-403", status: "STORE_PENDING", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 403,
        body: {
          status: 403,
          errorCode: "FORBIDDEN",
          messageId: "MSG-REST-003",
          message: "",
          traceId: "trace-403"
        }
      }));

    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-REST-003"]);
  });

  it("UT-REQ-005-FE-007 should_showUpdateFailedAndReenableButton_when_acceptReturns500", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-500", status: "STORE_PENDING", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 500,
        body: {
          status: 500,
          errorCode: "ORDER_STATUS_UPDATE_FAILED",
          messageId: "MSG-REST-006",
          message: "",
          traceId: "trace-500"
        }
      }));

    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const acceptButton = queryButtonByText(container, "承諾");
    await act(async () => {
      acceptButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-REST-006"]);
    const reEnabledButton = queryButtonByText(container, "承諾");
    expect(reEnabledButton.disabled).toBe(false);
  });

  it("UT-REQ-007-FE-001 should_showStatusTransitionMessage_when_markCookingCompleteReturns409", async () => {
    setRestaurantSession();
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse({
        status: 200,
        body: [{ orderId: "O-302", status: "DELIVERY_ASSIGNED", orderedAt: "2026-07-21T10:00:00+09:00" }]
      }))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        body: {
          status: 409,
          errorCode: "INVALID_ORDER_STATUS_TRANSITION",
          messageId: "MSG-STATUS-005",
          message: "",
          traceId: "trace-2"
        }
      }));

    vi.stubGlobal("fetch", fetchMock);
    vi.stubGlobal("confirm", vi.fn(() => true));

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(RestaurantOrdersPage));
    });
    await flushPromises();

    const completeButton = queryButtonByText(container, "調理完了");
    await act(async () => {
      completeButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain(MESSAGE_FALLBACKS["MSG-STATUS-005"]);
  });
});
