import {
  AuthenticationDetails,
  CognitoUser,
  CognitoUserPool
} from "amazon-cognito-identity-js";
import { ApiClientError, apiClient } from "./apiClient";
import { clearIdToken, storeIdToken } from "./authSession";
import type { AuthSession } from "./authSession";

export type LoginRequest = {
  loginId: string;
  password: string;
};

/** JWTペイロードをbase64デコードする（署名検証なし。API GWが検証済み） */
function decodeJwtPayload(token: string): Record<string, unknown> {
  try {
    const parts = token.split(".");
    if (parts.length < 2) return {};
    const base64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
    return JSON.parse(atob(padded)) as Record<string, unknown>;
  } catch {
    return {};
  }
}

export class CognitoAuthError extends Error {
  constructor(public readonly messageId: string) {
    super(messageId);
  }
}

export async function login(request: LoginRequest): Promise<AuthSession> {
  // env変数はテスト時のvi.stubEnvが有効になるよう関数内で読み取る
  const poolId = import.meta.env.VITE_COGNITO_USER_POOL_ID as string | undefined;
  const clientId = import.meta.env.VITE_COGNITO_CLIENT_ID as string | undefined;
  if (!poolId || !clientId) {
    throw new CognitoAuthError("MSG-AUTH-004");
  }

  const pool = new CognitoUserPool({ UserPoolId: poolId, ClientId: clientId });
  const authDetails = new AuthenticationDetails({
    Username: request.loginId,
    Password: request.password
  });
  const cognitoUser = new CognitoUser({ Username: request.loginId, Pool: pool });

  return new Promise((resolve, reject) => {
    cognitoUser.authenticateUser(authDetails, {
      async onSuccess(result) {
        const idToken = result.getIdToken().getJwtToken();
        const payload = decodeJwtPayload(idToken);
        const userId = typeof payload["sub"] === "string" ? payload["sub"] : "";
        const email = typeof payload["email"] === "string" && payload["email"].trim() !== ""
          ? payload["email"]
          : request.loginId;
        const groups = Array.isArray(payload["cognito:groups"])
          ? (payload["cognito:groups"] as string[])
          : [];
        const role = (groups[0] ?? "consumer") as AuthSession["role"];

        storeIdToken(idToken);

        try {
          await apiClient.fetchJson<void>("/api/orders/auth-events", {
            method: "POST",
            requiresAuth: true
          });
        } catch {
          // 監査ログ送信障害は認証済みセッションの成立を妨げない。
        }

        try {
          const restaurantIdentity = role === "restaurant"
            ? await apiClient.fetchJson<{ restaurantId: string; restaurantName: string }>(
                "/api/restaurant-app/me",
                { method: "GET", requiresAuth: true }
              )
            : undefined;

          resolve({
            userId,
            role,
            email,
            restaurantId: restaurantIdentity?.restaurantId,
            restaurantName: restaurantIdentity?.restaurantName
          });
        } catch (error) {
          clearIdToken();
          reject(error);
        }
      },
      onFailure(err: Error & { code?: string }) {
        const code = err.code ?? "";
        if (
          code === "NotAuthorizedException" ||
          code === "UserNotFoundException" ||
          code === "UserNotConfirmedException" ||
          code === "PasswordResetRequiredException"
        ) {
          reject(new CognitoAuthError("MSG-AUTH-002"));
        } else {
          reject(new CognitoAuthError("MSG-AUTH-004"));
        }
      }
    });
  });
}

export function toMessageId(error: unknown): string {
  if (error instanceof CognitoAuthError) {
    return error.messageId;
  }
  if (error instanceof ApiClientError) {
    return error.payload.messageId;
  }
  return "";
}
