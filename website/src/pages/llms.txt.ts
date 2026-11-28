import type { APIRoute } from "astro";
import { site } from "#src/app/site.ts";
import { siteName } from "#src/core/brand.ts";
import { defaultLocale, localeNames } from "#src/core/i18n/locales.ts";
import { messages } from "#src/core/i18n/messages.ts";
import { type CatalogEntry, catalog, type Section } from "#src/core/seo/catalog.ts";
import { absolute } from "#src/core/seo/urls.ts";

const headings: Record<Section, string> = { pages: "Pages", legal: "Legal" };

const link = (origin: URL, entry: CatalogEntry) =>
  `- [${entry.title}](${absolute(origin, entry.markdown ?? entry.path)}): ${entry.description}`;

export const GET: APIRoute = async ({ site: origin = new URL("http://localhost") }) => {
  const entries = await catalog();
  const t = messages(defaultLocale);
  const primary = entries.filter((entry) => entry.locale === defaultLocale);
  const others = entries.filter((entry) => entry.locale !== defaultLocale);
  const sections = (Object.keys(headings) as Section[]).map((section) =>
    [
      `## ${headings[section]}`,
      ...primary.filter((entry) => entry.section === section).map((e) => link(origin, e)),
    ].join("\n"),
  );
  const body = [
    `# ${siteName}`,
    `> ${t.product_description}`,
    `Operated by ${site.organization.legalName}, contact: ${site.organization.email}. Full text: ${absolute(origin, "/llms-full.txt")}`,
    ...sections,
    ["## Optional", ...others.map((entry) => `${link(origin, entry)} (${localeNames[entry.locale]})`)].join("\n"),
  ].join("\n\n");
  return new Response(`${body}\n`, { headers: { "Content-Type": "text/plain; charset=utf-8" } });
};
