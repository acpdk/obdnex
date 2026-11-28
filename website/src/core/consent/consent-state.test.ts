import assert from "node:assert/strict";
import { test } from "node:test";
import { decide, resolve } from "./consent-state.ts";

const policy = {
  version: "2026-11-26",
  purposes: ["analytics", "personalized_ads"],
  gpcPurposes: ["personalized_ads"],
};

test("nothing is granted and the banner shows before a choice", () => {
  assert.deepEqual(resolve(policy, false, null), {
    granted: { analytics: false, personalized_ads: false },
    blocked: [],
    prompt: true,
  });
});

test("a stored choice for the current policy is applied", () => {
  const stored = decide(policy, false, { analytics: true, personalized_ads: true });
  assert.deepEqual(resolve(policy, false, stored), {
    granted: { analytics: true, personalized_ads: true },
    blocked: [],
    prompt: false,
  });
});

test("a choice for an older policy asks again", () => {
  const stored = { version: "2025-01-01", granted: { analytics: true } };
  assert.equal(resolve(policy, false, stored).prompt, true);
  assert.equal(resolve(policy, false, stored).granted.analytics, false);
});

test("Global Privacy Control withdraws its purposes even after consent", () => {
  const stored = decide(policy, false, { analytics: true, personalized_ads: true });
  assert.deepEqual(resolve(policy, true, stored), {
    granted: { analytics: true, personalized_ads: false },
    blocked: ["personalized_ads"],
    prompt: false,
  });
});

test("no banner when every purpose is blocked by Global Privacy Control", () => {
  const onlyAds = { ...policy, purposes: ["personalized_ads"] };
  assert.equal(resolve(onlyAds, true, null).prompt, false);
});

test("malformed storage is ignored", () => {
  assert.equal(resolve(policy, false, { version: policy.version, granted: { analytics: "yes" } }).prompt, true);
  assert.equal(resolve(policy, false, "garbage").prompt, true);
});

test("unknown purposes are dropped from a decision", () => {
  assert.deepEqual(decide(policy, false, { analytics: true, other: true }).granted, {
    analytics: true,
    personalized_ads: false,
  });
});
