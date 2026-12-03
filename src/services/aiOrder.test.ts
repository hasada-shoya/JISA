import { afterEach, describe, expect, it, vi } from "vitest";
import {
  containsProhibitedInput,
  executeAiOrder,
  requestAiOrderCandidate,
  requestAiOrderMandate,
  requestMerchantDirectory,
  resolveAiOrderErrorMessage,
} from "./aiOrder";
import { apiClient } from "./apiClient";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("aiOrder", () => {
  it("UT-REQ-009-FE-001 should_detectProhibitedInput_when_passwordIncluded", () => {
    expect(containsProhibitedInput("password を含む入力です")).toBe(true);
  });

  it("UT-REQ-009-FE-002 should_notDetectProhibitedInput_when_safeText", () => {
    expect(containsProhibitedInput("ピザを2枚お願いします")).toBe(false);
  });

  it("UT-REQ-009-FE-003 should_returnDuplicateMessage_when_duplicateSubmissionError", () => {
    const message = resolveAiOrderErrorMessage(409, "DUPLICATE_SUBMISSION", "fallback");
    expect(message).toBe("送信中です。注文ボタンは 1 回だけ押してください。");
  });

  it("UT-REQ-009-FE-004 should_requestMandate_when_pageStarts", async () => {
    const fetchJson = vi.spyOn(apiClient, "fetchJson").mockResolvedValue({});

    await requestAiOrderMandate();

    expect(fetchJson).toHaveBeenCalledWith("/api/ai/order/mandate", { requiresAuth: true });
  });

  it("UT-REQ-009-FE-005 should_sendPromptAndMerchant_when_candidateRequested", async () => {
    const fetchJson = vi.spyOn(apiClient, "fetchJson").mockResolvedValue({});

    await requestAiOrderCandidate("ピザを2枚お願いします", "store-001");

    expect(fetchJson).toHaveBeenCalledWith("/api/ai/order/candidates", {
      method: "POST",
      body: JSON.stringify({ promptText: "ピザを2枚お願いします", merchantId: "store-001" }),
      requiresAuth: true
    });
  });

  it("UT-REQ-009-FE-006 should_sendOnlyApprovalAndCandidateId_when_executeRequested", async () => {
    const fetchJson = vi.spyOn(apiClient, "fetchJson").mockResolvedValue({});

    await executeAiOrder("cand-001");

    expect(fetchJson).toHaveBeenCalledWith("/api/ai/order/execute", {
      method: "POST",
      body: JSON.stringify({ candidateId: "cand-001", approved: true }),
      requiresAuth: true
    });
  });

  it("UT-REQ-009-FE-007 should_requestRestaurantDirectory_when_merchantNamesNeeded", async () => {
    const fetchJson = vi.spyOn(apiClient, "fetchJson").mockResolvedValue([]);

    await requestMerchantDirectory();

    expect(fetchJson).toHaveBeenCalledWith("/api/restaurants", { requiresAuth: true });
  });
});