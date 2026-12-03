import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, describe, expect, it, vi } from "vitest";
import { OrderStatusPage } from "./OrderStatusPage";

const navigateMock = vi.fn();
const getAuthenticatedConsumerIdMock = vi.fn<() => string | null>();

vi.mock("react-router-dom", () => ({
  useNavigate: () => navigateMock
}));

vi.mock("../services/authSession", () => ({
  getAuthenticatedConsumerId: () => getAuthenticatedConsumerIdMock(),
  loadAuthSession: () => ({
    userId: "consumer-001",
    role: "consumer",
    accessToken: "stub-token-stub-consumer-01",
    expiresIn: 3600
  }),
  getIdToken: () => "stub-token-stub-consumer-01",
  clearAuthSession: vi.fn(),
  setSessionExpiredFlag: vi.fn()
}));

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
    await new Promise<void>((resolve) => {
      window.setTimeout(() => resolve(), 0);
    });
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

describe("OrderStatusPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  afterEach(() => {
    root?.unmount();
    container?.remove();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    navigateMock.mockReset();
    getAuthenticatedConsumerIdMock.mockReset();
    root = null;
    container = null;
  });

  it("should_showOrderDateTimeInJst_when_apiReturnsUtc", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse([
      {
        orderId: "order-jst",
        orderStatus: "STORE_PENDING",
        orderedAt: "2026-08-17T02:53:45"
      }
    ]));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    expect(container.textContent).toContain("2026/8/17 11:53:45");
  });

  it("should_showJapanesePaymentMethodAndSelectedCourier_when_detailExpanded", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{
        orderId: "order-detail",
        orderStatus: "DELIVERY_ASSIGNED",
        orderedAt: "2026-08-17T02:53:45"
      }]))
      .mockResolvedValueOnce(createJsonResponse({
        orderId: "order-detail",
        status: "DELIVERY_ASSIGNED",
        deliveryAddress: "東京都千代田区1-1",
        paymentMethod: "credit_card",
        selectedCourierUserId: "courier-001",
        items: []
      }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    await act(async () => {
      queryButtonByText(container as HTMLElement, "order-detail")
        .dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain("支払い方法: クレジットカード");
    expect(container.textContent).toContain("選定配達員: courier-001");
  });

  it("should_limitCourierCandidatesToThree_when_apiReturnsMoreThanThree", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{
        orderId: "order-candidates",
        orderStatus: "DELIVERY_SELECTION_IN_PROGRESS",
        orderedAt: "2026-08-17T02:53:45"
      }]))
      .mockResolvedValueOnce(createJsonResponse({
        orderId: "order-candidates",
        status: "DELIVERY_SELECTION_IN_PROGRESS",
        deliveryAddress: "東京都千代田区1-1",
        paymentMethod: "cash",
        selectedCourierUserId: null,
        courierCandidates: [
          { rank: 1, courierEmail: "courier1@example.com", distanceKm: 1.1 },
          { rank: 2, courierEmail: "courier2@example.com", distanceKm: 2.2 },
          { rank: 3, courierEmail: "courier3@example.com", distanceKm: 3.3 },
          { rank: 4, courierEmail: "courier4@example.com", distanceKm: 4.4 }
        ],
        items: []
      }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    await act(async () => {
      queryButtonByText(container as HTMLElement, "order-candidates")
        .dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain("courier3@example.com");
    expect(container.textContent).not.toContain("courier4@example.com");
  });

  it("should_showCourierPickupMessage_when_statusIsCookingCompleted", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([{
        orderId: "order-cooked",
        orderStatus: "COOKING_COMPLETED",
        orderedAt: "2026-08-17T02:53:45"
      }]))
      .mockResolvedValueOnce(createJsonResponse({
        orderId: "order-cooked",
        status: "COOKING_COMPLETED",
        deliveryAddress: "東京都千代田区1-1",
        paymentMethod: "cash",
        selectedCourierUserId: "courier-001",
        items: []
      }));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    await act(async () => {
      queryButtonByText(container as HTMLElement, "order-cooked")
        .dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    // 配達員選定は店舗承諾後に完了しているため、調理完了時点で「配達者を探しています」とは表示しない
    expect(container.textContent).toContain("調理が完了しました。配達者が商品を受け取ります");
    expect(container.textContent).not.toContain("配達者を探しています");
  });

  it("UT-REQ-007-FE-004 should_callMarkReceivedApi_when_receivedButtonClicked", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([
        {
          orderId: "order-001",
          orderStatus: "DELIVERED",
          orderedAt: "2026-07-21T10:00:00+09:00"
        }
      ], 200))
      .mockResolvedValueOnce(createJsonResponse({
        orderId: "order-001",
        orderStatus: "RECEIVED",
        updatedAt: "2026-07-21T10:35:30+09:00"
      }, 200))
      .mockResolvedValueOnce(createJsonResponse([
        {
          orderId: "order-001",
          orderStatus: "RECEIVED",
          orderedAt: "2026-07-21T10:00:00+09:00"
        }
      ], 200));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    const receivedButton = queryButtonByText(container, "受け取り完了");
    expect(container.textContent).not.toContain("注文をキャンセル");
    await act(async () => {
      receivedButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(
      fetchMock.mock.calls.some((call) => {
        return call[0] === "/api/orders/order-001/receive-complete"
          && (call[1] as RequestInit | undefined)?.method === "POST";
      })
    ).toBe(true);
  });

  it("UT-REQ-007-FE-005 should_showStatusTransitionMessage_when_markReceivedReturns409", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([
        {
          orderId: "order-002",
          orderStatus: "DELIVERED",
          orderedAt: "2026-07-21T10:00:00+09:00"
        }
      ], 200))
      .mockResolvedValueOnce(createJsonResponse({
        status: 409,
        errorCode: "INVALID_ORDER_STATUS_TRANSITION",
        messageId: "MSG-STATUS-002",
        message: ""
      }, 409));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    const receivedButton = queryButtonByText(container, "受け取り完了");
    await act(async () => {
      receivedButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container.textContent).toContain("現在の注文状態では受け取り完了に更新できません。注文状態を確認してください。");
  });

  it("UT-REQ-004-FE-005 should_callCancelApi_when_cancelButtonClicked", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    vi.stubGlobal("confirm", vi.fn(() => true));
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(createJsonResponse([
        {
          orderId: "order-003",
          orderStatus: "STORE_PENDING",
          orderedAt: "2026-08-10T14:00:00+09:00"
        }
      ]))
      .mockResolvedValueOnce(createJsonResponse({
        orderId: "order-003",
        status: "USER_CANCELLED",
        messageId: "MSG-ORDER-012",
        message: "注文をキャンセルしました。",
        cancelledAt: "2026-08-10T15:00:00+09:00"
      }))
      .mockResolvedValueOnce(createJsonResponse([
        {
          orderId: "order-003",
          orderStatus: "USER_CANCELLED",
          orderedAt: "2026-08-10T14:00:00+09:00"
        }
      ]));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    const cancelButton = queryButtonByText(container, "注文をキャンセル");
    await act(async () => {
      cancelButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls.some((call) => {
      return call[0] === "/api/orders/order-003/cancel"
        && (call[1] as RequestInit | undefined)?.method === "POST";
    })).toBe(true);
    expect(container.textContent).toContain("ユーザーキャンセル");
    expect(container.textContent).not.toContain("注文をキャンセル");
  });

  it.each([
    "STORE_ACCEPTED",
    "DELIVERY_SELECTION_IN_PROGRESS",
    "DELIVERY_ASSIGNED",
    "COOKING_COMPLETED",
    "OUT_FOR_DELIVERY",
    "DELIVERED",
    "RECEIVED",
    "SYSTEM_CANCELLED",
    "USER_CANCELLED"
  ] as const)("UT-REQ-004-FE-006 should_hideCancelButton_when_statusIs%s", async (orderStatus) => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse([
      {
        orderId: "order-accepted",
        orderStatus,
        orderedAt: "2026-08-10T14:00:00+09:00"
      }
    ]));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    expect(container.textContent).not.toContain("注文をキャンセル");
  });

  it("UT-REQ-007-FE-006 should_navigateLogin_when_orderListReturns401", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn().mockResolvedValue(createJsonResponse({}, 401));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();
    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login", { replace: true });
  });

  it("UT-REQ-004-FE-004 should_showRetryMessage_when_orderListTimeoutOccurs", async () => {
    getAuthenticatedConsumerIdMock.mockReturnValue("consumer-001");
    const fetchMock = vi.fn().mockRejectedValue(new DOMException("timeout", "AbortError"));
    vi.stubGlobal("fetch", fetchMock);

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);

    await act(async () => {
      root?.render(createElement(OrderStatusPage));
    });
    await flushPromises();

    expect(container.textContent).toContain("注文一覧の取得に失敗しました。時間をおいて再取得してください。");
  });
});
