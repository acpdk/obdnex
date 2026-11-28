import type { APIRoute } from "astro";
import { site } from "#src/app/site.ts";
import { locales } from "#src/core/i18n/locales.ts";

const YEAR_MS = 365 * 24 * 60 * 60 * 1000;

export const GET: APIRoute = ({ site: origin = new URL("http://localhost") }) => {
  const expires = new Date(Date.now() + YEAR_MS - 24 * 60 * 60 * 1000);
  const body = [
    `Contact: mailto:${site.securityContact}`,
    `Expires: ${expires.toISOString()}`,
    `Preferred-Languages: ${locales.join(", ")}`,
    `Canonical: ${new URL("/.well-known/security.txt", origin).href}`,
  ].join("\n");
  return new Response(`${body}\n`, { headers: { "Content-Type": "text/plain; charset=utf-8" } });
};
