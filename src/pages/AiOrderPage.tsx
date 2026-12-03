import { FormEvent, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { formatDateTimeInJst } from "../lib/dateTime";
import {
  containsProhibitedInput,
  executeAiOrder,
  isUnauthorizedError,
  requestAiOrderCandidate,
  requestAiOrderMandate,
  requestMerchantDirectory,
  resolveErrorFromUnknown,
  type AiOrderCandidate,
  type AiOrderExecution,
  type AiOrderMandate
} from "../services/aiOrder";

export function AiOrderPage(): JSX.Element {
  const navigate = useNavigate();
  const generateLockRef = useRef<boolean>(false);
  const submitLockRef = useRef<boolean>(false);
  const [promptText, setPromptText] = useState<string>("");
  const [mandate, setMandate] = useState<AiOrderMandate | null>(null);
  const [merchantId, setMerchantId] = useState<string>("");
  const [candidate, setCandidate] = useState<AiOrderCandidate | null>(null);
  const [executionResult, setExecutionResult] = useState<AiOrderExecution | null>(null);
  const [errorMessage, setErrorMessage] = useState<string>("");
  const [infoMessage, setInfoMessage] = useState<string>("");
  const [isGenerating, setIsGenerating] = useState<boolean>(false);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [showFinalConfirm, setShowFinalConfirm] = useState<boolean>(false);
  const [merchantNames, setMerchantNames] = useState<Record<string, string>>({});

  const resolveMerchantLabel = (targetMerchantId: string): string => {
    const merchantName = merchantNames[targetMerchantId];
    return merchantName != null ? `${merchantName}（${targetMerchantId}）` : targetMerchantId;
  };

  useEffect(() => {
    let active = true;
    void requestMerchantDirectory()
      .then((entries) => {
        if (!active) {
          return;
        }
        const nameMap: Record<string, string> = {};
        entries.forEach((entry) => {
          nameMap[entry.restaurantId] = entry.restaurantName;
        });
        setMerchantNames(nameMap);
      })
      .catch(() => {
        // 店舗名は補助表示のため、取得に失敗した場合は店舗IDのみの表示にフォールバックする
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let active = true;
    void requestAiOrderMandate()
      .then((response) => {
        if (!active) {
          return;
        }
        setMandate(response);
        setMerchantId(response.intent.allowedMerchants[0] ?? "");
      })
      .catch((error: unknown) => {
        if (!active) {
          return;
        }
        if (isUnauthorizedError(error)) {
          navigate("/login", { replace: true });
          return;
        }
        setErrorMessage(resolveErrorFromUnknown(error, "Mandateの取得に失敗しました。"));
      });
    return () => {
      active = false;
    };
  }, [navigate]);

  const handleGenerateCandidate = async (event: FormEvent<HTMLFormElement>): Promise<void> => {
    event.preventDefault();

    if (isGenerating || generateLockRef.current) {
      return;
    }

    const normalizedPrompt = promptText.trim();
    if (normalizedPrompt === "") {
      setErrorMessage("自然文を入力してから候補を作成してください。");
      setInfoMessage("");
      return;
    }

    if (containsProhibitedInput(normalizedPrompt)) {
      setErrorMessage(
        "入力禁止情報が含まれているため候補を作成できません。認証情報と機密情報を削除して再入力してください。"
      );
      setInfoMessage("");
      return;
    }

    if (merchantId === "") {
      setErrorMessage("注文可能な店舗がMandateに設定されていません。");
      setInfoMessage("");
      return;
    }

    generateLockRef.current = true;
    setIsGenerating(true);
    setErrorMessage("");
    setInfoMessage("");

    try {
      const response = await requestAiOrderCandidate(normalizedPrompt, merchantId);
      setCandidate(response);
      setExecutionResult(null);
      setShowFinalConfirm(false);
      setInfoMessage("候補を作成しました。内容を確認して承認してください。");
    } catch (error) {
      if (isUnauthorizedError(error)) {
        navigate("/login", { replace: true });
        return;
      }
      setErrorMessage(resolveErrorFromUnknown(error, "候補作成に失敗しました。"));
    } finally {
      generateLockRef.current = false;
      setIsGenerating(false);
    }
  };

  const handleRetryInput = (): void => {
    if (isGenerating || isSubmitting) {
      return;
    }
    setCandidate(null);
    setExecutionResult(null);
    setShowFinalConfirm(false);
    setErrorMessage("");
    setInfoMessage("候補を破棄しました。自然文を再入力してください。");
  };

  const handleOpenFinalConfirm = (): void => {
    if (candidate == null) {
      return;
    }

    setShowFinalConfirm(true);
    setErrorMessage("");
    setInfoMessage("");
  };

  const handleSubmitOrder = async (): Promise<void> => {
    if (candidate == null) {
      return;
    }

    if (!showFinalConfirm) {
      setErrorMessage("最終確認を完了してから注文してください。");
      setInfoMessage("");
      return;
    }

    if (isSubmitting || submitLockRef.current) {
      setInfoMessage("送信中です。注文ボタンは 1 回だけ押してください。");
      return;
    }

    submitLockRef.current = true;
    setIsSubmitting(true);
    setErrorMessage("");
    setInfoMessage("");

    try {
      const response = await executeAiOrder(candidate.candidateId);
      setExecutionResult(response);
      setShowFinalConfirm(false);
      if (response.status === "REJECTED" || response.orderId == null) {
        setErrorMessage(`注文を実行できませんでした: ${response.rejectReason ?? "UNKNOWN"}`);
        return;
      }
      setInfoMessage("注文と疑似決済を実行しました。");
    } catch (error) {
      if (isUnauthorizedError(error)) {
        navigate("/login", { replace: true });
        return;
      }
      setErrorMessage(resolveErrorFromUnknown(error, "注文登録に失敗しました。"));
    } finally {
      submitLockRef.current = false;
      setIsSubmitting(false);
    }
  };

  return (
    <section className="ai-order-card" aria-labelledby="ai-order-title">
      <h2 id="ai-order-title" style={{ fontFamily: "var(--font-heading)", fontWeight: 800 }}>
        注文代行AIチャット
      </h2>

      {errorMessage !== "" && (
        <div className="banner banner-error" role="alert" aria-live="assertive">
          {errorMessage}
        </div>
      )}
      {infoMessage !== "" && (
        <div className="banner banner-toast" role="status" aria-live="polite">
          {infoMessage}
        </div>
      )}

      <section
        aria-label="Mandateと疑似wallet"
        style={{
          background: "var(--color-surface)",
          borderTop: "2px solid var(--color-divider)",
          padding: "12px 14px",
          marginTop: "var(--space-3)"
        }}
      >
        <div className="section-label">承認枠 · Mandate</div>
        {mandate == null ? (
          <p className="text-muted" style={{ marginTop: "var(--space-2)" }}>
            取得中...
          </p>
        ) : (
          <>
            <div
              style={{
                display: "grid",
                gridTemplateColumns: "1fr 1fr",
                gap: "8px",
                marginTop: "8px",
                fontSize: "var(--fs-caption)"
              }}
            >
              <div>
                <span className="text-muted">1カート上限</span>
                <br />
                <b>{mandate.intent.maxPerCart} pt</b>
              </div>
              <div>
                <span className="text-muted">残高</span>
                <br />
                <b>{mandate.wallet.balancePt} {mandate.wallet.currency}</b>
              </div>
              <div>
                <span className="text-muted">予算</span>
                <br />
                <b>{mandate.wallet.budgetPt} {mandate.wallet.currency}</b>
              </div>
              <div>
                <span className="text-muted">有効期限</span>
                <br />
                <b>{formatDateTimeInJst(mandate.intent.expiry)}</b>
              </div>
              <div>
                <span className="text-muted">許可カテゴリ</span>
                <br />
                <b>{mandate.intent.allowedCategories.join(", ")}</b>
              </div>
            </div>
            <div className="field" style={{ marginTop: "10px" }}>
              <label htmlFor="merchantId">対象店舗 *</label>
              <select
                id="merchantId"
                className="input"
                value={merchantId}
                onChange={(event) => setMerchantId(event.target.value)}
                disabled={mandate == null || isGenerating || isSubmitting}
              >
                {(mandate?.intent.allowedMerchants ?? []).map((allowedMerchantId) => (
                  <option key={allowedMerchantId} value={allowedMerchantId}>
                    {resolveMerchantLabel(allowedMerchantId)}
                  </option>
                ))}
              </select>
              {merchantId !== "" && (
                <p className="ai-order-selected-merchant text-muted" style={{ marginTop: "6px", fontSize: "var(--fs-caption)" }}>
                  注文先店舗: {resolveMerchantLabel(merchantId)}
                </p>
              )}
            </div>
          </>
        )}
      </section>

      <form
        onSubmit={handleGenerateCandidate}
        className="chat-inputbar"
        noValidate
        style={{ position: "static", marginTop: "var(--space-3)" }}
      >
        <label htmlFor="promptText" className="eyebrow" style={{ display: "block", marginBottom: "6px" }}>
          自然文入力 *
        </label>
        <div className="chat-inputrow">
          <textarea
            id="promptText"
            className="input"
            value={promptText}
            onChange={(event) => setPromptText(event.target.value)}
            placeholder="例: ピザを2枚と炭酸飲料を届けてほしい"
            rows={4}
            disabled={isGenerating || isSubmitting}
          />
          <button
            type="submit"
            className="btn btn-primary"
            style={{ minHeight: "44px", whiteSpace: "nowrap", flex: "none" }}
            disabled={mandate == null || merchantId === "" || isGenerating || isSubmitting}
          >
            {isGenerating ? "候補作成中..." : "候補を作成"}
          </button>
        </div>
      </form>

      {candidate != null && (
        <div className="ai-order-candidate" aria-live="polite" style={{ marginTop: "var(--space-3)" }}>
          <div className="cand-card">
            <div className="section-label">候補カート · {candidate.candidateId}</div>
            <p className="mono" style={{ fontSize: "var(--fs-caption)", margin: "4px 0 6px" }}>候補ID: {candidate.candidateId}</p>
            <p className="text-muted" style={{ fontSize: "var(--fs-caption)", margin: "0 0 6px" }}>
              注文先店舗: {resolveMerchantLabel(candidate.merchantId)}
            </p>
            {candidate.items.map((item) => (
              <div className="cand-row" key={item.itemId}>
                <span style={{ flex: 1 }}>{item.name}</span>
                <span className="text-muted">{item.category}</span>
                <span>{item.unitPrice} pt</span>
                <span>×{item.quantity}</span>
              </div>
            ))}
            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "baseline",
                marginTop: "8px"
              }}
            >
              <span className="text-muted" style={{ fontSize: "var(--fs-caption)" }}>
                配達予測時間: {candidate.predictedDeliveryMinutes} 分
              </span>
              <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800, fontSize: "var(--fs-title)" }}>
                決済予定: {candidate.totalPt} pt
              </span>
            </div>

            {executionResult == null && (
              <>
                <button
                  type="button"
                  className="btn btn-primary btn-block"
                  onClick={handleOpenFinalConfirm}
                  disabled={isGenerating || isSubmitting}
                >
                  承認する
                </button>
                <button
                  type="button"
                  className="btn btn-ghost"
                  style={{ marginTop: "8px", fontSize: "var(--fs-caption)", padding: 0 }}
                  onClick={handleRetryInput}
                  disabled={isGenerating || isSubmitting}
                >
                  やり直す
                </button>
              </>
            )}
          </div>

          {showFinalConfirm && (
            <div className="sheet-backdrop">
              <div className="sheet ai-order-final-confirm">
                <div className="section-label">最終確認</div>
                <div
                  style={{
                    fontFamily: "var(--font-heading)",
                    fontWeight: 800,
                    fontSize: "var(--fs-title)",
                    marginTop: "6px"
                  }}
                >
                  この内容で疑似決済しますか？
                </div>
                <hr className="hr" />
                {candidate.items.map((item) => (
                  <div className="cand-row" key={item.itemId} style={{ fontSize: "var(--fs-body)" }}>
                    <span style={{ flex: 1 }}>{item.name}</span>
                    <span className="text-muted">×{item.quantity}</span>
                    <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800 }}>{item.unitPrice} pt</span>
                  </div>
                ))}
                <div
                  style={{
                    display: "flex",
                    justifyContent: "space-between",
                    paddingTop: "10px",
                    marginTop: "6px",
                    borderTop: "2px solid var(--color-divider)"
                  }}
                >
                  <span style={{ fontSize: "var(--fs-body)" }}>請求（totalPt）</span>
                  <span style={{ fontFamily: "var(--font-heading)", fontWeight: 800, fontSize: "var(--fs-title)" }}>
                    {candidate.totalPt} pt
                  </span>
                </div>
                <div style={{ display: "flex", gap: "8px", marginTop: "16px" }}>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    style={{ flex: 1 }}
                    onClick={() => setShowFinalConfirm(false)}
                    disabled={isGenerating || isSubmitting}
                  >
                    やめる
                  </button>
                  <button
                    type="button"
                    className="btn btn-primary"
                    style={{ flex: 1 }}
                    onClick={() => void handleSubmitOrder()}
                    disabled={isSubmitting}
                  >
                    {isSubmitting ? "注文中..." : "この内容で注文する"}
                  </button>
                </div>
              </div>
            </div>
          )}

          {executionResult != null && (
            <div
              className="ai-order-execution-result"
              role="status"
              style={{
                marginTop: "var(--space-3)",
                background: "var(--color-surface)",
                borderTop: "2px solid var(--color-accent)",
                padding: "12px 14px"
              }}
            >
              <div className="section-label">実行結果</div>
              <p style={{ marginTop: "6px" }}>状態: {executionResult.status}</p>
              {executionResult.status === "EXECUTED" ? (
                <>
                  <p className="mono" style={{ fontSize: "var(--fs-body)" }}>注文ID: {executionResult.orderId}</p>
                  <p>決済pt: {executionResult.chargedPt}</p>
                  <p>
                    決済後残高:{" "}
                    <b style={{ fontFamily: "var(--font-heading)", fontWeight: 800 }}>
                      {executionResult.walletAfter} pt
                    </b>
                  </p>
                </>
              ) : (
                <p style={{ color: "var(--color-accent-700)" }}>拒否理由: {executionResult.rejectReason}</p>
              )}
            </div>
          )}
        </div>
      )}
    </section>
  );
}
