import AxeBuilder from "@axe-core/playwright";
import { expect, test } from "@playwright/test";
import { sitemapPaths, watch } from "./support.ts";

const WCAG = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

test("every page in the sitemap loads cleanly, without scripts, and passes axe", async ({ page, request, baseURL }) => {
  const origin = new URL(baseURL ?? "").origin;
  const paths = await sitemapPaths(request);
  expect(paths.length).toBeGreaterThan(0);
  for (const path of paths) {
    const { problems, scripts } = watch(page, origin);
    const response = await page.goto(path);
    expect(response?.status(), path).toBe(200);
    await expect(page.locator("h1"), path).toHaveCount(1);
    expect(new URL((await page.locator("link[rel=canonical]").getAttribute("href")) ?? "").pathname, path).toBe(path);
    for (const scheme of ["light", "dark"] as const) {
      await page.emulateMedia({ colorScheme: scheme, reducedMotion: "reduce" });
      const { violations } = await new AxeBuilder({ page }).withTags(WCAG).analyze();
      expect(
        violations.map((violation) => `${scheme} ${violation.id}: ${violation.help}`),
        path,
      ).toEqual([]);
    }
    expect(problems, path).toEqual([]);
    expect(scripts, path).toEqual([]);
    page.removeAllListeners();
  }
});

test("the skip link is the first stop and moves focus to the content", async ({ page }) => {
  await page.goto("/en/");
  await page.keyboard.press("Tab");
  const skip = page.getByRole("link", { name: "Skip to content" });
  await expect(skip).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page.locator("main")).toBeFocused();
});

test("content keeps a readable width on wide screens", async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto("/en/");
  const width = await page.locator("main > .frame").evaluate((element) => element.getBoundingClientRect().width);
  expect(width).toBeLessThanOrEqual(1180);
});

test("structured data is valid JSON on every indexable page", async ({ page, request }) => {
  for (const path of await sitemapPaths(request)) {
    await page.goto(path);
    for (const block of await page.locator('script[type="application/ld+json"]').allTextContents()) {
      const data = JSON.parse(block) as { "@context": string; "@graph": unknown[] };
      expect(data["@context"], path).toBe("https://schema.org");
      expect(data["@graph"].length, path).toBeGreaterThan(0);
    }
  }
});
