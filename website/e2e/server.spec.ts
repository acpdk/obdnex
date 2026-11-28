import { expect, test } from "@playwright/test";

test("pages carry the security headers", async ({ request }) => {
  const response = await request.get("/en/");
  const headers = response.headers();
  expect(headers["content-security-policy"]).toContain("default-src 'none'");
  expect(headers["content-security-policy"]).toContain("script-src 'self';");
  expect(headers["content-security-policy"]).toContain("require-trusted-types-for 'script'");
  expect(headers["x-content-type-options"]).toBe("nosniff");
  expect(headers["cross-origin-opener-policy"]).toBe("same-origin");
  expect(headers["referrer-policy"]).toBe("strict-origin-when-cross-origin");
  expect(headers["cache-control"]).toBe("public, max-age=0, must-revalidate");
  expect(headers.server).toBeUndefined();
  expect(headers["set-cookie"]).toBeUndefined();
});

test("hashed assets are immutable and precompressed", async ({ page, request }) => {
  await page.goto("/en/");
  const href = await page.locator('link[rel="stylesheet"]').first().getAttribute("href");
  const response = await request.get(href ?? "", { headers: { "Accept-Encoding": "br" } });
  expect(response.headers()["cache-control"]).toBe("public, max-age=31536000, immutable");
  expect(response.headers()["content-encoding"]).toBe("br");
});

test("the root redirects to the default language", async ({ request }) => {
  const response = await request.get("/", { headers: { "Accept-Language": "es-ES,es;q=0.9" }, maxRedirects: 0 });
  expect(response.status()).toBe(302);
  expect(response.headers().location).toBe("/en/");
  expect(response.headers().vary).toBe("Accept-Language");
});

test("missing pages answer 404 in the visitor's language", async ({ page }) => {
  const response = await page.goto("/en/missing/");
  expect(response?.status()).toBe(404);
  await expect(page.locator("html")).toHaveAttribute("lang", "en");
  await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", "noindex, nofollow");
});

test("a missing file of any type gets the HTML 404 page", async ({ request }) => {
  const response = await request.get("/en/missing.md");
  expect(response.status()).toBe(404);
  expect(response.headers()["content-type"]).toBe("text/html; charset=utf-8");
  expect(response.headers()["speculation-rules"]).toBeUndefined();
});

test("duplicate URLs redirect to the canonical one", async ({ request }) => {
  const index = await request.get("/en/legal/privacy/index.html", { maxRedirects: 0 });
  expect(index.status()).toBe(308);
  expect(index.headers().location).toBe("/en/legal/privacy/");
  const slash = await request.get("/en/legal/privacy", { maxRedirects: 0 });
  expect(slash.status()).toBe(308);
  expect(slash.headers().location).toBe("/en/legal/privacy/");
});

test("short legal links redirect to the policy pages", async ({ request }) => {
  const privacy = await request.get("/privacy", { maxRedirects: 0 });
  expect(privacy.status()).toBe(301);
  expect(privacy.headers().location).toBe("/en/legal/privacy/");
  const terms = await request.get("/terms", { maxRedirects: 0 });
  expect(terms.headers().location).toBe("/en/legal/terms/");
});

test("only GET and HEAD are accepted", async ({ request }) => {
  const response = await request.post("/en/", { data: "x" });
  expect(response.status()).toBe(405);
  expect(response.headers().allow).toBe("GET, HEAD");
});

test("machine-readable files have the right types", async ({ request }) => {
  const types: Record<string, string> = {
    "/robots.txt": "text/plain; charset=utf-8",
    "/llms.txt": "text/plain; charset=utf-8",
    "/llms-full.txt": "text/plain; charset=utf-8",
    "/sitemap.xml": "application/xml; charset=utf-8",
    "/.well-known/security.txt": "text/plain; charset=utf-8",
    "/en/legal/privacy.md": "text/markdown; charset=utf-8",
    "/manifest.webmanifest": "application/manifest+json",
    "/speculation-rules.json": "application/speculationrules+json",
  };
  for (const [path, type] of Object.entries(types)) {
    const response = await request.get(path);
    expect(response.status(), path).toBe(200);
    expect(response.headers()["content-type"], path).toBe(type);
  }
});
