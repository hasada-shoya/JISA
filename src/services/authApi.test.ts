import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { CognitoAuthError, login, toMessageId } from "./authApi";
import { ApiClientError } from "./apiClient";

const { fetchJsonMock } = vi.hoisted(() => ({
  fetchJsonMock: vi.fn()
}));

vi.mock("./apiClient", async (importOriginal) => {
  const actual = await importOriginal<typeof import("./apiClient")>();
  return {
    ...actual,
    apiClient: { fetchJson: fetchJsonMock }
  };
});

// amazon-cognito-identity-jsをモック
const authenticateUserMock = vi.fn();
const getJwtTokenMock = vi.fn();

vi.mock("amazon-cognito-identity-js", () => ({
  AuthenticationDetails: vi.fn(),
  CognitoUserPool: vi.fn(),
  CognitoUser: vi.fn().mockImplementation(() => ({
    authenticateUser: authenticateUserMock
  }))
}));

// authSession のstoreIdTokenをモック
vi.mock("./authSession", () => ({
  clearIdToken: vi.fn(),
  storeIdToken: vi.fn()
}));

describe("authApi", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    fetchJsonMock.mockResolvedValue({
      restaurantId: "restaurant-001",
      restaurantName: "東京カレー食堂"
    });
    // デフォルト環境変数を設定
    vi.stubEnv("VITE_COGNITO_USER_POOL_ID", "us-east-1_testPoolId");
    vi.stubEnv("VITE_COGNITO_CLIENT_ID", "testClientId");
  });

  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it("UT-REQ-001-FE-021 should_throwMsgAuth004_when_envVarsMissing", async () => {
    vi.unstubAllEnvs();
    vi.stubEnv("VITE_COGNITO_USER_POOL_ID", "");
    vi.stubEnv("VITE_COGNITO_CLIENT_ID", "");

    await expect(login({ loginId: "test@example.com", password: "password" })).rejects.toMatchObject({
      messageId: "MSG-AUTH-004"
    });
  });

  it("UT-REQ-001-FE-022 should_returnUserIdAndRole_when_authSuccess", async () => {
    const fakeIdToken =
      "header." +
      btoa(
        JSON.stringify({
          sub: "user-abc",
          email: "consumer01@example.com",
          "cognito:groups": ["consumer"]
        })
      ).replace(/=/g, "") +
      ".sig";

    getJwtTokenMock.mockReturnValue(fakeIdToken);
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onSuccess: (result: unknown) => void }) => {
        callbacks.onSuccess({
          getIdToken: () => ({ getJwtToken: getJwtTokenMock })
        });
      }
    );

    const session = await login({ loginId: "test@example.com", password: "Passw0rd!" });

    expect(session.userId).toBe("user-abc");
    expect(session.role).toBe("consumer");
    expect(session.email).toBe("consumer01@example.com");
    expect(fetchJsonMock).toHaveBeenCalledWith(
      "/api/orders/auth-events",
      { method: "POST", requiresAuth: true }
    );
    expect(fetchJsonMock.mock.calls[0]).not.toContain("test@example.com");
    expect(fetchJsonMock.mock.calls[0]).not.toContain("Passw0rd!");
  });

  it("UT-REQ-001-FE-022A should_returnRestaurantId_when_authSuccessForRestaurant", async () => {
    const fakeIdToken =
      "header." +
      btoa(
        JSON.stringify({
          sub: "user-rest",
          restaurant_id: "legacy-restaurant-id",
          "cognito:groups": ["restaurant"]
        })
      ).replace(/=/g, "") +
      ".sig";

    getJwtTokenMock.mockReturnValue(fakeIdToken);
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onSuccess: (result: unknown) => void }) => {
        callbacks.onSuccess({
          getIdToken: () => ({ getJwtToken: getJwtTokenMock })
        });
      }
    );

    const session = await login({ loginId: "rest@example.com", password: "Passw0rd!" });

    expect(session.userId).toBe("user-rest");
    expect(session.role).toBe("restaurant");
    expect(session.restaurantId).toBe("restaurant-001");
    expect(session.restaurantName).toBe("東京カレー食堂");
    expect(fetchJsonMock).toHaveBeenNthCalledWith(
      1,
      "/api/orders/auth-events",
      { method: "POST", requiresAuth: true }
    );
    expect(fetchJsonMock).toHaveBeenCalledWith(
      "/api/restaurant-app/me",
      { method: "GET", requiresAuth: true }
    );
  });

  it("UT-REQ-001-FE-023 should_useFirstGroup_when_multipleGroupsPresent", async () => {
    const fakeIdToken =
      "header." +
      btoa(
        JSON.stringify({
          sub: "user-rest",
          "cognito:groups": ["restaurant", "consumer"]
        })
      ).replace(/=/g, "") +
      ".sig";

    getJwtTokenMock.mockReturnValue(fakeIdToken);
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onSuccess: (result: unknown) => void }) => {
        callbacks.onSuccess({
          getIdToken: () => ({ getJwtToken: getJwtTokenMock })
        });
      }
    );

    const session = await login({ loginId: "rest@example.com", password: "Passw0rd!" });
    expect(session.role).toBe("restaurant");
  });

  it("UT-REQ-001-FE-024 should_defaultRoleToConsumer_when_groupsMissing", async () => {
    const fakeIdToken =
      "header." +
      btoa(JSON.stringify({ sub: "user-nogroup" })).replace(/=/g, "") +
      ".sig";

    getJwtTokenMock.mockReturnValue(fakeIdToken);
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onSuccess: (result: unknown) => void }) => {
        callbacks.onSuccess({
          getIdToken: () => ({ getJwtToken: getJwtTokenMock })
        });
      }
    );

    const session = await login({ loginId: "nogroup@example.com", password: "Passw0rd!" });
    expect(session.role).toBe("consumer");
  });

  it("UT-REQ-001-FE-024A should_continueLogin_when_auditEventFails", async () => {
    const fakeIdToken =
      "header." +
      btoa(JSON.stringify({ sub: "user-audit", "cognito:groups": ["consumer"] })).replace(/=/g, "") +
      ".sig";
    getJwtTokenMock.mockReturnValue(fakeIdToken);
    fetchJsonMock.mockRejectedValueOnce(new Error("audit unavailable"));
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onSuccess: (result: unknown) => void }) => {
        callbacks.onSuccess({
          getIdToken: () => ({ getJwtToken: getJwtTokenMock })
        });
      }
    );

    await expect(login({ loginId: "audit@example.com", password: "Passw0rd!" }))
      .resolves.toMatchObject({ userId: "user-audit", role: "consumer" });
  });

  it("UT-REQ-001-FE-025 should_throwMsgAuth002_when_NotAuthorizedException", async () => {
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onFailure: (err: Error & { code?: string }) => void }) => {
        callbacks.onFailure(Object.assign(new Error("Not authorized"), { code: "NotAuthorizedException" }));
      }
    );

    await expect(login({ loginId: "bad@example.com", password: "wrong" })).rejects.toMatchObject({
      messageId: "MSG-AUTH-002"
    });
  });

  it("UT-REQ-001-FE-026 should_throwMsgAuth002_when_UserNotConfirmedException", async () => {
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onFailure: (err: Error & { code?: string }) => void }) => {
        callbacks.onFailure(
          Object.assign(new Error("Not confirmed"), { code: "UserNotConfirmedException" })
        );
      }
    );

    await expect(login({ loginId: "unconf@example.com", password: "Passw0rd!" })).rejects.toMatchObject({
      messageId: "MSG-AUTH-002"
    });
  });

  it("UT-REQ-001-FE-027 should_throwMsgAuth004_when_unknownError", async () => {
    authenticateUserMock.mockImplementation(
      (_details: unknown, callbacks: { onFailure: (err: Error & { code?: string }) => void }) => {
        callbacks.onFailure(Object.assign(new Error("Internal error"), { code: "InternalErrorException" }));
      }
    );

    await expect(login({ loginId: "user@example.com", password: "Passw0rd!" })).rejects.toMatchObject({
      messageId: "MSG-AUTH-004"
    });
  });

  it("UT-REQ-001-FE-028 should_returnMessageId_when_toMessageIdCalledWithCognitoAuthError", () => {
    const error = new CognitoAuthError("MSG-AUTH-002");
    expect(toMessageId(error)).toBe("MSG-AUTH-002");
  });

  it("UT-REQ-001-FE-029 should_returnPayloadMessageId_when_toMessageIdCalledWithApiClientError", () => {
    const error = new ApiClientError({
      status: 500,
      errorCode: "INTERNAL_ERROR",
      messageId: "MSG-SYS-001",
      message: "Internal error",
      traceId: "trace-001"
    });
    expect(toMessageId(error)).toBe("MSG-SYS-001");
  });

  it("UT-REQ-001-FE-030 should_returnEmptyString_when_toMessageIdCalledWithUnknownError", () => {
    expect(toMessageId(new Error("unknown"))).toBe("");
    expect(toMessageId("string error")).toBe("");
    expect(toMessageId(null)).toBe("");
  });
});
