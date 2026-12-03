import { clearAiInquirySession } from "./aiInquirySession";

export type UserRole = "consumer" | "restaurant" | "courier";

export type AuthSession = {
  userId: string;
  role: UserRole;
  email?: string;
  restaurantId?: string;
  restaurantName?: string;
};

const ALLOWED_PATHS_BY_ROLE: Readonly<Record<UserRole, readonly string[]>> = {
  consumer: [
    "/consumer/top",
    "/consumer/products",
    "/consumer/confirm",
    "/consumer/complete",
    "/consumer/status",
    "/ai/inquiry"
  ],
  restaurant: ["/restaurant/orders"],
  courier: ["/courier/orders"]
};

const SESSION_EXPIRED_FLAG_KEY = "eats.auth.sessionExpired";

/** メモリ内セッション保持（ページリロード時にクリアされる。LL設計仕様） */
let _session: AuthSession | null = null;

/** メモリ内IDトークン保持（ページリロード時にクリアされる。LL設計仕様） */
let _idToken: string | null = null;

export function storeIdToken(token: string): void {
  _idToken = token;
}
export function getIdToken(): string | null {
  return _idToken;
}
export function clearIdToken(): void {
  _idToken = null;
}

export function roleToPath(role: UserRole): string {
  switch (role) {
    case "consumer":
      return "/consumer/top";
    case "restaurant":
      return "/restaurant/orders";
    case "courier":
      return "/courier/orders";
    default:
      return "/login";
  }
}

export function canAccessPath(role: UserRole, path: string): boolean {
  const normalizedPath = path.split("?")[0].split("#")[0];
  return ALLOWED_PATHS_BY_ROLE[role].includes(normalizedPath);
}

export function saveAuthSession(session: AuthSession): void {
  _session = session;
}

export function loadAuthSession(): AuthSession | null {
  return _session;
}

export function getAuthenticatedConsumerId(): string | null {
  const session = loadAuthSession();
  if (session == null || session.role !== "consumer" || session.userId.trim() === "") {
    return null;
  }
  return session.userId;
}

export function getAuthenticatedRestaurantId(): string | null {
  const session = loadAuthSession();
  if (session == null || session.role !== "restaurant" || session.restaurantId == null) {
    return null;
  }
  return session.restaurantId.trim() !== "" ? session.restaurantId : null;
}

export function clearAuthSession(): void {
  _session = null;
  _idToken = null;
  clearAiInquirySession();
}

export function setSessionExpiredFlag(): void {
  sessionStorage.setItem(SESSION_EXPIRED_FLAG_KEY, "1");
}

export function popSessionExpiredFlag(): boolean {
  const exists = sessionStorage.getItem(SESSION_EXPIRED_FLAG_KEY) === "1";
  if (exists) {
    sessionStorage.removeItem(SESSION_EXPIRED_FLAG_KEY);
  }
  return exists;
}
