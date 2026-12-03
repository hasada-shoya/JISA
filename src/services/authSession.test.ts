import { beforeEach, describe, expect, it } from "vitest";
import { loadAiInquirySession, saveAiInquirySession } from "./aiInquirySession";
import {
  canAccessPath,
  clearAuthSession,
  clearIdToken,
  getAuthenticatedConsumerId,
  getAuthenticatedRestaurantId,
  getIdToken,
  loadAuthSession,
  popSessionExpiredFlag,
  roleToPath,
  saveAuthSession,
  setSessionExpiredFlag,
  storeIdToken
} from "./authSession";

describe("authSession", () => {
  beforeEach(() => {
    clearAuthSession();
    sessionStorage.clear();
  });

  it("UT-REQ-001-FE-001 should_returnConsumerPath_when_roleConsumer", () => {
    expect(roleToPath("consumer")).toBe("/consumer/top");
  });

  it("UT-REQ-001-FE-016 should_allowOnlyConsumerScreens_when_roleConsumer", () => {
    expect(canAccessPath("consumer", "/consumer/top")).toBe(true);
    expect(canAccessPath("consumer", "/ai/inquiry")).toBe(true);
    expect(canAccessPath("consumer", "/restaurant/orders")).toBe(false);
  });

  it("UT-REQ-001-FE-017 should_allowOnlyRestaurantScreen_when_roleRestaurant", () => {
    expect(canAccessPath("restaurant", "/restaurant/orders")).toBe(true);
    expect(canAccessPath("restaurant", "/courier/orders")).toBe(false);
    expect(canAccessPath("restaurant", "/consumer/top")).toBe(false);
  });

  it("UT-REQ-001-FE-018 should_allowOnlyCourierScreen_when_roleCourier", () => {
    expect(canAccessPath("courier", "/courier/orders")).toBe(true);
    expect(canAccessPath("courier", "/consumer/status")).toBe(false);
    expect(canAccessPath("courier", "/ai/order")).toBe(false);
  });

  it("UT-REQ-001-FE-002 should_saveAndLoadSession_when_sessionIsValid", () => {
    saveAuthSession({
      userId: "U-001",
      role: "restaurant",
      restaurantId: "rest-001"
    });

    const loaded = loadAuthSession();

    expect(loaded).not.toBeNull();
    expect(loaded?.role).toBe("restaurant");
  });

  it("UT-REQ-001-FE-002A should_returnRestaurantId_when_restaurantSessionExists", () => {
    saveAuthSession({
      userId: "U-001",
      role: "restaurant",
      restaurantId: "rest-001"
    });

    expect(getAuthenticatedRestaurantId()).toBe("rest-001");
  });

  it("UT-REQ-001-FE-002B should_returnNull_when_restaurantIdMissingForRestaurant", () => {
    saveAuthSession({
      userId: "sub-restaurant-001",
      role: "restaurant"
    });

    expect(getAuthenticatedRestaurantId()).toBeNull();
  });

  it("UT-REQ-001-FE-003 should_popSessionExpiredFlagOnlyOnce_when_flagSet", () => {
    setSessionExpiredFlag();

    expect(popSessionExpiredFlag()).toBe(true);
    expect(popSessionExpiredFlag()).toBe(false);
  });

  it("UT-REQ-001-FE-004 should_clearSession_when_clearAuthSessionCalled", () => {
    saveAuthSession({
      userId: "U-001",
      role: "courier"
    });

    clearAuthSession();

    expect(loadAuthSession()).toBeNull();
  });

  it("UT-REQ-004-FE-001 should_returnConsumerUserId_when_consumerSessionExists", () => {
    saveAuthSession({
      userId: "consumer-001",
      role: "consumer"
    });

    expect(getAuthenticatedConsumerId()).toBe("consumer-001");
  });

  it("UT-REQ-004-FE-002 should_returnNull_when_nonConsumerSessionExists", () => {
    saveAuthSession({
      userId: "staff-001",
      role: "restaurant"
    });

    expect(getAuthenticatedConsumerId()).toBeNull();
  });

  it("UT-REQ-004-FE-003 should_returnNull_when_sessionDoesNotExist", () => {
    expect(getAuthenticatedConsumerId()).toBeNull();
  });

  it("UT-REQ-001-FE-031 should_storeAndGetIdToken_when_storeIdTokenCalled", () => {
    storeIdToken("eyJhbGciOiJSUzI1NiJ9.test.sig");
    expect(getIdToken()).toBe("eyJhbGciOiJSUzI1NiJ9.test.sig");
  });

  it("UT-REQ-001-FE-032 should_clearIdToken_when_clearIdTokenCalled", () => {
    storeIdToken("some-token");
    clearIdToken();
    expect(getIdToken()).toBeNull();
  });

  it("UT-REQ-001-FE-033 should_clearBothSessionAndIdToken_when_clearAuthSessionCalled", () => {
    saveAuthSession({ userId: "U-001", role: "consumer" });
    storeIdToken("some-token");

    clearAuthSession();

    expect(loadAuthSession()).toBeNull();
    expect(getIdToken()).toBeNull();
  });

  it("LLD-UT-REQ-008-FE-010 should_clearInquirySession_when_authenticationIsCleared", () => {
    saveAuthSession({ userId: "U-001", role: "consumer" });
    saveAiInquirySession({
      chatHistory: [{ role: "user", text: "破棄対象" }],
      conversationContext: null
    });

    clearAuthSession();

    expect(loadAuthSession()).toBeNull();
    expect(loadAiInquirySession()).toBeNull();
  });
});
