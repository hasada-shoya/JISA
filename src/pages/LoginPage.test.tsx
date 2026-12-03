import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { Simulate } from "react-dom/test-utils";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { AuthSession } from "../services/authSession";
import { LoginPage } from "./LoginPage";

const {
  navigateMock,
  useLocationMock,
  loginMock,
  toMessageIdMock,
  loadAuthSessionMock,
  popSessionExpiredFlagMock,
  saveAuthSessionMock
} = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  useLocationMock: vi.fn(),
  loginMock: vi.fn<(request: { loginId: string; password: string }) => Promise<AuthSession>>(),
  toMessageIdMock: vi.fn<(error: unknown) => string>(),
  loadAuthSessionMock: vi.fn<() => AuthSession | null>(),
  popSessionExpiredFlagMock: vi.fn<() => boolean>(),
  saveAuthSessionMock: vi.fn<(session: AuthSession) => void>()
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock,
    useLocation: () => useLocationMock()
  };
});

vi.mock("../services/authApi", () => ({
  login: loginMock,
  toMessageId: toMessageIdMock
}));

vi.mock("../services/authSession", () => ({
  loadAuthSession: loadAuthSessionMock,
  popSessionExpiredFlag: popSessionExpiredFlagMock,
  saveAuthSession: saveAuthSessionMock,
  roleToPath: (role: string) => {
    if (role === "consumer") {
      return "/consumer/top";
    }
    if (role === "restaurant") {
      return "/restaurant/orders";
    }
    if (role === "courier") {
      return "/courier/orders";
    }
    return "/login";
  }
}));

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

describe("LoginPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    useLocationMock.mockReset();
    loginMock.mockReset();
    toMessageIdMock.mockReset();
    loadAuthSessionMock.mockReset();
    popSessionExpiredFlagMock.mockReset();
    saveAuthSessionMock.mockReset();

    loadAuthSessionMock.mockReturnValue(null);
    popSessionExpiredFlagMock.mockReturnValue(false);
    useLocationMock.mockReturnValue({ search: "" });

    container = document.createElement("div");
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    root?.unmount();
    container?.remove();
    root = null;
    container = null;
    vi.restoreAllMocks();
  });

  it("UT-REQ-001-FE-007 should_showMsgAuth001_when_requiredInputsAreBlank", async () => {
    await act(async () => {
      root?.render(createElement(LoginPage));
    });

    const form = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(container?.textContent).toContain(
      "メールアドレスまたはユーザー ID とパスワードを入力してください。"
    );
    expect(loginMock).not.toHaveBeenCalled();
  });

  it("UT-REQ-001-FE-016 should_showCurrentCognitoDemoAccounts", async () => {
    await act(async () => {
      root?.render(createElement(LoginPage));
    });

    expect(container?.textContent).toContain("consumer0001@example.com / Passw0rd!");
    expect(container?.textContent).toContain("restaurant0001@example.com / Passw0rd!");
    expect(container?.textContent).toContain("courier0001@example.com / Passw0rd!");
    expect(container?.textContent).not.toContain("consumer01@example.com / Passw0rd!");
  });

  it.each([
    ["consumer", "/consumer/top"],
    ["restaurant", "/restaurant/orders"],
    ["courier", "/courier/orders"]
  ])(
    "UT-REQ-001-FE-008 should_navigateByRole_when_loginSucceeds role=%s",
    async (role, expectedPath) => {
      await act(async () => {
        root?.render(createElement(LoginPage));
      });

      const loginIdInput = container?.querySelector("#loginId") as HTMLInputElement;
      const passwordInput = container?.querySelector("#password") as HTMLInputElement;
      const form = container?.querySelector("form") as HTMLFormElement;

      await act(async () => {
        loginIdInput.value = "user-001";
        Simulate.change(loginIdInput);
        passwordInput.value = "pass-001";
        Simulate.change(passwordInput);
      });

      loginMock.mockResolvedValueOnce({
        userId: "U-001",
        role: role as AuthSession["role"]
      });

      await act(async () => {
        form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
      });
      await flushPromises();

      expect(saveAuthSessionMock).toHaveBeenCalledTimes(1);
      expect(navigateMock).toHaveBeenCalledWith(expectedPath, { replace: true });
    }
  );

  it("UT-REQ-001-FE-009 should_showApiErrorMessage_when_loginFails", async () => {
    await act(async () => {
      root?.render(createElement(LoginPage));
    });

    const loginIdInput = container?.querySelector("#loginId") as HTMLInputElement;
    const passwordInput = container?.querySelector("#password") as HTMLInputElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      loginIdInput.value = "user-001";
      Simulate.change(loginIdInput);
      passwordInput.value = "bad-pass";
      Simulate.change(passwordInput);
    });

    loginMock.mockRejectedValueOnce(new Error("unauthorized"));
    toMessageIdMock.mockReturnValue("MSG-AUTH-002");

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(container?.textContent).toContain(
      "認証情報が一致しません。入力内容を確認して再度ログインしてください。"
    );
  });

  it("UT-REQ-001-FE-010 should_showMsgAuth003_when_sessionExpiredFlagExists", async () => {
    popSessionExpiredFlagMock.mockReturnValue(true);

    await act(async () => {
      root?.render(createElement(LoginPage));
    });

    expect(container?.textContent).toContain(
      "セッションの有効期限が切れました。再度ログインしてください。"
    );
  });

  it.each([
    ["UT-REQ-001-FE-011", "consumer", "/consumer/top"],
    ["UT-REQ-001-FE-013", "restaurant", "/restaurant/orders"],
    ["UT-REQ-001-FE-014", "courier", "/courier/orders"]
  ])(
    "%s should_redirectByRole_when_accessLoginWhileAlreadyAuthenticated role=%s",
    async (_caseId, role, expectedPath) => {
      loadAuthSessionMock.mockReturnValue({
        userId: "U-001",
        role: role as AuthSession["role"]
      });

      await act(async () => {
        root?.render(createElement(LoginPage));
      });

      expect(navigateMock).toHaveBeenCalledWith(expectedPath, { replace: true });
      expect(loginMock).not.toHaveBeenCalled();
    }
  );

  it("UT-REQ-001-FE-015 should_showLoginForm_when_fromNavFlagIsPresentEvenIfAuthenticated", async () => {
    loadAuthSessionMock.mockReturnValue({
      userId: "U-001",
      role: "consumer"
    });
    useLocationMock.mockReturnValue({ search: "?fromNav=1" });

    await act(async () => {
      root?.render(createElement(LoginPage));
    });

    expect(navigateMock).not.toHaveBeenCalled();
    expect(container?.textContent).toContain("ログイン情報を入力してください。");
  });
});
