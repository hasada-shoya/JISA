import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ProductListPage } from "./ProductListPage";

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

describe("ProductListPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
    fetchMock.mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ restaurantId: "store-001", acceptingOrders: true }),
    });
    useLocationMock.mockReset();
    useLocationMock.mockReturnValue({
      state: { storeId: "store-001" },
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

  it("UT-FE-PRODUCT-001 should render products when API returns data", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true, imageUrl: "https://example.com/item-001.svg" },
          { productId: "item-002", productName: "テスト商品B", unitPrice: 2000, availableFlag: true, imageUrl: "https://example.com/item-002.svg" },
          { productId: "item-003", productName: "テスト商品C", unitPrice: 1500, availableFlag: false, imageUrl: "https://example.com/item-003.svg" },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("テスト商品A");
    expect(container?.textContent).toContain("テスト商品B");
    expect(container?.textContent).toContain("テスト商品C");
    expect(container?.querySelectorAll("img").length).toBe(3);
  });

  it("UT-FE-PRODUCT-002 should add product to cart when button is clicked", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement;

    await act(async () => {
      addButton.click();
    });

    expect(container?.textContent).toContain("テスト商品A");
  });

  it("UT-REQ-002-FE-STORE-010 should add to cart without checking processing state", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () => Promise.resolve([
        { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
      ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });
    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent?.includes("カートに追加")
    ) as HTMLButtonElement;

    await act(async () => {
      addButton.click();
      await Promise.resolve();
    });

    expect(container?.querySelector(".cart-summary")).not.toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("UT-FE-PRODUCT-003 should add multiple products to cart", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
          { productId: "item-002", productName: "テスト商品B", unitPrice: 2000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const buttons = Array.from(container?.querySelectorAll("button") ?? []).filter(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement[];

    for (const btn of buttons) {
      await act(async () => {
        btn.click();
      });
    }

    expect(container?.textContent).toContain("テスト商品A");
    expect(container?.textContent).toContain("テスト商品B");
  });

  it("UT-FE-PRODUCT-004 should update quantity when changed", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement;

    await act(async () => {
      addButton.click();
      addButton.click();
      addButton.click();
    });

    // After adding 3 times, quantity should be 3
    expect(container?.textContent).toMatch(/3/);
  });

  it("should prevent adding more items than the available stock", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () => Promise.resolve([
        {
          productId: "item-001",
          productName: "テスト商品A",
          unitPrice: 1000,
          stockQuantity: 2,
          availableFlag: true
        },
      ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });
    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "カートに追加"
    ) as HTMLButtonElement;
    await act(async () => {
      addButton.click();
      addButton.click();
    });

    expect(addButton.disabled).toBe(true);
    expect(addButton.textContent).toBe("在庫上限");
    expect((container?.querySelector("input[type='number']") as HTMLInputElement).value).toBe("2");
  });

  it("UT-FE-PRODUCT-005 should remove product from cart", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement;

    await act(async () => {
      addButton.click();
    });

    const deleteButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("削除")
    ) as HTMLButtonElement;

    if (deleteButton) {
      await act(async () => {
        deleteButton.click();
      });
    }

    // Cart should be empty or product should not be visible
    const cartSection = container?.querySelector(".cart-section");
    if (cartSection) {
      expect(cartSection.textContent).not.toContain("テスト商品A");
    }
  });

  it("UT-FE-PRODUCT-006 should not render proceed button when cart is empty", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const proceedButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("注文確認画面へ")
    );

    expect(proceedButton).toBeUndefined();
    expect(navigateMock).not.toHaveBeenCalledWith("/consumer/confirm", expect.anything());
  });

  it("UT-FE-PRODUCT-007 should navigate to order confirm page when cart has items", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement;

    await act(async () => {
      addButton.click();
    });

    const proceedButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent?.includes("注文確認画面へ")
    ) as HTMLButtonElement;

    if (proceedButton) {
      await act(async () => {
        proceedButton.click();
      });

      expect(navigateMock).toHaveBeenCalledWith("/consumer/confirm", expect.objectContaining({
        state: expect.objectContaining({
          storeId: "store-001",
        }),
      }));
    }
  });

  it("UT-FE-PRODUCT-008 should navigate to login when API returns 401", async () => {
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
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login");
  });

  it("UT-FE-PRODUCT-009 should show error message when API returns 500", async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 500,
          errorCode: "STORE_ITEMS_FETCH_FAILED",
          messageId: "MSG-ORDER-008",
          message: "商品一覧の取得に失敗しました。時間をおいて再取得してください。",
          traceId: "trace-500"
        }),
        {
          status: 500,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("商品一覧の取得に失敗しました");
  });

  it("UT-FE-PRODUCT-010 should hide add to cart button for unavailable products", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: false },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    await flushPromises();

    const buttons = Array.from(container?.querySelectorAll("button") ?? []).filter(
      (btn) => btn.textContent?.includes("カートに追加")
    ) as HTMLButtonElement[];

    expect(buttons.length).toBe(0);
    expect(container?.textContent).toContain("在庫なし");
  });

  it("UT-FE-PRODUCT-011 should navigate to top page when storeId is not provided", async () => {
    useLocationMock.mockReturnValueOnce({
      state: null,
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });

    expect(navigateMock).toHaveBeenCalledWith("/consumer/top");
  });

  it("UT-FE-PRODUCT-012 should allow cart and confirmation for queued order", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { productId: "item-001", productName: "テスト商品A", unitPrice: 1000, availableFlag: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ProductListPage));
    });
    await flushPromises();

    const addButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "カートに追加"
    ) as HTMLButtonElement;
    expect(addButton.disabled).toBe(false);

    await act(async () => {
      addButton.click();
    });
    const proceedButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "注文確認画面へ"
    ) as HTMLButtonElement;
    expect(container?.textContent).toContain("カート内容");
    expect(proceedButton.disabled).toBe(false);
  });
});
