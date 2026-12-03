import { beforeEach, describe, expect, it } from "vitest";
import {
  clearAiInquirySession,
  getAiInquirySessionGeneration,
  loadAiInquirySession,
  saveAiInquirySession
} from "./aiInquirySession";

describe("aiInquirySession", () => {
  beforeEach(() => {
    clearAiInquirySession();
  });

  it("LLD-UT-REQ-008-FE-005 should_returnNullWithoutBrowserStorage_when_appStarts", () => {
    expect(loadAiInquirySession()).toBeNull();
    expect(sessionStorage.length).toBe(0);
    expect(localStorage.length).toBe(0);
  });

  it("LLD-UT-REQ-008-FE-011 should_saveOneSnapshot_when_sessionIsUpdated", () => {
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "最初の問い合わせ" }],
      conversationContext: null
    });
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "新しい問い合わせ" }],
      conversationContext: {
        resolvedOrderId: "order-002",
        candidates: [],
        lastIntent: "ORDER_DETAIL"
      }
    });

    expect(loadAiInquirySession()).toEqual({
      chatHistory: [{ role: "user", text: "新しい問い合わせ" }],
      conversationContext: {
        resolvedOrderId: "order-002",
        candidates: [],
        lastIntent: "ORDER_DETAIL"
      }
    });
  });

  it("LLD-UT-REQ-008-FE-014 should_isolateStoredSnapshot_when_callerMutatesValues", () => {
    const session = {
      chatHistory: [{ role: "assistant" as const, text: "回答" }],
      conversationContext: {
        resolvedOrderId: "order-001",
        candidates: [{ orderId: "order-001", orderedAt: "2026-08-26T10:00:00+09:00" }],
        lastIntent: "RECENT_ORDER" as const
      }
    };

    saveAiInquirySession(session);
    session.chatHistory[0].text = "変更済み";
    session.conversationContext.candidates[0].orderId = "order-999";

    const loaded = loadAiInquirySession();
    expect(loaded?.chatHistory[0].text).toBe("回答");
    expect(loaded?.conversationContext?.candidates[0].orderId).toBe("order-001");

    if (loaded != null) {
      loaded.chatHistory[0].text = "再変更";
    }
    expect(loadAiInquirySession()?.chatHistory[0].text).toBe("回答");
  });

  it("LLD-UT-REQ-008-FE-014 should_rejectStaleSave_when_sessionWasCleared", () => {
    const generation = getAiInquirySessionGeneration();
    clearAiInquirySession();

    const saved = saveAiInquirySession({
      chatHistory: [{ role: "assistant", text: "遅延応答" }],
      conversationContext: null
    }, generation);

    expect(saved).toBe(false);
    expect(loadAiInquirySession()).toBeNull();
  });

  it("LLD-UT-REQ-008-FE-007 should_removeSnapshot_when_sessionIsCleared", () => {
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "問い合わせ" }],
      conversationContext: null
    });

    clearAiInquirySession();

    expect(loadAiInquirySession()).toBeNull();
  });
});