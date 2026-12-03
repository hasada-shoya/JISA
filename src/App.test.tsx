import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { App } from "./App";
import { loadAiInquirySession, saveAiInquirySession } from "./services/aiInquirySession";
import { clearAuthSession, saveAuthSession } from "./services/authSession";

globalThis.fetch = vi.fn().mockResolvedValue({
  ok: true,
  json: () => Promise.resolve([]),
}) as unknown as typeof fetch;

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

function getNavLinks(container: HTMLDivElement | null): HTMLAnchorElement[] {
  return Array.from(container?.querySelectorAll("nav a") ?? []) as HTMLAnchorElement[];
}

describe("App navigation", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    root?.unmount();
    container?.remove();
    root = null;
    container = null;
    clearAuthSession();
  });

  it("UT-FE-APP-001 should_showConsumerNavLinks_when_consumerSessionExistsOnInitialRender", async () => {
    saveAuthSession({ userId: "u1", role: "consumer", email: "consumer01@example.com" });

    await act(async () => {
      root?.render(
        createElement(MemoryRouter, { initialEntries: ["/consumer/top"] }, createElement(App))
      );
    });
    await flushPromises();

    const labels = getNavLinks(container).map((link) => link.textContent);
    expect(labels).toEqual([
      "店舗を探す",
      "商品一覧",
      "注文状況",
      "AI問合せ"
    ]);
    expect(container?.textContent).toContain("消費者");
    expect(container?.textContent).toContain("consumer01@example.com");
  });

  it("UT-FE-APP-002 should_updateNavLinksAndAllowNavigation_when_sessionIsEstablishedAfterInitialRender", async () => {
    // ログイン画面など未認証状態でマウントした後、セッションが確立されるケースを再現する
    await act(async () => {
      root?.render(
        createElement(MemoryRouter, { initialEntries: ["/login?fromNav=1"] }, createElement(App))
      );
    });
    await flushPromises();

    expect(getNavLinks(container).map((link) => link.textContent)).toEqual(["ログイン"]);

    saveAuthSession({ userId: "u1", role: "consumer" });

    const loginLink = getNavLinks(container)[0];
    await act(async () => {
      loginLink.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    const links = getNavLinks(container);
    expect(links.map((link) => link.textContent)).toEqual([
      "店舗を探す",
      "商品一覧",
      "注文状況",
      "AI問合せ"
    ]);

    const statusLink = links.find((link) => link.textContent === "注文状況") as HTMLAnchorElement;
    await act(async () => {
      statusLink.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(container?.querySelector("main")?.textContent).toContain("注文状況");
  });

  it("should_showRestaurantNameAndEmail_when_restaurantSessionExists", async () => {
    const fetchMock = vi.fn<typeof fetch>();
    globalThis.fetch = fetchMock;
    saveAuthSession({
      userId: "u2",
      role: "restaurant",
      email: "restaurant01@example.com",
      restaurantId: "restaurant-001",
      restaurantName: "東京カレー食堂"
    });

    await act(async () => {
      root?.render(
        createElement(MemoryRouter, { initialEntries: ["/restaurant/orders"] }, createElement(App))
      );
    });
    await flushPromises();

    expect(container?.textContent).toContain("東京カレー食堂");
    expect(container?.textContent).toContain("restaurant01@example.com");
    expect(container?.textContent).not.toContain("restaurant-001");
    expect(fetchMock.mock.calls.some(([input]) => String(input) === "/api/restaurants")).toBe(false);
  });

  it("LLD-UT-REQ-008-FE-009 should_clearSessionsAndNavigateLogin_when_logoutIsClicked", async () => {
    saveAuthSession({ userId: "u1", role: "consumer", email: "consumer01@example.com" });
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "破棄対象" }],
      conversationContext: null
    });

    await act(async () => {
      root?.render(
        createElement(MemoryRouter, { initialEntries: ["/consumer/top"] }, createElement(App))
      );
    });
    const logoutButton = Array.from(container?.querySelectorAll("button") ?? [])
      .find((button) => button.textContent === "ログアウト") as HTMLButtonElement;
    await act(async () => {
      logoutButton.click();
    });
    await flushPromises();

    expect(loadAiInquirySession()).toBeNull();
    expect(getNavLinks(container).map((link) => link.textContent)).toEqual(["ログイン"]);
    expect(container?.querySelector("main")?.textContent).toContain("ログイン");
  });
});
