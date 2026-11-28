import type { Messages } from "#src/core/i18n/messages.ts";

export const legalLinks = [
  { slug: "notice", label: "legal_notice" },
  { slug: "privacy", label: "legal_privacy" },
  { slug: "cookies", label: "legal_cookies" },
  { slug: "terms", label: "legal_terms" },
  { slug: "accessibility", label: "legal_accessibility" },
] as const satisfies readonly { slug: string; label: keyof Messages }[];
