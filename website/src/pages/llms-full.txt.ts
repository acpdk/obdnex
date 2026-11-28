import type { APIRoute } from "astro";
import { siteName } from "#src/core/brand.ts";
import { defaultLocale } from "#src/core/i18n/locales.ts";
import { messages } from "#src/core/i18n/messages.ts";
import { catalog } from "#src/core/seo/catalog.ts";
import { absolute } from "#src/core/seo/urls.ts";

export const GET: APIRoute = async ({ site: origin = new URL("http://localhost") }) => {
  const t = messages(defaultLocale);
  const entries = (await catalog()).filter((entry) => entry.locale === defaultLocale);
  const home = [
    `# ${siteName}`,
    `> ${t.product_description}`,
    t.product_hero_text,
    ...t.product_features.map((feature) => `- **${feature.title}**: ${feature.text}`),
    `## ${t.product_faq_title}`,
    ...t.product_faq.map((item) => `### ${item.question}\n\n${item.answer}`),
  ].join("\n\n");
  const pages = entries
    .filter((entry) => entry.body !== undefined)
    .map((entry) => `# ${entry.title}\n\nSource: ${absolute(origin, entry.path)}\n\n${entry.body?.trim()}`);
  return new Response(`${[home, ...pages].join("\n\n---\n\n")}\n`, {
    headers: { "Content-Type": "text/plain; charset=utf-8" },
  });
};
