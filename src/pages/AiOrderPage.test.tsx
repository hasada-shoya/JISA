import { act, createElement } from "react";
import { createRoot, type Root } from "react-dom/client";
import { Simulate } from "react-dom/test-utils";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { AiOrderPage } from "./AiOrderPage";

const {
  navigateMock,
  requestAiOrderMandateMock,
  requestAiOrderCandidateMock,
  requestMerchantDirectoryMock,
  executeAiOrderMock,
  resolveErrorFromUnknownMock,
  isUnauthorizedErrorMock
} = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  requestAiOrderMandateMock: vi.fn(),
  requestAiOrderCandidateMock: vi.fn(),
  requestMerchantDirectoryMock: vi.fn(),
  executeAiOrderMock: vi.fn(),
  resolveErrorFromUnknownMock: vi.fn(),
  isUnauthorizedErrorMock: vi.fn()
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useNavigate: () => navigateMock
  };
});

vi.mock("../services/aiOrder", async () => {
  const actual = await vi.importActual<typeof import("../services/aiOrder")>("../services/aiOrder");
  return {
    ...actual,
    requestAiOrderMandate: requestAiOrderMandateMock,
    requestAiOrderCandidate: requestAiOrderCandidateMock,
    requestMerchantDirectory: requestMerchantDirectoryMock,
    executeAiOrder: executeAiOrderMock,
    resolveErrorFromUnknown: resolveErrorFromUnknownMock,
    isUnauthorizedError: isUnauthorizedErrorMock
  };
});

const mandate = {
  intent: {
    maxPerCart: 2000,
    allowedMerchants: ["store-001"],
    allowedCategories: ["pizza", "drink"],
    expiry: "2026-12-31T23:59:59+09:00",
    allowedActions: ["assemble_cart", "authorize_payment"]
  },
  wallet: { currency: "pt", balancePt: 3000, budgetPt: 2500 }
};

const candidate = {
  candidateId: "cand-001",
  merchantId: "store-001",
  totalPt: 1800,
  predictedDeliveryMinutes: 30,
  items: [{ itemId: "item-001", name: "ピザ", unitPrice: 900, quantity: 2, category: "pizza" }]
};

async function flushPromises(): Promise<void> {
  await act(async () => {
    await Promise.resolve();
  });
}

describe("AiOrderPage", () => {
  let container: HTMLDivElement | null = null;
  let root: Root | null = null;

  beforeEach(() => {
    navigateMock.mockReset();
    requestAiOrderMandateMock.mockReset();
    requestAiOrderCandidateMock.mockReset();
    requestMerchantDirectoryMock.mockReset();
    executeAiOrderMock.mockReset();
    resolveErrorFromUnknownMock.mockReset();
    isUnauthorizedErrorMock.mockReset();
    isUnauthorizedErrorMock.mockReturnValue(false);
    requestAiOrderMandateMock.mockResolvedValue(mandate);
    requestMerchantDirectoryMock.mockResolvedValue([
      { restaurantId: "store-001", restaurantName: "ピッツァ・ロッサ" }
    ]);
    resolveErrorFromUnknownMock.mockImplementation((_error: unknown, fallbackMessage: string) => fallbackMessage);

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

  it("UT-REQ-009-FE-PAGE-001 should_clearCandidateAndShowRetryMessage_when_retryInputSelected", async () => {
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });

    expect(container?.querySelector("#deliveryAddress")).toBeNull();
    expect(container?.querySelector("#contactPhone")).toBeNull();
    expect(container?.querySelector("#pickupMethod")).toBeNull();
    expect(container?.querySelector("#paymentMethod")).toBeNull();
    await flushPromises();
    expect(container?.textContent).toContain("残高3000 pt");

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(container?.textContent).toContain("候補ID: cand-001");

    const retryButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "やり直す"
    ) as HTMLButtonElement;

    await act(async () => {
      retryButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });

    expect(container?.textContent).not.toContain("候補ID: cand-001");
    expect(container?.textContent).toContain("候補を破棄しました。自然文を再入力してください。");
  });

  it("UT-REQ-009-FE-PAGE-002 should_submitOnlyOnce_when_submitClickedTwiceQuickly", async () => {
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);

    let resolveSubmit: ((value: { status: "EXECUTED"; orderId: string; chargedPt: number; walletAfter: number; rejectReason: null }) => void) | undefined;
    executeAiOrderMock.mockImplementationOnce(
      () =>
        new Promise<{ status: "EXECUTED"; orderId: string; chargedPt: number; walletAfter: number; rejectReason: null }>((resolve) => {
          resolveSubmit = resolve;
        })
    );

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    const approveButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "承認する"
    ) as HTMLButtonElement;

    await act(async () => {
      approveButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    const finalConfirmPanel = container?.querySelector(".ai-order-final-confirm") as HTMLDivElement;
    expect(finalConfirmPanel).toBeTruthy();

    const submitButton = Array.from(finalConfirmPanel.querySelectorAll("button")).find(
      (button) => button.textContent === "この内容で注文する"
    ) as HTMLButtonElement;
    expect(submitButton).toBeTruthy();

    await act(async () => {
      submitButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
      submitButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });

    expect(executeAiOrderMock).toHaveBeenCalledTimes(1);

    resolveSubmit?.({ status: "EXECUTED", orderId: "order-001", chargedPt: 1800, walletAfter: 1200, rejectReason: null });
    await flushPromises();

    expect(container?.textContent).toContain("注文ID: order-001");
    expect(container?.textContent).toContain("決済pt: 1800");
    expect(container?.textContent).toContain("決済後残高: 1200 pt");
    expect(navigateMock).not.toHaveBeenCalled();
  });

  it("UT-REQ-009-FE-PAGE-003 should_notCallCandidateApi_when_promptIsBlankAfterTrim", async () => {
    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      promptTextArea.value = "   ";
      Simulate.change(promptTextArea);
    });

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(requestAiOrderCandidateMock).not.toHaveBeenCalled();
    expect(container?.textContent).toContain("自然文を入力してから候補を作成してください。");
  });

  it("UT-REQ-009-FE-PAGE-004 should_notSubmitOrder_when_finalConfirmationNotCompleted", async () => {
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;

    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });

    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    const submitButtonBeforeFinalConfirm = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "この内容で注文する"
    );
    expect(submitButtonBeforeFinalConfirm).toBeUndefined();

    expect(executeAiOrderMock).not.toHaveBeenCalled();
  });

  it("UT-REQ-009-FE-PAGE-005 should_showRejectReason_when_executeRejected", async () => {
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);
    executeAiOrderMock.mockResolvedValueOnce({
      status: "REJECTED",
      orderId: null,
      chargedPt: null,
      walletAfter: null,
      rejectReason: "BUDGET_EXCEEDED"
    });

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });
    await flushPromises();

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    const approveButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "承認する"
    ) as HTMLButtonElement;
    await act(async () => {
      approveButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    const executeButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "この内容で注文する"
    ) as HTMLButtonElement;
    await act(async () => {
      executeButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(container?.textContent).toContain("拒否理由: BUDGET_EXCEEDED");
  });

  it("UT-REQ-009-FE-PAGE-006 should_navigateToLogin_when_mandateUnauthorized", async () => {
    const unauthorizedError = new Error("unauthorized");
    requestAiOrderMandateMock.mockRejectedValueOnce(unauthorizedError);
    isUnauthorizedErrorMock.mockImplementation((error: unknown) => error === unauthorizedError);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });
    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login", { replace: true });
  });

  it("UT-REQ-009-FE-PAGE-007 should_navigateToLogin_when_candidatesUnauthorized", async () => {
    const unauthorizedError = new Error("unauthorized");
    requestAiOrderCandidateMock.mockRejectedValueOnce(unauthorizedError);
    isUnauthorizedErrorMock.mockImplementation((error: unknown) => error === unauthorizedError);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });
    await flushPromises();

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login", { replace: true });
  });

  it("UT-REQ-009-FE-PAGE-008 should_navigateToLogin_when_executeUnauthorized", async () => {
    const unauthorizedError = new Error("unauthorized");
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);
    executeAiOrderMock.mockRejectedValueOnce(unauthorizedError);
    isUnauthorizedErrorMock.mockImplementation((error: unknown) => error === unauthorizedError);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });
    await flushPromises();

    const promptTextArea = container?.querySelector("#promptText") as HTMLTextAreaElement;
    const form = container?.querySelector("form") as HTMLFormElement;
    await act(async () => {
      promptTextArea.value = "ピザを2枚お願いします";
      Simulate.change(promptTextArea);
    });
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flushPromises();

    const approveButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "承認する"
    ) as HTMLButtonElement;
    await act(async () => {
      approveButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    const executeButton = Array.from(container?.querySelectorAll("button") ?? []).find(
      (button) => button.textContent === "この内容で注文する"
    ) as HTMLButtonElement;
    await act(async () => {
      executeButton.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    await flushPromises();

    expect(navigateMock).toHaveBeenCalledWith("/login", { replace: true });
  });

  it("UT-REQ-009-FE-PAGE-009 should_showRestaurantNameAndId_when_directoryLoaded", async () => {
    requestAiOrderCandidateMock.mockResolvedValueOnce(candidate);

    await act(async () => {
      root?.render(createElement(AiOrderPage));
    });
    await flushPromises();

    expect(container?.querySelector("#merchantId")?.textContent).toContain(
      "ピッツァ・ロッサ（store-001）"
    );
    expect(container?.textContent).toContain("注文先店舗: ピッツァ・ロッサ（store-001）");
  });
});
