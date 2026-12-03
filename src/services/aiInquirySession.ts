import type { InquiryConversationContext } from "./aiInquiryClient";

export type ChatMessage = {
  role: "user" | "assistant";
  text: string;
  referencedOrderId?: string;
};

export type AiInquirySession = {
  chatHistory: ChatMessage[];
  conversationContext: InquiryConversationContext | null;
};

let currentSession: AiInquirySession | null = null;
let sessionGeneration = 0;

function cloneSession(session: AiInquirySession): AiInquirySession {
  return {
    chatHistory: session.chatHistory.map((message) => ({ ...message })),
    conversationContext: session.conversationContext == null
      ? null
      : {
          ...session.conversationContext,
          candidates: session.conversationContext.candidates.map((candidate) => ({ ...candidate }))
        }
  };
}

export function loadAiInquirySession(): AiInquirySession | null {
  return currentSession == null ? null : cloneSession(currentSession);
}

export function getAiInquirySessionGeneration(): number {
  return sessionGeneration;
}

export function saveAiInquirySession(
  session: AiInquirySession,
  expectedGeneration = sessionGeneration
): boolean {
  if (expectedGeneration !== sessionGeneration) {
    return false;
  }
  currentSession = cloneSession(session);
  return true;
}

export function clearAiInquirySession(): void {
  currentSession = null;
  sessionGeneration += 1;
}