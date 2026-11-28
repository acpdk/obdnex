import { legalPages, translations } from "#src/core/content/entries.ts";
import { type Locale, locales } from "#src/core/i18n/locales.ts";
import { messages } from "#src/core/i18n/messages.ts";
import { type Alternates, alternatesFor, localePath } from "./urls.ts";

export type Section = "pages" | "legal";

export interface CatalogEntry {
  section: Section;
  locale: Locale;
  path: string;
  title: string;
  description: string;
  alternates: Alternates;
  lastmod?: Date;
  markdown?: string;
  body?: string;
}

export async function catalog(): Promise<CatalogEntry[]> {
  const allLegal = await legalPages();
  const fixed = locales.flatMap((locale): CatalogEntry[] => {
    const t = messages(locale);
    return [
      {
        section: "pages",
        locale,
        path: localePath(locale),
        title: t.product_title,
        description: t.product_description,
        alternates: alternatesFor(locales, ""),
      },
      {
        section: "legal",
        locale,
        path: localePath(locale, "legal/notice"),
        title: t.legal_notice,
        description: t.notice_description,
        alternates: alternatesFor(locales, "legal/notice"),
      },
    ];
  });
  const legal = allLegal.map(
    ({ locale, slug, entry }): CatalogEntry => ({
      section: "legal",
      locale,
      path: localePath(locale, `legal/${slug}`),
      title: entry.data.title,
      description: entry.data.description,
      alternates: alternatesFor(translations(allLegal, slug), `legal/${slug}`),
      lastmod: entry.data.updated,
      markdown: `/${locale}/legal/${slug}.md`,
      body: entry.body ?? "",
    }),
  );
  return [...fixed, ...legal];
}
