import { FormEvent, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { hasProhibitedInput } from "../lib/inputGuard";
import {
  sendAiInquiry,
  toAiInquiryMessageId
} from "../services/aiInquiryClient";
import {
  type AiInquirySession,
  clearAiInquirySession,
  getAiInquirySessionGeneration,
  loadAiInquirySession,
  saveAiInquirySession
} from "../services/aiInquirySession";

const messages: Record<string, string> = {
  "MSG-AI-001": "入力禁止情報が含まれているため送信できません。認証情報と機密情報を削除して再入力してください。",
  "MSG-AI-002": "安全でない入力パターンを検出したため送信できません。入力内容を修正してください。",
  "MSG-AI-003": "AI 応答の取得に失敗しました。時間をおいて再試行してください。",
  "MSG-AI-004": "業務データの照会に失敗しました。時間をおいて再試行してください。",
  "MSG-AUTH-003": "セッションの有効期限が切れました。再度ログインしてください。"
};

export function AiInquiryPage(): JSX.Element {
  const navigate = useNavigate();
  const [inquiryText, setInquiryText] = useState("");
  const [inquirySession, setInquirySession] = useState<AiInquirySession>(() => (
    loadAiInquirySession() ?? { chatHistory: [], conversationContext: null }
  ));
  const [messageId, setMessageId] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const resolvedMessage = useMemo(() => {
    if (messageId === "") {
      return "";
    }
    return messages[messageId] ?? messages["MSG-AI-003"];
  }, [messageId]);

  const onSubmit = async (event: FormEvent<HTMLFormElement>): Promise<void> => {
    event.preventDefault();
    if (isSubmitting) {
      return;
    }

    const trimmed = inquiryText.trim();
    if (trimmed === "" || hasProhibitedInput(trimmed)) {
      setMessageId("MSG-AI-001");
      return;
    }

    setIsSubmitting(true);
    setMessageId("");
    const submissionGeneration = getAiInquirySessionGeneration();

    const pendingSession: AiInquirySession = {
      ...inquirySession,
      chatHistory: [...inquirySession.chatHistory, { role: "user", text: trimmed }]
    };
    setInquirySession(pendingSession);
    saveAiInquirySession(pendingSession, submissionGeneration);

    try {

      console.log(
        "sending context",
        inquirySession.conversationContext
      );

      const response = await sendAiInquiry({
        inquiryText: trimmed,
        context: inquirySession.conversationContext
      });
      const completedSession: AiInquirySession = {
        conversationContext: response.context,
        chatHistory: [
          ...pendingSession.chatHistory,
          {
            role: "assistant",
            text: response.answerText,
            referencedOrderId: response.referencedOrderId ?? undefined
          }
        ]
      };
      if (saveAiInquirySession(completedSession, submissionGeneration)) {
        setInquirySession(completedSession);
        setInquiryText("");
      }
    } catch (error) {
      const nextMessageId = toAiInquiryMessageId(error);
      setMessageId(nextMessageId);
      if (nextMessageId === "MSG-AUTH-003") {
        navigate("/login", { replace: true });
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const candidates = inquirySession.conversationContext?.candidates ?? [];

  const clearInquiry = (): void => {
    if (isSubmitting) {
      return;
    }
    clearAiInquirySession();
    setInquirySession({ chatHistory: [], conversationContext: null });
    setInquiryText("");
    setMessageId("");
  };

  const onPickCandidate = (orderId: string): void => {
    if (isSubmitting) {
      return;
    }
    setInquirySession((previous) =>
      previous.conversationContext != null
        ? {
            ...previous,
            conversationContext: { ...previous.conversationContext, resolvedOrderId: orderId }
          }
        : previous
    );
    setInquiryText(`注文 ${orderId} の状況を教えてください`);
  };

  const canSubmit = !isSubmitting && inquiryText.trim() !== "";

  return (
    <section
      className="ai-inquiry"
      aria-labelledby="ai-inquiry-title"
      style={{ display: "flex", flexDirection: "column", minHeight: "100%" }}
    >
      <h2 id="ai-inquiry-title" className="section-label" style={{ padding: "0 var(--space-4)" }}>
        AI問合せチャット
      </h2>

      <div className="ai-inquiry-actions" aria-label="問い合わせ操作">
        <button type="button" className="btn btn-secondary" onClick={clearInquiry} disabled={isSubmitting}>
          新しい問い合わせを開始
        </button>
        <button type="button" className="btn btn-secondary" onClick={clearInquiry} disabled={isSubmitting}>
          問い合わせを終了
        </button>
      </div>

      <p className="chat-disclaimer" role="note">
        AI 回答は参考情報です。確認責任はプロダクトオーナーおよび業務責任者が持ちます。
      </p>

      <div
        className="chat-thread"
        aria-label="チャット履歴"
        style={{ flex: 1, padding: "var(--space-4)" }}
      >
        {/* メッセージ有無に関わらず常設（aria-live の読み上げ契約と .message-error の参照を維持） */}
        <div
          className="banner banner-error message-banner message-error"
          role="status"
          aria-live="polite"
          style={resolvedMessage === "" ? { display: "none" } : undefined}
        >
          {resolvedMessage}
        </div>

        {inquirySession.chatHistory.map((message, index) => {
          const isUser = message.role === "user";
          return (
            <div
              key={`${message.role}-${index}`}
              className={`chat-row ${isUser ? "is-user" : "is-ai"}`}
            >
              <div className="chat-bubble">
                <div className="chat-who">{isUser ? "あなた" : "AI"}</div>
                <div className="chat-text">{message.text}</div>
                {message.referencedOrderId != null ? (
                  <div className="chat-msgid">参照注文ID: {message.referencedOrderId}</div>
                ) : null}
              </div>
            </div>
          );
        })}

        {isSubmitting ? (
          <div className="spinner-row" aria-live="polite">
            <span className="spinner" aria-hidden="true" />
            <span style={{ fontSize: "var(--fs-caption)" }}>AIが回答を作成中…</span>
          </div>
        ) : null}

        {candidates.length > 0 ? (
          <div>
            <div className="text-muted" style={{ fontSize: "var(--fs-caption)", marginBottom: "var(--space-2)" }}>
              context.candidates から選ぶ
            </div>
            <div style={{ display: "flex", flexWrap: "wrap", gap: "var(--space-2)" }}>
              {candidates.map((candidate) => (
                <button
                  key={candidate.orderId}
                  type="button"
                  className="btn btn-secondary"
                  style={{ fontSize: "var(--fs-caption)" }}
                  disabled={isSubmitting}
                  onClick={() => onPickCandidate(candidate.orderId)}
                >
                  {candidate.orderId}
                </button>
              ))}
            </div>
          </div>
        ) : null}
      </div>

      <form className="ai-inquiry-form chat-inputbar" onSubmit={onSubmit} noValidate>
        <label htmlFor="inquiryText" className="section-label">
          問い合わせ文 *
        </label>
        <div className="chat-inputrow">
          <textarea
            id="inquiryText"
            name="inquiryText"
            className="input"
            value={inquiryText}
            onChange={(event) => setInquiryText(event.target.value)}
            maxLength={1000}
            rows={6}
            disabled={isSubmitting}
            aria-invalid={messageId === "MSG-AI-001" || messageId === "MSG-AI-002"}
            placeholder="例: 私の注文はどうなっていますか？"
          />

          <button
            type="submit"
            className="btn btn-primary"
            style={{ minHeight: "44px", whiteSpace: "nowrap", flex: "none" }}
            disabled={!canSubmit}
          >
            {isSubmitting ? "送信中..." : "送信"}
          </button>
        </div>
      </form>
    </section>
  );
}
