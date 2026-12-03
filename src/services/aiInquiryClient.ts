import { ApiClientError, apiClient } from "./apiClient";

export const AI_INQUIRY_TIMEOUT_MS = Number.parseInt(
  import.meta.env.VITE_AI_INQUIRY_TIMEOUT_MS ?? "30000",
  10
);

export type InquiryIntent =
  | "RECENT_ORDER"
  | "ORDER_DETAIL"
  | "DELIVERY_STATUS"
  | "STORE_STATUS"
  | "OTHER";

export type InquiryConversationContext = {
  resolvedOrderId: string | null;
  candidates: Array<{
    orderId: string;
    orderedAt: string;
  }>;
  lastIntent: InquiryIntent | null;
};

export type AiInquiryRequest = {
  inquiryText: string;
  context?: InquiryConversationContext | null;
};

export type AiInquiryResponse = {
  answerText: string;
  referencedOrderId: string | null;
  context: InquiryConversationContext;
};

type InquiryApiResponse = {
  messageId: string;
  answer: string;
  context: InquiryConversationContext;
};

export async function sendAiInquiry(request: AiInquiryRequest): Promise<AiInquiryResponse> {
  const response = await apiClient.fetchJson<InquiryApiResponse>(
    "/api/inquiry-ai/ask",
    {
      method: "POST",
      body: JSON.stringify({
        question: request.inquiryText,
        ...(request.context == null ? {} : { context: request.context })
      }),
      requiresAuth: true,
      timeoutMs: AI_INQUIRY_TIMEOUT_MS
    }
  );

  return {
    answerText: response.answer,
    referencedOrderId: response.context.resolvedOrderId,
    context: response.context
  };
}

export function toAiInquiryMessageId(error: unknown): string {
  if (error instanceof ApiClientError) {
    if (error.payload.status === 401) {
      return "MSG-AUTH-003";
    }
    if (
      error.payload.messageId === "MSG-AI-001"
      || error.payload.messageId === "MSG-AI-002"
      || error.payload.messageId === "MSG-AI-003"
      || error.payload.messageId === "MSG-AI-004"
    ) {
      return error.payload.messageId;
    }
  }
  return "MSG-AI-003";
}
