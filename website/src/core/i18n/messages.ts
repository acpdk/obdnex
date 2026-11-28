import { en as productEn } from "#src/app/messages/en.ts";
import { en as coreEn } from "./en.ts";
import type { Locale } from "./locales.ts";

const catalogs = {
  en: { ...coreEn, ...productEn },
} satisfies Record<Locale, typeof coreEn & typeof productEn>;

export type Messages = (typeof catalogs)[Locale];

export function messages(locale: Locale): Messages {
  return catalogs[locale];
}

export function formatDate(locale: Locale, date: Date): string {
  return new Intl.DateTimeFormat(locale, { dateStyle: "long", timeZone: "UTC" }).format(date);
}
