import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ConsumerTopPage } from "./ConsumerTopPage";

const { navigateMock, fetchMock } = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  fetchMock: vi.fn(),
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock,
  };
});

globalThis.fetch = fetchMock as typeof fetch;

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

describe("ConsumerTopPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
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

  it("UT-FE-CONSUMER-001 should render stores when API returns data", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { restaurantId: "store-001", restaurantName: "テスト店舗A", address: "東京都", status: "ACTIVE", acceptingOrders: true },
          { restaurantId: "store-002", restaurantName: "テスト店舗B", address: "神奈川県", status: "INACTIVE", acceptingOrders: true },
          { restaurantId: "store-003", restaurantName: "テスト店舗C", address: "千葉県", status: "ACTIVE", acceptingOrders: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("テスト店舗A");
    expect(container?.textContent).toContain("テスト店舗B");
    expect(container?.textContent).toContain("テスト店舗C");
    expect(container?.textContent).toContain("東京都");
  });

  it("UT-FE-CONSUMER-002 should navigate to products page when store is selected", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { restaurantId: "store-001", restaurantName: "テスト店舗A", address: "東京都", status: "ACTIVE", acceptingOrders: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    const selectButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (btn) => btn.textContent === "選択"
    ) as HTMLButtonElement;

    await act(async () => {
      selectButton.click();
    });

    expect(navigateMock).toHaveBeenCalledWith("/consumer/products", {
      state: { storeId: "store-001" },
    });
  });

  it("UT-FE-CONSUMER-003 should navigate to login when API returns 401", async () => {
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
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login");
    expect(container?.textContent).toContain("有効期限が切れました");
  });

  it("UT-FE-CONSUMER-004 should show error message when API returns 500", async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 500,
          errorCode: "STORE_LIST_FETCH_FAILED",
          messageId: "MSG-ORDER-011",
          message: "店舗一覧の取得に失敗しました。時間をおいて再取得してください。",
          traceId: "trace-500"
        }),
        {
          status: 500,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("店舗一覧の取得に失敗しました");
  });

  it("UT-FE-CONSUMER-005 should show 'no stores available' message when API returns empty array", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () => Promise.resolve([]),
    });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    expect(container?.textContent).toContain("利用可能な店舗がありません");
  });

  it("UT-FE-CONSUMER-006 should disable select button for closed stores", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { restaurantId: "store-001", restaurantName: "テスト店舗A", address: "東京都", status: "INACTIVE", acceptingOrders: true },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    await flushPromises();

    const button = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "営業終了"
    ) as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    expect(button.textContent).toContain("営業終了");
  });

  it("UT-FE-CONSUMER-007 should show loading message initially", async () => {
    fetchMock.mockImplementation(
      () =>
        new Promise(() => {
          // Never resolve to keep loading state
        })
    );

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });

    expect(container?.textContent).toContain("読み込み中");
  });

  it("UT-FE-CONSUMER-008 should search stores by keyword", async () => {
    fetchMock
      .mockResolvedValueOnce({ ok: true, json: () => Promise.resolve([]) })
      .mockResolvedValueOnce({
        ok: true,
        json: () => Promise.resolve([
          { restaurantId: "store-001", restaurantName: "カレー食堂", address: "東京都", status: "ACTIVE", acceptingOrders: true },
        ]),
      });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });
    await flushPromises();

    const input = container?.querySelector("input[type='search']") as HTMLInputElement;
    const form = container?.querySelector("form[role='search']") as HTMLFormElement;
    await act(async () => {
      const valueSetter = Object.getOwnPropertyDescriptor(
        HTMLInputElement.prototype, "value"
      )?.set;
      valueSetter?.call(input, " カレー ");
      input.dispatchEvent(new Event("input", { bubbles: true }));
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(fetchMock.mock.calls[1]?.[0]).toBe("/api/restaurants?keyword=%E3%82%AB%E3%83%AC%E3%83%BC");
    expect(container?.textContent).toContain("カレー食堂");
  });

  it("UT-FE-CONSUMER-009 should allow selection while restaurant is processing", async () => {
    fetchMock.mockResolvedValueOnce({
      ok: true,
      json: () =>
        Promise.resolve([
          { restaurantId: "store-001", restaurantName: "テスト店舗A", address: "東京都", status: "ACTIVE", acceptingOrders: false },
        ]),
    });

    await act(async () => {
      root?.render(createElement(ConsumerTopPage));
    });
    await flushPromises();

    const button = Array.from(container?.querySelectorAll("button") ?? []).find(
      (candidate) => candidate.textContent === "選択"
    ) as HTMLButtonElement;
    expect(button.disabled).toBe(false);
    expect(container?.textContent).toContain("営業中");

    await act(async () => {
      button.click();
    });
    expect(navigateMock).toHaveBeenCalledWith("/consumer/products", {
      state: { storeId: "store-001" },
    });
  });
});
