import { SITE_INDEXABLE } from "astro:env/server";
import type { APIRoute } from "astro";
import { site } from "#src/app/site.ts";
import { answerCrawlers, trainingCrawlers } from "#src/core/seo/crawlers.ts";

const yesNo = (value: boolean) => (value ? "yes" : "no");

function group(agents: readonly string[], rules: readonly string[]): string {
  return [...agents.map((agent) => `User-agent: ${agent}`), ...rules].join("\n");
}

export const GET: APIRoute = ({ site: origin }) => {
  if (!SITE_INDEXABLE) {
    return new Response("User-agent: *\nDisallow: /\n", { headers: { "Content-Type": "text/plain; charset=utf-8" } });
  }
  const { search, training } = site.ai;
  const groups = [
    group(["*"], [`Content-Signal: search=yes, ai-input=${yesNo(search)}, ai-train=${yesNo(training)}`, "Allow: /"]),
    ...(training ? [] : [group(trainingCrawlers, ["Disallow: /"])]),
    ...(search ? [] : [group(answerCrawlers, ["Disallow: /"])]),
  ];
  const sitemap = new URL("/sitemap.xml", origin).href;
  const body = [
    "# Content signals (https://contentsignals.org): search, ai-input (answers with links), ai-train (model training).",
    ...groups,
    `Sitemap: ${sitemap}`,
  ].join("\n\n");
  return new Response(`${body}\n`, { headers: { "Content-Type": "text/plain; charset=utf-8" } });
};
