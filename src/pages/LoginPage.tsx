import { FormEvent, useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { login, toMessageId } from "../services/authApi";
import {
  loadAuthSession,
  popSessionExpiredFlag,
  roleToPath,
  saveAuthSession,
  type UserRole
} from "../services/authSession";

const messages: Record<string, string> = {
  "MSG-AUTH-001": "メールアドレスまたはユーザー ID とパスワードを入力してください。",
  "MSG-AUTH-002": "認証情報が一致しません。入力内容を確認して再度ログインしてください。",
  "MSG-AUTH-003": "セッションの有効期限が切れました。再度ログインしてください。",
  "MSG-AUTH-004": "認証基盤で障害が発生しました。時間をおいて再試行してください。",
  "MSG-AUTH-005": "認証失敗回数が上限に達しました。しばらく待ってから再度ログインしてください。"
};

function resolvePathByRole(role: UserRole): string {
  return roleToPath(role);
}

export function LoginPage(): JSX.Element {
  const location = useLocation();
  const navigate = useNavigate();
  const [loginId, setLoginId] = useState("");
  const [password, setPassword] = useState("");
  const [messageId, setMessageId] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    if (popSessionExpiredFlag()) {
      setMessageId("MSG-AUTH-003");
    }

    const forceShowLogin = new URLSearchParams(location.search).get("fromNav") === "1";
    if (forceShowLogin) {
      return;
    }

    const session = loadAuthSession();
    if (session != null) {
      navigate(resolvePathByRole(session.role), { replace: true });
    }
  }, [location.search, navigate]);

  const onSubmit = async (event: FormEvent<HTMLFormElement>): Promise<void> => {
    event.preventDefault();

    if (isSubmitting) {
      return;
    }

    if (loginId.trim() === "" || password.trim() === "") {
      setMessageId("MSG-AUTH-001");
      return;
    }

    setIsSubmitting(true);
    setMessageId("");

    try {
      const session = await login({ loginId: loginId.trim(), password });
      saveAuthSession(session);
      navigate(resolvePathByRole(session.role), { replace: true });
    } catch (error) {
      const apiMessageId = toMessageId(error);
      if (
        apiMessageId === "MSG-AUTH-002"
        || apiMessageId === "MSG-AUTH-004"
        || apiMessageId === "MSG-AUTH-005"
        || apiMessageId === "MSG-AUTH-001"
      ) {
        setMessageId(apiMessageId);
      } else {
        setMessageId("MSG-AUTH-004");
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <section
      className="login-card"
      aria-labelledby="login-title"
      style={{ padding: "36px 22px", textAlign: "left" }}
    >
      <div
        id="login-title"
        style={{
          fontFamily: "var(--font-heading)",
          fontWeight: 800,
          fontSize: "var(--fs-display)",
          lineHeight: 1,
          letterSpacing: "-.03em"
        }}
      >
        EATs
      </div>
      <div
        style={{
          fontSize: "var(--fs-caption)",
          letterSpacing: ".1em",
          textTransform: "uppercase",
          color: "var(--color-neutral-600)",
          marginTop: "6px"
        }}
      >
        Cognito 認証
      </div>
      <p
        className="login-caption"
        style={{ fontSize: "var(--fs-body)", color: "var(--color-neutral-700)", marginTop: "10px" }}
      >
        ログイン情報を入力してください。
      </p>

      <hr className="hr" />

      <div
        className="login-message"
        role="status"
        aria-live="polite"
        style={{
          minHeight: messageId !== "" ? undefined : 0,
          fontSize: "var(--fs-caption)",
          color: "var(--color-accent-700)",
          marginBottom: messageId !== "" ? "12px" : 0
        }}
      >
        {messageId !== "" ? messages[messageId] : ""}
      </div>

      <form className="login-form" onSubmit={onSubmit} noValidate>
        <div className="field" style={{ marginBottom: "14px" }}>
          <label htmlFor="loginId">メールアドレス *</label>
          <input
            id="loginId"
            name="loginId"
            className="input"
            type="text"
            autoComplete="username"
            placeholder="user@example.com"
            value={loginId}
            onChange={(event) => setLoginId(event.target.value)}
            aria-invalid={messageId === "MSG-AUTH-001"}
          />
        </div>

        <div className="field" style={{ marginBottom: "6px" }}>
          <label htmlFor="password">パスワード *</label>
          <input
            id="password"
            name="password"
            className="input"
            type="password"
            autoComplete="current-password"
            placeholder="••••••••"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            aria-invalid={messageId === "MSG-AUTH-001"}
          />
        </div>

        <button
          type="submit"
          className="btn btn-primary btn-block"
          style={{ marginTop: "16px", padding: "11px 14px" }}
          disabled={isSubmitting}
        >
          {isSubmitting ? "送信中..." : "ログイン"}
        </button>
      </form>

      <div
        className="login-demo-accounts"
        aria-label="テスト用アカウント"
        style={{
          marginTop: "28px",
          paddingTop: "16px",
          borderTop: "2px solid var(--color-divider)"
        }}
      >
        <div
          className="login-demo-title"
          style={{
            fontSize: "var(--fs-caption)",
            letterSpacing: ".1em",
            textTransform: "uppercase",
            color: "var(--color-neutral-600)",
            marginBottom: "8px"
          }}
        >
          ロープレ用テストアカウント
        </div>
        <ul
          style={{
            listStyle: "none",
            margin: 0,
            padding: 0,
            display: "flex",
            flexDirection: "column",
            gap: "6px"
          }}
        >
          <li
            className="btn btn-secondary"
            style={{ justifyContent: "space-between", width: "100%", cursor: "default" }}
          >
            <span>消費者</span>
            <span
              style={{
                fontFamily: "ui-monospace,Menlo,monospace",
                fontSize: "var(--fs-caption)",
                fontWeight: 400,
                opacity: 0.6
              }}
            >
              consumer0001@example.com / Passw0rd!
            </span>
          </li>
          <li
            className="btn btn-secondary"
            style={{ justifyContent: "space-between", width: "100%", cursor: "default" }}
          >
            <span>店舗担当</span>
            <span
              style={{
                fontFamily: "ui-monospace,Menlo,monospace",
                fontSize: "var(--fs-caption)",
                fontWeight: 400,
                opacity: 0.6
              }}
            >
              restaurant0001@example.com / Passw0rd!
            </span>
          </li>
          <li
            className="btn btn-secondary"
            style={{ justifyContent: "space-between", width: "100%", cursor: "default" }}
          >
            <span>配達員</span>
            <span
              style={{
                fontFamily: "ui-monospace,Menlo,monospace",
                fontSize: "var(--fs-caption)",
                fontWeight: 400,
                opacity: 0.6
              }}
            >
              courier0001@example.com / Passw0rd!
            </span>
          </li>
        </ul>
      </div>
    </section>
  );
}
