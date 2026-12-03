import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiClientError } from "./apiClient";
import {
  AI_INQUIRY_TIMEOUT_MS,
  sendAiInquiry,
  toAiInquiryMessageId
} from "./aiInquiryClient";

const mockedFetch = vi.fn<typeof fetch>();

beforeEach(() => {
  vi.restoreAllMocks();
  mockedFetch.mockReset();
  vi.stubGlobal("fetch", mockedFetch);
  localStorage.clear();
});

describe("aiInquiryClient", () => {
  it("UT-REQ-008-FE-004 should_sendRequestAndReturnResponse_when_apiReturns200", async () => {
    localStorage.setItem(
      "eats.auth.session",
      JSON.stringify({
        userId: "consumer-001",
        role: "consumer",
        accessToken: "token-001",
        expiresIn: 3600
      })
    );

    const context = {
      resolvedOrderId: "aa5749ce-ee24-4896-b73f-232407278660",
      candidates: [],
      lastIntent: "ORDER_DETAIL" as const
    };
    mockedFetch.mockResolvedValue(
      new Response(JSON.stringify({ messageId: "MSG-AI-003", answer: "回答です。", context }), {
        status: 200,
        headers: { "Content-Type": "application/json" }
      })
    );

    const response = await sendAiInquiry({ inquiryText: "私の注文はどうなっていますか" });

    expect(response.answerText).toBe("回答です。");
    expect(response.referencedOrderId).toBe(context.resolvedOrderId);
    expect(response.context).toEqual(context);
    expect(mockedFetch).toHaveBeenCalledTimes(1);
    expect(mockedFetch.mock.calls[0][0]).toBe("/api/inquiry-ai/ask");
    expect(AI_INQUIRY_TIMEOUT_MS).toBe(30000);
  });

  it("LLD-UT-REQ-008-FE-002 should_sendPreviousContext_when_nextTurnIsSubmitted", async () => {
    localStorage.setItem(
      "eats.auth.session",
      JSON.stringify({
        userId: "consumer-001",
        role: "consumer",
        accessToken: "token-001",
        expiresIn: 3600
      })
    );
    const context = {
      resolvedOrderId: "aa5749ce-ee24-4896-b73f-232407278660",
      candidates: [],
      lastIntent: "ORDER_DETAIL" as const
    };
    mockedFetch.mockResolvedValue(
      new Response(JSON.stringify({ messageId: "MSG-AI-003", answer: "カレー1個です。", context }), {
        status: 200,
        headers: { "Content-Type": "application/json" }
      })
    );

    await sendAiInquiry({ inquiryText: "その注文の商品名", context });

    const request = mockedFetch.mock.calls[0][1] as RequestInit;
    expect(JSON.parse(request.body as string)).toEqual({
      question: "その注文の商品名",
      context
    });
  });

  it("UT-REQ-008-FE-005 should_returnAuthMessageId_when_statusIs401", () => {
    const error = new ApiClientError({
      status: 401,
      errorCode: "UNAUTHORIZED",
      messageId: "MSG-AUTH-003",
      message: "セッションの有効期限が切れました。再度ログインしてください。",
      traceId: "trace-401"
    });

    expect(toAiInquiryMessageId(error)).toBe("MSG-AUTH-003");
  });

  it("UT-REQ-008-FE-006 should_returnAiMessageId_when_apiReturnsAiError", () => {
    const error = new ApiClientError({
      status: 503,
      errorCode: "AI_PROVIDER_UNAVAILABLE",
      messageId: "MSG-AI-003",
      message: "AI 応答の取得に失敗しました。時間をおいて再試行してください。",
      traceId: "trace-503"
    });

    expect(toAiInquiryMessageId(error)).toBe("MSG-AI-003");
  });

  it("UT-REQ-008-FE-007 should_returnDefaultAiMessageId_when_messageIdIsUnknown", () => {
    const error = new ApiClientError({
      status: 500,
      errorCode: "BUSINESS_QUERY_FAILED",
      messageId: "MSG-UNKNOWN-001",
      message: "unknown",
      traceId: "trace-500"
    });

    expect(toAiInquiryMessageId(error)).toBe("MSG-AI-003");
  });
});
