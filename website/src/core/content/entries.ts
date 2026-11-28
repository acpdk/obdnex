import { type CollectionEntry, getCollection } from "astro:content";
import { isLocale, type Locale, locales } from "#src/core/i18n/locales.ts";

export interface Localized<T> {
  locale: Locale;
  slug: string;
  entry: T;
}

function split(id: string): { locale: Locale; slug: string } {
  const [locale, ...rest] = id.split("/");
  const slug = rest.join("/");
  if (!isLocale(locale) || slug === "") {
    throw new Error(`Content entry ${id} must live in a locale folder`);
  }
  return { locale, slug };
}

export async function legalPages(): Promise<Localized<CollectionEntry<"legal">>[]> {
  const entries = await getCollection("legal");
  return entries.map((entry) => ({ ...split(entry.id), entry }));
}

export function translations<T>(all: Localized<T>[], slug: string): Locale[] {
  return locales.filter((locale) => all.some((item) => item.locale === locale && item.slug === slug));
}
