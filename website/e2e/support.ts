import type { APIRequestContext, Page } from "@playwright/test";

export async function sitemapPaths(request: APIRequestContext): Promise<string[]> {
  const xml = await (await request.get("/sitemap.xml")).text();
  return [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((match) => new URL(match[1] ?? "").pathname);
}

export function watch(page: Page, origin: string) {
  const problems: string[] = [];
  const scripts: string[] = [];
  page.on("console", (message) => {
    if (message.type() === "error" || message.type() === "warning") {
      problems.push(`console ${message.type()}: ${message.text()}`);
    }
  });
  page.on("pageerror", (error) => problems.push(`page error: ${error.message}`));
  page.on("request", (request) => {
    const url = new URL(request.url());
    if (url.origin !== origin && url.protocol !== "data:") {
      problems.push(`third-party request: ${request.url()}`);
    }
    if (request.resourceType() === "script") {
      scripts.push(request.url());
    }
  });
  return { problems, scripts };
}
