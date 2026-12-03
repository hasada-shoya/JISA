import { useEffect, useState } from "react";
import { useNavigate, useLocation } from "react-router-dom";
import { ApiClientError, apiClient, ORDER_API_TIMEOUT_MS } from "../services/apiClient";

type ProductListLocationState = {
  storeId?: string;
};

type StoreItem = {
  itemId: string;
  itemName: string;
  itemDescription?: string;
  unitPrice: number;
  stockQuantity: number;
  isAvailable: boolean;
  imageUrl?: string;
};

// バックエンド /api/restaurants/{id}/products のレスポンス形式
type ProductSummary = {
  productId: string;
  productName: string;
  unitPrice: number;
  stockQuantity: number;
  availableFlag: boolean;
  imageUrl?: string;
};

type CartItem = {
  itemId: string;
  itemName: string;
  unitPrice: number;
  quantity: number;
};

const DEFAULT_PRODUCT_IMAGE_BASE_PATH = "/products";

function buildDefaultProductImageUrl(productId: string): string {
  return `${DEFAULT_PRODUCT_IMAGE_BASE_PATH}/${encodeURIComponent(productId)}.svg`;
}

const MSG_ORDER_014 = "商品を 1 つ以上選択してください。";
const MSG_ORDER_STOCK_LIMIT = "在庫数を超える数量はカートに追加できません。";
const MSG_AUTH_003 = "セッションの有効期限が切れました。再度ログインしてください。";
const MSG_ORDER_008 = "商品一覧の取得に失敗しました。時間をおいて再取得してください。";

export function ProductListPage(): JSX.Element {
  const location = useLocation();
  const navigate = useNavigate();
  const state = location.state as ProductListLocationState | null;
  const storeId = typeof state?.storeId === "string" ? state.storeId : null;

  const [items, setItems] = useState<StoreItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [cart, setCart] = useState<Map<string, CartItem>>(new Map());
  const [fallbackImageItemIds, setFallbackImageItemIds] = useState<Set<string>>(new Set());
  const [failedImageItemIds, setFailedImageItemIds] = useState<Set<string>>(new Set());

  useEffect(() => {
    if (!storeId) {
      navigate("/consumer/top");
      return;
    }

    const fetchItems = async () => {
      try {
        const data = await apiClient.fetchJson<ProductSummary[]>(
          `/api/restaurants/${storeId}/products`,
          { method: "GET", requiresAuth: true, timeoutMs: ORDER_API_TIMEOUT_MS }
        );
        // バックエンドのフィールド名をフロントエンドの StoreItem にマッピング
        setItems(data.map((p) => ({
          itemId: p.productId,
          itemName: p.productName,
          unitPrice: Number(p.unitPrice),
          stockQuantity: Number(p.stockQuantity),
          isAvailable: p.availableFlag,
          imageUrl: p.imageUrl,
        })));
      } catch (error: unknown) {
        if (error instanceof ApiClientError) {
          if (error.payload.messageId === "MSG-AUTH-003" || error.payload.status === 401) {
            setErrorMessage(MSG_AUTH_003);
            navigate("/login");
            return;
          }
          if (error.payload.messageId === "MSG-ORDER-008") {
            setErrorMessage(MSG_ORDER_008);
            return;
          }
          if (error.payload.status >= 500) {
            setErrorMessage(MSG_ORDER_008);
            return;
          }
          setErrorMessage(error.payload.message || MSG_ORDER_008);
          return;
        }
        setErrorMessage("通信エラーが発生しました。");
      } finally {
        setLoading(false);
      }
    };

    fetchItems();
  }, [storeId, navigate]);

  const handleAddToCart = async (item: StoreItem): Promise<void> => {
    if (!item.isAvailable) {
      return;
    }

    setCart((currentCart) => {
      const newCart = new Map(currentCart);
      const cartItem = newCart.get(item.itemId);
      if (Number.isInteger(item.stockQuantity) && (cartItem?.quantity ?? 0) >= item.stockQuantity) {
        setErrorMessage(MSG_ORDER_STOCK_LIMIT);
        return currentCart;
      }
      newCart.set(item.itemId, cartItem == null
        ? {
            itemId: item.itemId,
            itemName: item.itemName,
            unitPrice: item.unitPrice,
            quantity: 1,
          }
        : {
            ...cartItem,
            quantity: cartItem.quantity + 1,
          });
      return newCart;
    });
  };

  const handleRemoveFromCart = (itemId: string) => {
    const newCart = new Map(cart);
    newCart.delete(itemId);
    setCart(newCart);
  };

  const handleChangeQuantity = (itemId: string, quantity: number) => {
    const newCart = new Map(cart);
    if (!Number.isInteger(quantity) || quantity < 0) {
      newCart.delete(itemId);
      setErrorMessage(MSG_ORDER_014);
    } else {
      const cartItem = newCart.get(itemId);
      const item = items.find((candidate) => candidate.itemId === itemId);
      if (item && Number.isInteger(item.stockQuantity) && quantity > item.stockQuantity) {
        setErrorMessage(MSG_ORDER_STOCK_LIMIT);
        return;
      }
      if (quantity === 0) {
        newCart.delete(itemId);
      } else if (cartItem) {
        newCart.set(itemId, {
          ...cartItem,
          quantity,
        });
      }
    }
    setCart(newCart);
  };

  const handleProceedToConfirm = () => {
    const cartItems = Array.from(cart.values());
  
    const hasOrderItem =
      cartItems.some((item) => item.quantity > 0);
  
    if (!hasOrderItem) {
      setErrorMessage(MSG_ORDER_014);
      return;
    }
  
    navigate("/consumer/confirm", {
      state: {
        storeId,
        items: cartItems.filter(
          (item) => item.quantity > 0
        ),
      },
    });
  };

  const handleImageError = (itemId: string) => {
    const hasApiImage = items.some((item) => item.itemId === itemId && Boolean(item.imageUrl));
    if (hasApiImage && !fallbackImageItemIds.has(itemId)) {
      setFallbackImageItemIds((prev) => {
        const next = new Set(prev);
        next.add(itemId);
        return next;
      });
      return;
    }

    setFailedImageItemIds((prev) => {
      if (prev.has(itemId)) {
        return prev;
      }
      const next = new Set(prev);
      next.add(itemId);
      return next;
    });
  };

  const resolveDisplayImageUrl = (item: StoreItem): string => {
    const defaultImageUrl = buildDefaultProductImageUrl(item.itemId);
    if (item.imageUrl && !fallbackImageItemIds.has(item.itemId)) {
      return item.imageUrl;
    }
    return defaultImageUrl;
  };

  const cartItems = Array.from(cart.values());
  const cartCount = cartItems.reduce((sum, ci) => sum + ci.quantity, 0);
  const cartTotal = cartItems.reduce((sum, ci) => sum + ci.unitPrice * ci.quantity, 0);
  const yen = (value: number) => `¥${value.toLocaleString("ja-JP")}`;

  return (
    <section className="product-list-page">
      <div style={{ padding: "14px 14px 0" }}>
        <div
          style={{
            fontFamily: "var(--font-heading)",
            fontWeight: 800,
            fontSize: "var(--fs-title)",
            lineHeight: 1.1,
          }}
        >
          商品一覧
        </div>
        <hr className="hr" />

        {errorMessage && (
          <div
            className="banner banner-error error-message"
            style={{ marginBottom: "var(--space-3)" }}
          >
            {errorMessage}
          </div>
        )}

        {loading ? (
          <div style={{ display: "flex", flexDirection: "column", gap: "10px" }}>
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="skeleton" style={{ height: "70px" }} />
            ))}
          </div>
        ) : items.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-title">提供可能な商品がありません</div>
            <div className="empty-state-body">商品がありません。</div>
          </div>
        ) : (
          <ul
            className="product-list"
            style={{
              listStyle: "none",
              margin: 0,
              padding: 0,
              display: "flex",
              flexDirection: "column",
            }}
          >
            {items.map((item) => {
              const atStockLimit =
                Number.isInteger(item.stockQuantity) &&
                (cart.get(item.itemId)?.quantity ?? 0) >= item.stockQuantity;
              return (
                <li
                  key={item.itemId}
                  style={{
                    display: "flex",
                    gap: "12px",
                    alignItems: "center",
                    padding: "12px 0",
                    borderBottom: "1px solid var(--color-divider)",
                  }}
                >
                  <div
                    className="product-media"
                    style={{
                      width: "56px",
                      height: "56px",
                      flex: "none",
                      background: "var(--color-neutral-300)",
                      display: "grid",
                      placeItems: "center",
                      overflow: "hidden",
                    }}
                  >
                    {!failedImageItemIds.has(item.itemId) ? (
                      <img
                        src={resolveDisplayImageUrl(item)}
                        alt={`${item.itemName}の画像`}
                        loading="lazy"
                        onError={() => handleImageError(item.itemId)}
                        style={{ width: "100%", height: "100%", objectFit: "cover" }}
                      />
                    ) : (
                      <div
                        className="product-image-fallback"
                        aria-label="画像なし"
                        style={{
                          fontSize: "var(--fs-caption)",
                          letterSpacing: ".1em",
                          color: "var(--color-neutral-700)",
                        }}
                      >
                        NO IMAGE
                      </div>
                    )}
                  </div>
                  <div className="product-info" style={{ flex: 1, minWidth: 0 }}>
                    <strong
                      style={{
                        display: "block",
                        fontFamily: "var(--font-heading)",
                        fontWeight: 800,
                        fontSize: "var(--fs-strong)",
                      }}
                    >
                      {item.itemName}
                    </strong>
                    {item.itemDescription && (
                      <p
                        className="text-muted"
                        style={{ fontSize: "var(--fs-caption)", margin: "2px 0 0" }}
                      >
                        {item.itemDescription}
                      </p>
                    )}
                    <p style={{ fontSize: "var(--fs-body)", margin: "2px 0 0" }}>
                      {yen(item.unitPrice)}
                    </p>
                    <span
                      style={{ fontSize: "var(--fs-caption)", color: "var(--color-neutral-600)" }}
                    >
                      {item.isAvailable ? "在庫あり" : "在庫なし"}
                    </span>
                  </div>
                  {item.isAvailable && (
                    <button
                      className="btn btn-secondary"
                      style={{ flex: "none" }}
                      onClick={() => handleAddToCart(item)}
                      disabled={atStockLimit}
                    >
                      {atStockLimit ? "在庫上限" : "カートに追加"}
                    </button>
                  )}
                </li>
              );
            })}
          </ul>
        )}
      </div>

      {cart.size > 0 && (
        <div
          className="cart-summary"
          style={{
            position: "sticky",
            bottom: 0,
            padding: "12px 14px 16px",
            background: "var(--color-bg)",
            borderTop: "2px solid var(--color-divider)",
          }}
        >
          <h3
            style={{
              fontFamily: "var(--font-heading)",
              fontWeight: 800,
              fontSize: "var(--fs-strong)",
              margin: "0 0 8px",
            }}
          >
            カート内容
          </h3>
          <ul
            style={{
              listStyle: "none",
              margin: 0,
              padding: 0,
              display: "flex",
              flexDirection: "column",
              gap: "8px",
            }}
          >
            {cartItems.map((cartItem) => (
              <li
                key={cartItem.itemId}
                style={{
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: "12px",
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <strong
                    style={{
                      fontFamily: "var(--font-heading)",
                      fontWeight: 800,
                      fontSize: "var(--fs-body)",
                    }}
                  >
                    {cartItem.itemName}
                  </strong>
                  <p
                    className="text-muted"
                    style={{ fontSize: "var(--fs-caption)", margin: "2px 0 0" }}
                  >
                    単価: {yen(cartItem.unitPrice)} × {cartItem.quantity} ={" "}
                    {yen(cartItem.unitPrice * cartItem.quantity)}
                  </p>
                </div>
                <div
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: "8px",
                    flex: "none",
                  }}
                >
                  <input
                    className="input"
                    type="number"
                    min="0"
                    max={Number.isInteger(items.find((item) => item.itemId === cartItem.itemId)?.stockQuantity)
                      ? items.find((item) => item.itemId === cartItem.itemId)?.stockQuantity
                      : undefined}
                    value={cartItem.quantity}
                    onChange={(e) =>
                      handleChangeQuantity(
                        cartItem.itemId,
                        parseInt(e.target.value, 10)
                      )
                    }
                    style={{ width: "64px" }}
                  />
                  <button
                    className="btn btn-secondary"
                    onClick={() => handleRemoveFromCart(cartItem.itemId)}
                  >
                    削除
                  </button>
                </div>
              </li>
            ))}
          </ul>

          <div
            style={{
              display: "flex",
              alignItems: "baseline",
              justifyContent: "space-between",
              margin: "12px 0 8px",
            }}
          >
            <span style={{ fontSize: "var(--fs-caption)", color: "var(--color-neutral-700)" }}>
              {cartCount > 0 ? `${cartCount}点を選択中` : "商品を1点以上選択"}
            </span>
            <span
              style={{
                fontFamily: "var(--font-heading)",
                fontWeight: 800,
                fontSize: "var(--fs-title)",
              }}
            >
              {yen(cartTotal)}
            </span>
          </div>

          <button
            className="btn btn-primary btn-block"
            style={{ padding: "11px 14px", margin: 0, justifyContent: "center", textAlign: "center" }}
            onClick={handleProceedToConfirm}
          >
            注文確認画面へ
          </button>
        </div>
      )}
    </section>
  );
}
