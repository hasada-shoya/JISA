import { ApiClientError, apiClient } from "./apiClient";

export type OrderItemInput = {
  itemId: string;
  name: string;
  unitPrice: number;
  quantity: number;
  category: string;
};

export type AiOrderCandidate = {
  candidateId: string;
  merchantId: string;
  totalPt: number;
  predictedDeliveryMinutes: number;
  items: OrderItemInput[];
};

export type AiOrderMandate = {
  intent: {
    maxPerCart: number;
    allowedMerchants: string[];
    allowedCategories: string[];
    expiry: string;
    allowedActions: string[];
  };
  wallet: {
    currency: string;
    balancePt: number;
    budgetPt: number;
  };
};

export type AiOrderExecution = {
  status: "EXECUTED" | "REJECTED";
  orderId: string | null;
  chargedPt: number | null;
  walletAfter: number | null;
  rejectReason: string | null;
};

export type MerchantDirectoryEntry = {
  restaurantId: string;
  restaurantName: string;
};

const PROHIBITED_INPUT_PATTERNS: RegExp[] = [
  /\b\d{12}\b/,
  /マイナンバー/,
  /個人番号/,
  /password/i,
  /パスワード/,
  /認証情報/,
  /api[-_ ]?key/i,
  /秘密鍵/
];

export function containsProhibitedInput(text: string): boolean {
  return PROHIBITED_INPUT_PATTERNS.some((pattern) => pattern.test(text));
}

export function resolveAiOrderErrorMessage(
  status: number,
  errorCode: string,
  defaultMessage: string
): string {
  if (status === 400 && errorCode === "PROHIBITED_INPUT") {
    return "入力禁止情報が含まれているため候補を作成できません。認証情報と機密情報を削除して再入力してください。";
  }
  if (status === 409 && errorCode === "DUPLICATE_SUBMISSION") {
    return "送信中です。注文ボタンは 1 回だけ押してください。";
  }
  if (status === 409 && errorCode === "STOCK_SHORTAGE") {
    return "在庫が不足しているため注文を確定できません。商品または数量を変更してください。";
  }
  if (status === 422 && errorCode === "ORDER_CANDIDATE_NOT_FOUND") {
    return "AI による注文候補の作成に失敗しました。条件を変更して再入力してください。";
  }
  if (status === 503 && errorCode === "AI_PROVIDER_UNAVAILABLE") {
    return "AI による注文候補の作成に失敗しました。条件を変更して再入力してください。";
  }
  if (status === 500 && errorCode === "ORDER_CREATE_FAILED") {
    return "注文登録に失敗しました。内容を確認して再試行してください。";
  }
  return defaultMessage;
}

export async function requestAiOrderMandate(): Promise<AiOrderMandate> {
  return apiClient.fetchJson<AiOrderMandate>(
    "/api/ai/order/mandate",
    { requiresAuth: true }
  );
}

export async function requestAiOrderCandidate(
  promptText: string,
  merchantId: string
): Promise<AiOrderCandidate> {
  return apiClient.fetchJson<AiOrderCandidate>(
    "/api/ai/order/candidates",
    {
      method: "POST",
      body: JSON.stringify({ promptText, merchantId }),
      requiresAuth: true
    }
  );
}

export async function requestMerchantDirectory(): Promise<MerchantDirectoryEntry[]> {
  return apiClient.fetchJson<MerchantDirectoryEntry[]>(
    "/api/restaurants",
    { requiresAuth: true }
  );
}

export async function executeAiOrder(candidateId: string): Promise<AiOrderExecution> {
  return apiClient.fetchJson<AiOrderExecution>(
    "/api/ai/order/execute",
    {
      method: "POST",
      body: JSON.stringify({ candidateId, approved: true }),
      requiresAuth: true
    }
  );
}

export function isUnauthorizedError(error: unknown): boolean {
  return error instanceof ApiClientError && error.payload.status === 401;
}

export function resolveErrorFromUnknown(error: unknown, fallbackMessage: string): string {
  if (error instanceof ApiClientError) {
    return resolveAiOrderErrorMessage(
        error.payload.status,
        error.payload.errorCode,
        error.payload.message || fallbackMessage
    );
  }
  return fallbackMessage;
}