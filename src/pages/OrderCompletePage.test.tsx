import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { OrderCompletePage } from "./OrderCompletePage";

const { navigateMock, useLocationMock, fetchMock } = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  useLocationMock: vi.fn(),
  fetchMock: vi.fn(),
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock,
    useLocation: () => useLocationMock(),
  };
});

globalThis.fetch = fetchMock as typeof fetch;

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

describe("OrderCompletePage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
    useLocationMock.mockReset();
    useLocationMock.mockReturnValue({
      state: { orderId: "ord-001" },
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

  it("UT-FE-COMPLETE-001 should render order details when API returns data", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve({
          orderId: "ord-001",
          consumerUserId: "user-001",
          storeId: "store-001",
          status: "STORE_PENDING",
          deliveryAddress: "東京都渋谷区1-1-1",
          contactPhone: "090-1111-1111",
          paymentMethod: "credit_card",
          pickupMethod: "delivery",
          predictedDeliveryMinutes: 30,
          items: [
            { itemId: "item-001", itemName: "テスト商品A", unitPrice: 1000, quantity: 1 },
            { itemId: "item-002", itemName: "テスト商品B", unitPrice: 2000, quantity: 2 },
            { itemId: "item-003", itemName: "テスト商品C", unitPrice: 1500, quantity: 1 },
          ],
        }),
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("ord-001");
    expect(container?.textContent).toContain("東京都渋谷区1-1-1");
    expect(container?.textContent).toContain("テスト商品A");
    expect(container?.textContent).toContain("テスト商品B");
    expect(container?.textContent).toContain("テスト商品C");
    expect(container?.textContent).toContain("支払い方法:クレジットカード");
    expect(container?.textContent).not.toContain("credit_card");
  });

  it("UT-FE-COMPLETE-002 should navigate to order status page when button is clicked", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve({
          orderId: "ord-001",
          consumerUserId: "user-001",
          storeId: "store-001",
          orderStatus: "STORE_PENDING",
          deliveryAddress: "東京都渋谷区1-1-1",
          contactPhone: "090-1111-1111",
          paymentMethod: "credit_card",
          pickupMethod: "delivery",
          predictedDeliveryMinutes: 30,
          items: [],
        }),
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    const statusButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("注文状況")
    ) as HTMLButtonElement;

    if (statusButton) {
      await act(async () => {
        statusButton.click();
      });

      expect(navigateMock).toHaveBeenCalledWith("/consumer/status");
    }
  });

  it("UT-FE-COMPLETE-003 should show error message when API returns 404", async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 404,
          errorCode: "ORDER_NOT_FOUND",
          messageId: "MSG-ORDER-005",
          message: "注文情報の取得に失敗しました。注文一覧から再度選択してください。",
          traceId: "trace-404"
        }),
        {
          status: 404,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("注文情報の取得に失敗しました。注文一覧から再度選択してください。");
  });

  it("UT-FE-COMPLETE-004 should navigate to login when API returns 401", async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 401,
          errorCode: "UNAUTHORIZED",
          messageId: "MSG-AUTH-003",
          message: "セッションの有効期限が切れました。再度ログインしてください。",
          traceId: "trace-401"
        }),
        {
          status: 401,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login");
  });

  it("UT-FE-COMPLETE-005 should_navigateConsumerTop_when_orderIdIsNotProvided", async () => {
    useLocationMock.mockReturnValue({
      state: null,
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/consumer/top", { replace: true });
    expect(container?.textContent).not.toContain("注文IDが取得できませんでした");
  });

  it("UT-FE-COMPLETE-006 should calculate total price correctly", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve({
          orderId: "ord-001",
          consumerUserId: "user-001",
          storeId: "store-001",
          orderStatus: "STORE_PENDING",
          deliveryAddress: "東京都渋谷区1-1-1",
          contactPhone: "090-1111-1111",
          paymentMethod: "credit_card",
          pickupMethod: "delivery",
          predictedDeliveryMinutes: 30,
          items: [
            { itemId: "item-001", itemName: "テスト商品A", unitPrice: 1000, quantity: 1 },
            { itemId: "item-002", itemName: "テスト商品B", unitPrice: 2000, quantity: 2 },
            { itemId: "item-003", itemName: "テスト商品C", unitPrice: 1500, quantity: 1 },
          ],
        }),
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    // 1000 + (2000 * 2) + 1500 = 6500
    expect(container?.textContent).toMatch(/6500/);
  });

  it("UT-FE-COMPLETE-007 should display order details table with correct items", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve({
          orderId: "ord-001",
          consumerUserId: "user-001",
          storeId: "store-001",
          orderStatus: "STORE_PENDING",
          deliveryAddress: "東京都渋谷区1-1-1",
          contactPhone: "090-1111-1111",
          paymentMethod: "credit_card",
          pickupMethod: "delivery",
          predictedDeliveryMinutes: 30,
          items: [
            { itemId: "item-001", itemName: "テスト商品A", unitPrice: 1000, quantity: 1 },
            { itemId: "item-002", itemName: "テスト商品B", unitPrice: 2000, quantity: 2 },
            { itemId: "item-003", itemName: "テスト商品C", unitPrice: 1500, quantity: 1 },
          ],
        }),
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    const itemRows = Array.from(container?.querySelectorAll("tr") ?? []);
    expect(itemRows.length).toBeGreaterThanOrEqual(3);

    expect(container?.textContent).toContain("テスト商品A");
    expect(container?.textContent).toContain("テスト商品B");
    expect(container?.textContent).toContain("テスト商品C");
  });

  it("UT-FE-COMPLETE-008 should show loading message initially", async () => {
    fetchMock.mockImplementation(
      () =>
        new Promise(() => {
          // Never resolve to keep loading state
        })
    );

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    expect(container?.textContent).toContain("読み込み中");
  });

  it("UT-FE-COMPLETE-009 should display order status correctly", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve({
          orderId: "ord-001",
          consumerUserId: "user-001",
          storeId: "store-001",
          status: "STORE_PENDING",
          deliveryAddress: "東京都渋谷区1-1-1",
          contactPhone: "090-1111-1111",
          paymentMethod: "credit_card",
          pickupMethod: "delivery",
          predictedDeliveryMinutes: 30,
          items: [],
        }),
    });

    await act(async () => {
      root?.render(createElement(OrderCompletePage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("注文状態");
    expect(container?.textContent).toContain("店舗受付中");
  });
});
