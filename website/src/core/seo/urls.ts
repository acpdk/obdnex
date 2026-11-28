import { defaultLocale, type Locale } from "#src/core/i18n/locales.ts";

export type Alternates = Partial<Record<Locale, string>>;

export function localePath(locale: Locale, path = ""): string {
  const trimmed = path.replace(/^\/+|\/+$/g, "");
  return trimmed === "" ? `/${locale}/` : `/${locale}/${trimmed}/`;
}

export function absolute(site: URL, path: string): string {
  return new URL(path, site).href;
}

export function alternatesFor(available: readonly Locale[], path: string): Alternates {
  return Object.fromEntries(available.map((locale) => [locale, localePath(locale, path)]));
}

export function xDefault(alternates: Alternates): string | undefined {
  return alternates[defaultLocale] === localePath(defaultLocale) ? "/" : alternates[defaultLocale];
}
