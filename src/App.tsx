import { Link, Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { AiInquiryPage } from "./pages/AiInquiryPage";
import { ConsumerTopPage } from "./pages/ConsumerTopPage";
import { CourierOrdersPage } from "./pages/CourierOrdersPage";
import { ForbiddenPage } from "./pages/ForbiddenPage";
import { LoginPage } from "./pages/LoginPage";
import { OrderCompletePage } from "./pages/OrderCompletePage";
import { OrderConfirmPage } from "./pages/OrderConfirmPage";
import { OrderStatusPage } from "./pages/OrderStatusPage";
import { ProductListPage } from "./pages/ProductListPage";
import { RestaurantOrdersPage } from "./pages/RestaurantOrdersPage";
import { canAccessPath, clearAuthSession, loadAuthSession, type UserRole } from "./services/authSession";

type NavItem = {
  to: string;
  label: string;
  isPublic?: boolean;
};

const navItems: readonly NavItem[] = [
  { to: "/login?fromNav=1", label: "ログイン", isPublic: true },
  { to: "/consumer/top", label: "店舗を探す" },
  { to: "/consumer/products", label: "商品一覧" },
  { to: "/consumer/status", label: "注文状況" },
  { to: "/restaurant/orders", label: "店舗の注文管理" },
  { to: "/courier/orders", label: "配達依頼" },
  { to: "/ai/inquiry", label: "AI問合せ" }
];

const ROLE_LABELS: Readonly<Record<UserRole, string>> = {
  consumer: "消費者",
  restaurant: "店舗担当者",
  courier: "配達員"
};

function ProtectedRoute(props: { allowedRoles: readonly UserRole[]; element: JSX.Element }): JSX.Element {
  const session = loadAuthSession();

  if (session == null) {
    return <Navigate to="/login" replace />;
  }

  if (!props.allowedRoles.includes(session.role)) {
    return <Navigate to="/forbidden" replace />;
  }

  return props.element;
}

function FallbackRoute(): JSX.Element {
  const session = loadAuthSession();
  if (session == null) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to="/forbidden" replace />;
}

function frameClassForPath(pathname: string): "is-mobile" | "is-desktop" {
  // 飲食店・配達者はデスクトップ枠、それ以外（消費者・AI・ログイン・権限エラー）はモバイル枠
  if (pathname.startsWith("/restaurant") || pathname.startsWith("/courier")) {
    return "is-desktop";
  }
  return "is-mobile";
}

export function App(): JSX.Element {
  // Router のロケーション変更を購読し、ログイン直後などのセッション変化でナビゲーションを再描画させる
  const location = useLocation();
  const frameClass = frameClassForPath(location.pathname);
  const navigate = useNavigate();
  const session = loadAuthSession();
  const visibleNavItems = session == null
    ? navItems.filter((item) => item.isPublic === true)
    : navItems.filter((item) => item.isPublic !== true && canAccessPath(session.role, item.to));

  const handleLogout = (): void => {
    clearAuthSession();
    navigate("/login", { replace: true });
  };

  return (
    <div className={`app-shell ${frameClass}`}>
      <header>
        <h1>JISA EATs</h1>
        {session != null && (
          <div className="identity-banner" aria-label="ログイン情報">
            <span className="identity-role">{ROLE_LABELS[session.role]}</span>
            {session.role === "restaurant" && session.restaurantName != null && (
              <strong>{session.restaurantName}</strong>
            )}
            <span>{session.email ?? "メールアドレス未取得"}</span>
            <button type="button" className="btn btn-secondary" onClick={handleLogout}>ログアウト</button>
          </div>
        )}
      </header>
      <nav className="nav-grid">
        {visibleNavItems.map((item) => (
          <Link key={item.to} to={item.to}>
            {item.label}
          </Link>
        ))}
      </nav>

      <main>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/forbidden" element={<ForbiddenPage />} />
          <Route
            path="/consumer/top"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<ConsumerTopPage />} />}
          />
          <Route
            path="/consumer/products"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<ProductListPage />} />}
          />
          <Route
            path="/consumer/confirm"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<OrderConfirmPage />} />}
          />
          <Route
            path="/consumer/complete"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<OrderCompletePage />} />}
          />
          <Route
            path="/consumer/status"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<OrderStatusPage />} />}
          />
          <Route
            path="/restaurant/orders"
            element={<ProtectedRoute allowedRoles={["restaurant"]} element={<RestaurantOrdersPage />} />}
          />
          <Route
            path="/courier/orders"
            element={<ProtectedRoute allowedRoles={["courier"]} element={<CourierOrdersPage />} />}
          />
          <Route
            path="/ai/inquiry"
            element={<ProtectedRoute allowedRoles={["consumer"]} element={<AiInquiryPage />} />}
          />
          <Route path="*" element={<FallbackRoute />} />
        </Routes>
      </main>
    </div>
  );
}
