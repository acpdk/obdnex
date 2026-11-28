export const locales = ["en"] as const;

export type Locale = (typeof locales)[number];

export const defaultLocale: Locale = "en";

export const localeNames: Record<Locale, string> = { en: "English" };

export const ogLocales: Record<Locale, string> = { en: "en_US" };

export function isLocale(value: string | undefined): value is Locale {
  return locales.some((locale) => locale === value);
}

export function localeParams() {
  return locales.map((locale) => ({ params: { locale } }));
}
