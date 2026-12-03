import { Link } from "react-router-dom";

export function ForbiddenPage(): JSX.Element {
  return (
    <section aria-labelledby="forbidden-title" style={{ padding: "44px 22px" }}>
      <div className="mono" style={{ fontSize: "var(--fs-caption)", color: "var(--color-accent)" }}>
        403 · MSG-AUTH-003
      </div>
      <h2
        id="forbidden-title"
        style={{ fontSize: "var(--fs-display)", lineHeight: 1.05, marginTop: "var(--space-2)" }}
      >
        アクセスできません
      </h2>
      <hr className="hr" />
      <p style={{ fontSize: "var(--fs-body)", color: "var(--color-neutral-700)" }}>
        この画面は現在のロールでは利用できません。ロールに応じた画面へ戻ってください。
        未認証の場合はログイン画面へリダイレクトされます。
      </p>
      <Link className="btn btn-primary btn-block" to="/login?fromNav=1" style={{ padding: "11px 14px" }}>
        ログイン画面へ戻る
      </Link>
    </section>
  );
}
