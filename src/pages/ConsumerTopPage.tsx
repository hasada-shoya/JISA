import { type FormEvent, useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { ApiClientError, apiClient, ORDER_API_TIMEOUT_MS } from "../services/apiClient";

type StoreSummary = {
  storeId: string;
  storeName: string;
  address: string;
  isOpen: boolean;
  acceptingOrders: boolean;
};

// バックエンド /api/restaurants のレスポンス形式
type RestaurantSummary = {
  restaurantId: string;
  restaurantName: string;
  address: string;
  status: string;
  acceptingOrders: boolean;
};

const MSG_AUTH_003 = "セッションの有効期限が切れました。再度ログインしてください。";
const MSG_ORDER_011 = "店舗一覧の取得に失敗しました。時間をおいて再取得してください。";

export function ConsumerTopPage(): JSX.Element {
  const [stores, setStores] = useState<StoreSummary[]>([]);
  const [searchKeyword, setSearchKeyword] = useState("");
  const [appliedKeyword, setAppliedKeyword] = useState("");
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const navigate = useNavigate();

  const loadStores = useCallback(async (keyword: string): Promise<void> => {
    setLoading(true);
    setErrorMessage(null);
    const query = keyword === "" ? "" : `?keyword=${encodeURIComponent(keyword)}`;
    try {
      const data = await apiClient.fetchJson<RestaurantSummary[]>(
        `/api/restaurants${query}`,
        { method: "GET", requiresAuth: true, timeoutMs: ORDER_API_TIMEOUT_MS }
      );
      setStores(data.map((restaurant) => ({
        storeId: restaurant.restaurantId,
        storeName: restaurant.restaurantName,
        address: restaurant.address,
        isOpen: restaurant.status === "ACTIVE",
        acceptingOrders: restaurant.acceptingOrders,
      })));
    } catch (error: unknown) {
      if (error instanceof ApiClientError) {
        if (error.payload.messageId === "MSG-AUTH-003" || error.payload.status === 401) {
          setErrorMessage(MSG_AUTH_003);
          navigate("/login");
          return;
        }
        if (error.payload.messageId === "MSG-ORDER-011" || error.payload.status >= 500) {
          setErrorMessage(MSG_ORDER_011);
          return;
        }
        setErrorMessage(error.payload.message || MSG_ORDER_011);
        return;
      }
      setErrorMessage("通信エラーが発生しました。");
    } finally {
      setLoading(false);
    }
  }, [navigate]);

  useEffect(() => {
    void loadStores("");
  }, [loadStores]);

  const handleSearch = (event: FormEvent<HTMLFormElement>): void => {
    event.preventDefault();
    const normalizedKeyword = searchKeyword.trim();
    setAppliedKeyword(normalizedKeyword);
    void loadStores(normalizedKeyword);
  };

  const handleSelectStore = (storeId: string) => {
    navigate("/consumer/products", { state: { storeId } });
  };

  return (
    <section className="consumer-top-page" style={{ padding: "14px" }}>
      <h1
        style={{
          fontFamily: "var(--font-heading)",
          fontWeight: 800,
          fontSize: "var(--fs-title)",
          lineHeight: 1.1,
          margin: "2px 0 var(--space-4)",
        }}
      >
        SCR-002: 消費者トップ・店舗一覧画面
      </h1>
      {errorMessage && (
        <div className="banner banner-error" style={{ marginBottom: "var(--space-3)" }}>
          {errorMessage}
        </div>
      )}
      <form
        className="store-search-form"
        onSubmit={handleSearch}
        role="search"
        style={{ display: "flex", gap: "8px", alignItems: "flex-end" }}
      >
        <div className="field" style={{ flex: 1 }}>
          <label htmlFor="store-search-keyword">店舗を検索</label>
          <input
            className="input"
            id="store-search-keyword"
            type="search"
            value={searchKeyword}
            onChange={(event) => setSearchKeyword(event.target.value)}
            placeholder="店舗名・住所・商品名"
          />
        </div>
        <button
          className="btn btn-primary"
          type="submit"
          disabled={loading}
          style={{ minHeight: "36px", whiteSpace: "nowrap", flex: "none" }}
        >
          検索
        </button>
      </form>
      <hr className="hr" />
      {loading ? (
        <div style={{ display: "flex", flexDirection: "column", gap: "10px" }}>
          <div className="section-label" aria-live="polite">
            読み込み中...
          </div>
          {[0, 1, 2].map((index) => (
            <div key={index} className="skeleton" style={{ height: "86px" }} />
          ))}
        </div>
      ) : (
        <div>
          <h2
            style={{
              fontFamily: "var(--font-heading)",
              fontWeight: 800,
              fontSize: "var(--fs-strong)",
              margin: "0 0 var(--space-3)",
            }}
          >
            店舗一覧
          </h2>
          {stores.length === 0 ? (
            <div className="empty-state">
              <div className="empty-state-title">
                {appliedKeyword === ""
                  ? "利用可能な店舗がありません。"
                  : "検索条件に一致する店舗がありません。"}
              </div>
              <div className="empty-state-body">
                検索条件を変えて再度お試しください。
              </div>
            </div>
          ) : (
            <ul
              className="store-list"
              style={{
                listStyle: "none",
                margin: 0,
                padding: 0,
                display: "flex",
                flexDirection: "column",
              }}
            >
              {stores.map((store) => (
                <li
                  key={store.storeId}
                  style={{
                    background: "var(--color-surface)",
                    borderBottom: "1px solid var(--color-divider)",
                    padding: "12px",
                    display: "flex",
                    flexDirection: "column",
                    gap: "5px",
                  }}
                >
                  <div
                    style={{
                      display: "flex",
                      alignItems: "baseline",
                      gap: "8px",
                      width: "100%",
                    }}
                  >
                    <strong
                      style={{
                        fontFamily: "var(--font-heading)",
                        fontWeight: 800,
                        fontSize: "var(--fs-strong)",
                      }}
                    >
                      {store.storeName}
                    </strong>
                    <span
                      className={`tag ${store.isOpen ? "tag-accent" : "tag-outline"}`}
                      style={{ marginLeft: "auto", whiteSpace: "nowrap", flex: "none" }}
                    >
                      {store.isOpen ? "営業中" : "営業終了"}
                    </span>
                  </div>
                  <span style={{ fontSize: "var(--fs-caption)", color: "var(--color-neutral-700)" }}>
                    {store.address}
                  </span>
                  <button
                    className="btn btn-secondary"
                    onClick={() => handleSelectStore(store.storeId)}
                    disabled={!store.isOpen}
                    style={{ alignSelf: "flex-start", marginTop: "2px" }}
                  >
                    {store.isOpen ? "選択" : "営業終了"}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </section>
  );
}
