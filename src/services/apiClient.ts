import { clearAuthSession, getIdToken, setSessionExpiredFlag } from "./authSession";

export type ApiError = {
  status: number;
  errorCode: string;
  messageId: string;
  message: string;
  traceId: string;
};

export class ApiClientError extends Error {
  readonly payload: ApiError;

  constructor(payload: ApiError) {
    super(payload.message);
    this.payload = payload;
  }
}

export type ApiClientRequestInit = RequestInit & {
  requiresAuth?: boolean;
  timeoutMs?: number;
};

const TRACE_ID_HEADER = "X-Correlation-Id";
const AWS_TRACE_ID_HEADER = "X-Amzn-Trace-Id";
const CLOUDFRONT_REQUEST_ID_HEADER = "X-Amz-Cf-Id";

function resolveTimeoutFromEnv(rawValue: string | undefined, fallback: number): number {
  const parsed = Number.parseInt(rawValue ?? "", 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

const DEFAULT_API_TIMEOUT_MS = resolveTimeoutFromEnv(import.meta.env.VITE_API_TIMEOUT_MS, 100000);
export const ORDER_API_TIMEOUT_MS = resolveTimeoutFromEnv(import.meta.env.VITE_ORDER_API_TIMEOUT_MS, 100000);
export const DELIVERY_PREDICT_TIMEOUT_MS = resolveTimeoutFromEnv(
  import.meta.env.VITE_DELIVERY_PREDICT_TIMEOUT_MS,
  100000
);

function buildDefaultApiError(status: number): ApiError {
  return {
    status,
    errorCode: "UNKNOWN_ERROR",
    messageId: "",
    message: "予期しないエラーが発生しました。",
    traceId: ""
  };
}

function createTraceId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return `correlation-${crypto.randomUUID()}`;
  }
  return `correlation-${Date.now()}`;
}

function resolveTimeoutMs(timeoutMs?: number): number {
  if (timeoutMs != null && Number.isFinite(timeoutMs) && timeoutMs > 0) {
    return timeoutMs;
  }
  if (Number.isFinite(DEFAULT_API_TIMEOUT_MS) && DEFAULT_API_TIMEOUT_MS > 0) {
    return DEFAULT_API_TIMEOUT_MS;
  }
  return 5000;
}

function resolveTraceIdFromResponse(response: Response, fallbackTraceId: string): string {
  const fromTraceHeader = response.headers?.get(TRACE_ID_HEADER);
  if (fromTraceHeader != null && fromTraceHeader !== "") {
    return fromTraceHeader;
  }

  const fromAwsTraceHeader = response.headers?.get(AWS_TRACE_ID_HEADER);
  if (fromAwsTraceHeader != null && fromAwsTraceHeader !== "") {
    return fromAwsTraceHeader;
  }

  const fromCloudFrontRequestId = response.headers?.get(CLOUDFRONT_REQUEST_ID_HEADER);
  if (fromCloudFrontRequestId != null && fromCloudFrontRequestId !== "") {
    return fromCloudFrontRequestId;
  }

  return fallbackTraceId;
}

export async function fetchJson<T>(
  input: RequestInfo | URL,
  init?: RequestInit,
  options?: { requiresAuth?: boolean; timeoutMs?: number }
): Promise<T> {
  const requiresAuth = options?.requiresAuth ?? false;
  const timeoutMs = resolveTimeoutMs(options?.timeoutMs);
  const headers = new Headers(init?.headers ?? {});
  const traceId = createTraceId();

  if (!headers.has(TRACE_ID_HEADER)) {
    headers.set(TRACE_ID_HEADER, traceId);
  }

  const idToken = getIdToken();
  if (idToken != null && !headers.has("Authorization")) {
    headers.set("Authorization", `Bearer ${idToken}`);
  }

  if (!headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), timeoutMs);
  const requestInit: RequestInit = {
    ...init,
    headers,
    signal: init?.signal ?? controller.signal,
    credentials: init?.credentials ?? "include"
  };

  let response: Response;
  try {
    response = await fetch(input, requestInit);
  } catch (error) {
    clearTimeout(timeoutId);
    if (error instanceof DOMException && error.name === "AbortError") {
      throw new ApiClientError({
        status: 504,
        errorCode: "API_TIMEOUT",
        messageId: "",
        message: "通信がタイムアウトしました。時間をおいて再試行してください。",
        traceId
      });
    }
    throw error;
  }
  clearTimeout(timeoutId);

  if (!response.ok) {
    let payload = buildDefaultApiError(response.status);
    try {
      const parsed = (await response.json()) as Partial<ApiError> & { error?: unknown };
      const responseMessage = typeof parsed.message === "string"
        ? parsed.message
        : typeof parsed.error === "string"
          ? parsed.error
          : payload.message;
      payload = {
        ...buildDefaultApiError(response.status),
        ...parsed,
        status: response.status,
        message: responseMessage,
        traceId:
          typeof parsed.traceId === "string" && parsed.traceId !== ""
            ? parsed.traceId
            : resolveTraceIdFromResponse(response, traceId)
      };
    } catch {
      payload = {
        ...buildDefaultApiError(response.status),
        traceId: resolveTraceIdFromResponse(response, traceId)
      };
    }

    if (requiresAuth && response.status === 401) {
      clearAuthSession();
      setSessionExpiredFlag();
    }

    throw new ApiClientError(payload);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

export const apiClient = {
  fetchJson<T>(input: RequestInfo | URL, init?: ApiClientRequestInit): Promise<T> {
    const requiresAuth = init?.requiresAuth ?? false;
    const timeoutMs = init?.timeoutMs;
    const requestInit = init == null
      ? undefined
      : {
          ...init,
          requiresAuth: undefined,
          timeoutMs: undefined
        };
    return fetchJson<T>(input, requestInit, { requiresAuth, timeoutMs });
  }
};
