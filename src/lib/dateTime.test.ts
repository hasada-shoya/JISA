import { describe, expect, it } from "vitest";
import { formatDateTimeInJst } from "./dateTime";

describe("formatDateTimeInJst", () => {
  it("should_treatDateTimeAsUtc_when_timeZoneIsMissing", () => {
    expect(formatDateTimeInJst("2026-08-17T02:53:45")).toBe("2026/8/17 11:53:45");
  });

  it("should_preserveInstant_when_utcSuffixIsPresent", () => {
    expect(formatDateTimeInJst("2026-08-17T02:53:45Z")).toBe("2026/8/17 11:53:45");
  });

  it("should_preserveInstant_when_offsetIsPresent", () => {
    expect(formatDateTimeInJst("2026-08-17T11:53:45+09:00")).toBe("2026/8/17 11:53:45");
  });
});
