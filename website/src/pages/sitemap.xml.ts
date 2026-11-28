import type { APIRoute } from "astro";
import { locales } from "#src/core/i18n/locales.ts";
import { catalog } from "#src/core/seo/catalog.ts";
import { absolute, xDefault } from "#src/core/seo/urls.ts";

const xml = (value: string) =>
  value.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

export const GET: APIRoute = async ({ site: origin = new URL("http://localhost") }) => {
  const entries = await catalog();
  const urls = entries.map((entry) => {
    const links = locales.flatMap((locale) => {
      const href = entry.alternates[locale];
      return href === undefined ? [] : [{ hreflang: locale, href }];
    });
    const fallback = xDefault(entry.alternates);
    const alternates =
      links.length > 1
        ? [...links, ...(fallback === undefined ? [] : [{ hreflang: "x-default", href: fallback }])]
        : [];
    return [
      "<url>",
      `<loc>${xml(absolute(origin, entry.path))}</loc>`,
      ...(entry.lastmod === undefined ? [] : [`<lastmod>${entry.lastmod.toISOString().slice(0, 10)}</lastmod>`]),
      ...alternates.map(
        (link) =>
          `<xhtml:link rel="alternate" hreflang="${link.hreflang}" href="${xml(absolute(origin, link.href))}"/>`,
      ),
      "</url>",
    ].join("");
  });
  const body = `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">\n${urls.join("\n")}\n</urlset>\n`;
  return new Response(body, { headers: { "Content-Type": "application/xml; charset=utf-8" } });
};
