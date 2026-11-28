import type { APIRoute } from "astro";
import { palette, siteName } from "#src/core/brand.ts";
import { defaultLocale } from "#src/core/i18n/locales.ts";
import { messages } from "#src/core/i18n/messages.ts";
import { localePath } from "#src/core/seo/urls.ts";

export const GET: APIRoute = () =>
  Response.json(
    {
      name: siteName,
      short_name: siteName,
      description: messages(defaultLocale).product_description,
      start_url: localePath(defaultLocale),
      display: "browser",
      theme_color: palette.light.bg,
      background_color: palette.light.bg,
      icons: [
        { src: "/icon-192.png", type: "image/png", sizes: "192x192" },
        { src: "/icon-512.png", type: "image/png", sizes: "512x512" },
      ],
    },
    { headers: { "Content-Type": "application/manifest+json" } },
  );
