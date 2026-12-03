
import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiClientError } from "../services/apiClient";
import { OrderConfirmPage } from "./OrderConfirmPage";

const { navigateMock, useLocationMock, fetchJsonMock } = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  useLocationMock: vi.fn(),
  fetchJsonMock: vi.fn()
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock,
    useLocation: () => useLocationMock()
  };
});

vi.mock("../services/apiClient", async () => {
  const actual = await vi.importActual<typeof import("../services/apiClient")>("../services/apiClient");
  return {
    ...actual,
    apiClient: {
      ...actual.apiClient,
      fetchJson: fetchJsonMock
    }
  };
});

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

/** delivery-address 呼び出しをデフォルトで解決しつつ、他 URL は個別レスポンスへ委譲する。 */
function mockFetchJsonByUrl(handlers: Record<string, () => unknown>): void {
  fetchJsonMock.mockImplementation((url: string) => {
    const handler = handlers[url];
    if (handler) {
      return Promise.resolve(handler());
    }
    if (url === "/api/orders/delivery-address") {
      return Promise.resolve({ deliveryAddress: "東京都渋谷区テスト1-2-3" });
    }
    return Promise.reject(new Error(`unexpected fetchJson call: ${url}`));
  });
}

function findEstimateCall(): [string, RequestInit] | undefined {
  const calls = fetchJsonMock.mock.calls as unknown as Array<[string, RequestInit]>;
  return calls.find((call) => call[0] === "/api/orders/delivery-estimate");
}

function findOrdersCall(): [string, RequestInit] | undefined {
  const calls = fetchJsonMock.mock.calls as unknown as Array<[string, RequestInit]>;
  return calls.find((call) => call[0] === "/api/orders");
}

describe("OrderConfirmPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    fetchJsonMock.mockReset();
    useLocationMock.mockReset();
    useLocationMock.mockReturnValue({
      state: {
        storeId: "store-001",
        items: [{ itemId: "item-001", quantity: 1 }]
      }
    });

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    root?.unmount();
    container?.remove();
    root = null;
    container = null;
    vi.restoreAllMocks();
  });

  it("UT-REQ-003-FE-001 should_showPredictedMinutes_when_predictionSucceeds", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 32, fallbackUsed: false })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("頃にお届け予定です");
    expect(container?.textContent).not.toContain("推定値を表示しています");
    const estimateCall = findEstimateCall();
    expect(estimateCall?.[0]).toBe("/api/orders/delivery-estimate");
    const predictionPayload = JSON.parse(estimateCall?.[1].body as string) as {
      paymentMethod: string;
      items: Array<{ productId: string; quantity: number }>;
    };
    expect(predictionPayload.paymentMethod).toBe("credit_card");
    expect(predictionPayload.items).toEqual([{ productId: "item-001", quantity: 1 }]);
  });

  it("UT-REQ-003-FE-014 should_roundDecimalPredictionBeforeDisplaying", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({
        estimatedDeliveryMinutes: 26.0644750233056,
        fallbackUsed: false
      })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("26分");
    expect(container?.textContent).not.toContain("26.0644750233056");
  });

  it("UT-REQ-003-FE-002 should_showFallbackNotice_when_fallbackUsedIsTrue", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 30, fallbackUsed: true })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("頃にお届け予定です（目安）");
    expect(container?.textContent).toContain("外部情報の取得状況により、推定値を表示しています。");
  });

  it("UT-REQ-003-FE-003 should_showMsgOrder007AndKeepOrderContinuable_when_predictionApiReturns500", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => {
        throw new ApiClientError({
          status: 500,
          errorCode: "DELIVERY_TIME_PREDICTION_FAILED",
          messageId: "MSG-ORDER-001",
          message: "backend detail",
          traceId: "trace-500"
        });
      }
    });
    fetchJsonMock.mockImplementation((url: string) => {
      if (url === "/api/orders/delivery-address") {
        return Promise.resolve({ deliveryAddress: "東京都渋谷区テスト1-2-3" });
      }
      if (url === "/api/orders/delivery-estimate") {
        return Promise.reject(
          new ApiClientError({
            status: 500,
            errorCode: "DELIVERY_TIME_PREDICTION_FAILED",
            messageId: "MSG-ORDER-001",
            message: "backend detail",
            traceId: "trace-500"
          })
        );
      }
      return Promise.reject(new Error(`unexpected fetchJson call: ${url}`));
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("入力内容を確認してください。");
    expect(container?.textContent).toContain("注文は店舗の受付順に処理されます。");

    const orderButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文を確定"
    ) as HTMLButtonElement;
    expect(orderButton.disabled).toBe(false);
  });

  it("UT-REQ-003-FE-004 should_submitOrder_when_predictionFailedButUserContinues", async () => {
    fetchJsonMock.mockImplementation((url: string) => {
      if (url === "/api/orders/delivery-address") {
        return Promise.resolve({ deliveryAddress: "東京都渋谷区テスト1-2-3" });
      }
      if (url === "/api/orders/delivery-estimate") {
        return Promise.reject(
          new ApiClientError({
            status: 500,
            errorCode: "DELIVERY_TIME_PREDICTION_FAILED",
            messageId: "MSG-ORDER-001",
            message: "backend detail",
            traceId: "trace-500"
          })
        );
      }
      if (url === "/api/orders") {
        return Promise.resolve({ orderId: "order-001", orderStatus: "店舗受付中" });
      }
      return Promise.reject(new Error(`unexpected fetchJson call: ${url}`));
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    const orderButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文を確定"
    ) as HTMLButtonElement;

    await act(async () => {
      orderButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    const ordersCall = findOrdersCall();
    expect(ordersCall?.[0]).toBe("/api/orders");
    const submittedPayload = JSON.parse(ordersCall?.[1].body as string) as {
      predictedDeliveryMinutes: number;
      items: Array<{ productId: string; quantity: number }>;
    };
    expect(submittedPayload.predictedDeliveryMinutes).toBe(45);
    expect(submittedPayload.items).toEqual([{ productId: "item-001", quantity: 1 }]);
    expect(navigateMock).toHaveBeenCalledWith("/consumer/complete", {
      state: { orderId: "order-001" }
    });
  });

  it("UT-REQ-003-FE-005 should_allowOrder_without_processingStateCheck", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 32, fallbackUsed: false })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    const orderButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文を確定"
    ) as HTMLButtonElement;
    expect(orderButton.disabled).toBe(false);
    expect(container?.textContent).toContain("注文は店舗の受付順に処理されます。");
    expect(findEstimateCall()).toBeDefined();
  });

  it("UT-REQ-003-FE-006 should_postOrder_directly_to_queue", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 32, fallbackUsed: false }),
      "/api/orders": () => ({ orderId: "order-queued", orderStatus: "店舗受付中" })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    const orderButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文を確定"
    ) as HTMLButtonElement;
    await act(async () => {
      orderButton.click();
    });
    await flushPromises();

    expect(findOrdersCall()?.[0]).toBe("/api/orders");
    expect(navigateMock).toHaveBeenCalledWith("/consumer/complete", {
      state: { orderId: "order-queued" }
    });
  });

  it("UT-REQ-003-FE-007 should_complete_when_queuedOrderIsAccepted", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 32, fallbackUsed: false }),
      "/api/orders": () => ({ orderId: "order-002", orderStatus: "店舗受付中" })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    const orderButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文を確定"
    ) as HTMLButtonElement;
    await act(async () => {
      orderButton.click();
    });
    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/consumer/complete", {
      state: { orderId: "order-002" }
    });
  });

  it("UT-REQ-003-FE-008 should_showDefaultAddress_when_deliveryAddressApiSucceeds", async () => {
    mockFetchJsonByUrl({
      "/api/orders/delivery-estimate": () => ({ estimatedDeliveryMinutes: 32, fallbackUsed: false }),
      "/api/orders/delivery-address": () => ({ deliveryAddress: "東京都渋谷区道玄坂1-2-3" })
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("東京都渋谷区道玄坂1-2-3");
  });

  it("UT-REQ-003-FE-009 should_showUnregisteredAddress_when_deliveryAddressApiFails", async () => {
    fetchJsonMock.mockImplementation((url: string) => {
      if (url === "/api/orders/delivery-estimate") {
        return Promise.resolve({ estimatedDeliveryMinutes: 32, fallbackUsed: false });
      }
      if (url === "/api/orders/delivery-address") {
        return Promise.reject(new Error("network error"));
      }
      return Promise.reject(new Error(`unexpected fetchJson call: ${url}`));
    });

    await act(async () => {
      root?.render(createElement(OrderConfirmPage));
    });
    await flushPromises();

    expect(container?.textContent).toContain("未登録");
  });
});

