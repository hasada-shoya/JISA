import { describe, expect, it } from "vitest";
import { hasProhibitedInput } from "./inputGuard";

describe("inputGuard", () => {
  it("UT-REQ-008-FE-001 should_returnFalse_when_inputIsAllowed", () => {
    expect(hasProhibitedInput("注文できる商品を教えてください。")).toBe(false);
  });

  it("UT-REQ-008-FE-002 should_returnTrue_when_containsMyNumber", () => {
    expect(hasProhibitedInput("マイナンバーは123456789012です")).toBe(true);
  });

  it("UT-REQ-008-FE-003 should_returnTrue_when_containsPasswordKeyword", () => {
    expect(hasProhibitedInput("password を入力します")).toBe(true);
  });

  it("UT-REQ-008-FE-004 should_returnFalse_when_containsUuidOrderId", () => {
    expect(hasProhibitedInput(
      "注文 31000000-0000-4000-8000-000000000001 の状況を教えてください"
    )).toBe(false);
  });

  it("UT-REQ-008-FE-005 should_stillRejectStandaloneTwelveDigits", () => {
    expect(hasProhibitedInput("個人番号は123456789012です")).toBe(true);
  });
});
