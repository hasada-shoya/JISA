import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { Simulate } from "react-dom/test-utils";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  clearAiInquirySession,
  loadAiInquirySession,
  saveAiInquirySession
} from "../services/aiInquirySession";
import { clearAuthSession } from "../services/authSession";
import { AiInquiryPage } from "./AiInquiryPage";

type MockContext = {
  resolvedOrderId: string | null;
  candidates: Array<{ orderId: string; orderedAt: string }>;
  lastIntent: "RECENT_ORDER" | "ORDER_DETAIL" | "DELIVERY_STATUS" | "STORE_STATUS" | "OTHER" | null;
};

const { navigateMock, sendAiInquiryMock, toAiInquiryMessageIdMock } = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  sendAiInquiryMock: vi.fn<(request: { inquiryText: string; context?: MockContext | null }) => Promise<{
    answerText: string;
    referencedOrderId: string | null;
    context: MockContext;
  }>>(),
  toAiInquiryMessageIdMock: vi.fn<(error: unknown) => string>()
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock
  };
});

vi.mock("../services/aiInquiryClient", () => ({
  sendAiInquiry: sendAiInquiryMock,
  toAiInquiryMessageId: toAiInquiryMessageIdMock
}));

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

describe("AiInquiryPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    clearAiInquirySession();
    navigateMock.mockReset();
    sendAiInquiryMock.mockReset();
    toAiInquiryMessageIdMock.mockReset();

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
    clearAiInquirySession();
  });

  it("should not show internal requirement and API information", async () => {
    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });

    expect(container?.textContent).not.toContain("REQ-008");
    expect(container?.textContent).not.toContain("POST /api/inquiry-ai/ask");
    expect(container?.querySelector(".trace-line")).toBeNull();
  });

  it("UT-REQ-008-FE-008 should_showBusinessQueryErrorAndEnableRetry_when_businessQueryFails", async () => {
    sendAiInquiryMock.mockRejectedValueOnce(new Error("business query failed"));
    toAiInquiryMessageIdMock.mockReturnValue("MSG-AI-004");

    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });

    const textarea = container?.querySelector("#inquiryText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;
    const submitButton = container?.querySelector("button[type='submit']") as HTMLButtonElement;

    await act(async () => {
      textarea.value = "私の注文はどうなっていますか";
      Simulate.change(textarea);
    });

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(sendAiInquiryMock).toHaveBeenCalledWith({
      inquiryText: "私の注文はどうなっていますか",
      context: null
    });
    expect(container?.textContent).toContain("業務データの照会に失敗しました。時間をおいて再試行してください。");
    expect(submitButton.disabled).toBe(false);
    expect(submitButton.textContent).toBe("送信");
    expect(textarea.disabled).toBe(false);
    expect(loadAiInquirySession()).toEqual({
      chatHistory: [{ role: "user", text: "私の注文はどうなっていますか" }],
      conversationContext: null
    });
  });

  it("LLD-UT-REQ-008-FE-004/012 should_restoreConversationOnly_when_pageIsRemounted", async () => {
    const context: MockContext = {
      resolvedOrderId: "order-001",
      candidates: [],
      lastIntent: "ORDER_DETAIL"
    };
    saveAiInquirySession({
      chatHistory: [
        { role: "user", text: "前の問い合わせ" },
        { role: "assistant", text: "前の回答", referencedOrderId: "order-001" }
      ],
      conversationContext: context
    });
    sendAiInquiryMock.mockResolvedValue({
      answerText: "続きの回答",
      referencedOrderId: "order-001",
      context
    });

    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });
    const textarea = container?.querySelector("#inquiryText") as HTMLTextAreaElement;
    await act(async () => {
      textarea.value = "保存しない入力途中の文";
      Simulate.change(textarea);
    });
    await act(async () => {
      root?.unmount();
    });
    root = createRoot(container as HTMLDivElement);
    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });

    expect(container?.textContent).toContain("前の問い合わせ");
    expect(container?.textContent).toContain("前の回答");
    expect((container?.querySelector("#inquiryText") as HTMLTextAreaElement).value).toBe("");
    expect(container?.querySelector(".message-error")?.textContent).toBe("");

    const restoredTextarea = container?.querySelector("#inquiryText") as HTMLTextAreaElement;
    const restoredForm = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      restoredTextarea.value = "続きの質問";
      Simulate.change(restoredTextarea);
    });
    await act(async () => {
      restoredForm.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(sendAiInquiryMock).toHaveBeenCalledWith({
      inquiryText: "続きの質問",
      context
    });
  });

  it("LLD-UT-REQ-008-FE-010 should_notRestoreDelayedResponse_when_logoutOccursDuringRequest", async () => {
    let resolveInquiry: ((value: {
      answerText: string;
      referencedOrderId: string | null;
      context: MockContext;
    }) => void) | undefined;
    sendAiInquiryMock.mockImplementation(() => new Promise((resolve) => {
      resolveInquiry = resolve;
    }));

    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });
    const textarea = container?.querySelector("#inquiryText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      textarea.value = "送信中の問い合わせ";
      Simulate.change(textarea);
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    clearAuthSession();
    await act(async () => {
      resolveInquiry?.({
        answerText: "ログアウト後の遅延応答",
        referencedOrderId: null,
        context: { resolvedOrderId: null, candidates: [], lastIntent: "OTHER" }
      });
    });
    await flushPromises();

    expect(loadAiInquirySession()).toBeNull();
  });

  it.each([
    ["LLD-UT-REQ-008-FE-007", "問い合わせを終了"],
    ["LLD-UT-REQ-008-FE-008", "新しい問い合わせを開始"]
  ])("%s should_clearConversation_when_actionIsSelected", async (_caseId, buttonLabel) => {
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "破棄する問い合わせ" }],
      conversationContext: {
        resolvedOrderId: "order-001",
        candidates: [],
        lastIntent: "ORDER_DETAIL"
      }
    });

    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });
    const button = Array.from(container?.querySelectorAll("button") ?? [])
      .find((candidate) => candidate.textContent === buttonLabel) as HTMLButtonElement;
    await act(async () => {
      button.click();
    });

    expect(loadAiInquirySession()).toBeNull();
    expect(container?.textContent).not.toContain("破棄する問い合わせ");
    expect((container?.querySelector("#inquiryText") as HTMLTextAreaElement).disabled).toBe(false);
  });

  it("LLD-UT-REQ-008-FE-002 should_forwardResponseContext_onNextTurn", async () => {
    const context: MockContext = {
      resolvedOrderId: "aa5749ce-ee24-4896-b73f-232407278660",
      candidates: [],
      lastIntent: "ORDER_DETAIL"
    };
    sendAiInquiryMock
      .mockResolvedValueOnce({
        answerText: "最新注文を確認しました。",
        referencedOrderId: context.resolvedOrderId,
        context
      })
      .mockResolvedValueOnce({
        answerText: "カレー1個です。",
        referencedOrderId: context.resolvedOrderId,
        context
      });

    await act(async () => {
      root?.render(createElement(AiInquiryPage));
    });
    const textarea = container?.querySelector("#inquiryText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      textarea.value = "一番最近の注文";
      Simulate.change(textarea);
    });
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();
    await act(async () => {
      textarea.value = "その注文の商品名";
      Simulate.change(textarea);
    });
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(sendAiInquiryMock).toHaveBeenNthCalledWith(2, {
      inquiryText: "その注文の商品名",
      context
    });
  });
});
