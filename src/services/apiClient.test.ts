import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiClientError, fetchJson } from "./apiClient";
import { loadAiInquirySession, saveAiInquirySession } from "./aiInquirySession";
import { clearAuthSession, loadAuthSession, saveAuthSession } from "./authSession";

const mockedFetch = vi.fn<typeof fetch>();

describe("apiClient", () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    mockedFetch.mockReset();
    vi.stubGlobal("fetch", mockedFetch);
    clearAuthSession();
    sessionStorage.clear();
  });

  it("UT-REQ-001-FE-005 should_clearSessionAndSetExpiredFlag_when_requiresAuthAnd401", async () => {
    saveAuthSession({
      userId: "U-001",
      role: "consumer"
    });
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "破棄対象" }],
      conversationContext: null
    });

    mockedFetch.mockResolvedValue(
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

    await expect(
      fetchJson("/api/inquiry-ai/ask", { method: "POST", body: "{}" }, { requiresAuth: true })
    ).rejects.toBeInstanceOf(ApiClientError);

    expect(loadAuthSession()).toBeNull();
    expect(loadAiInquirySession()).toBeNull();
    expect(sessionStorage.getItem("eats.auth.sessionExpired")).toBe("1");
  });

  it("UT-REQ-001-FE-006 should_notClearSession_when_requiresAuthIsFalse", async () => {
    saveAuthSession({
      userId: "U-001",
      role: "consumer"
    });

    mockedFetch.mockResolvedValue(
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

    await expect(fetchJson("/api/auth/login", { method: "POST", body: "{}" })).rejects.toBeInstanceOf(
      ApiClientError
    );

    expect(loadAuthSession()).not.toBeNull();
    expect(sessionStorage.getItem("eats.auth.sessionExpired")).toBeNull();
  });

  it("UT-REQ-001-FE-012 should_useCredentialsInclude_when_requiresAuthAndNoIdToken", async () => {
    // idTokenが未設定の場合はAuthorizationヘッダーなし
    mockedFetch.mockResolvedValue(
      new Response(
        JSON.stringify({ result: "ok" }),
        {
          status: 200,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    const result = await fetchJson<{ result: string }>(
      "/api/protected/ping",
      { method: "GET" },
      { requiresAuth: true }
    );

    expect(result.result).toBe("ok");

    const requestInit = mockedFetch.mock.calls[0]?.[1] as RequestInit;
    const headers = new Headers(requestInit.headers);
    expect(headers.get("Authorization")).toBeNull();
    expect(requestInit.credentials).toBe("include");
  });

  it("UT-REQ-002-FE-011 should_useResponseTraceHeader_when_errorBodyDoesNotHaveTraceId", async () => {
    mockedFetch.mockResolvedValue(
      new Response("", {
        status: 504,
        headers: {
          "X-Amz-Cf-Id": "cf-request-001"
        }
      })
    );

    await expect(fetchJson("/api/orders", { method: "GET" })).rejects.toMatchObject({
      payload: {
        status: 504,
        traceId: "cf-request-001"
      }
    });
  });

  it("should_resolveWithoutParsingJson_when_responseIs204", async () => {
    mockedFetch.mockResolvedValue(new Response(null, { status: 204 }));

    await expect(fetchJson<void>("/api/orders/auth-events", { method: "POST" })).resolves.toBeUndefined();
  });

  it("UT-REQ-009-FE-007 should_useLegacyErrorField_when_messageIsMissing", async () => {
    mockedFetch.mockResolvedValue(
      new Response(
        JSON.stringify({
          messageId: "MSG-AIO-002",
          status: "error",
          error: "該当するメニューが見つかりませんでした。",
          timestamp: "2026-08-13T04:37:21Z"
        }),
        {
          status: 400,
          headers: { "Content-Type": "application/json" }
        }
      )
    );

    await expect(fetchJson("/api/ai/order/candidates", { method: "POST" })).rejects.toMatchObject({
      payload: {
        status: 400,
        messageId: "MSG-AIO-002",
        message: "該当するメニューが見つかりませんでした。"
      }
    });
  });
});
