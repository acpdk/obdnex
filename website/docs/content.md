# Content, pages and translations

## Design (DK)

The site uses the DK design system from `diseno-base` as it is: `src/dk/tokens.css`, `src/dk/kit/kit.css` and the fonts. `src/core/ui/site.css` only lays out pages (bar, hero, chapters, article, colophon) with `var(--acp-*)`.

- Use the kit's classes for components: `.btn` + `-primary`/`-secondary`/`-ghost`, `.wm` and `.seal`, `.disclosure`, `.list` > `.row-item`, `dl.kv`, `.table`, `.empty`, `.banner-*`, `.badge-*`, `.check-box`. One accent action per view.
- Never write a raw color or redefine a kit class in site CSS; `pnpm check` fails if you do. A missing component goes to `diseno-base` first, then `scripts/dk-sync.sh` brings it here.
- Follow DK voice: sentence case, `tú` in Spanish, verbs on buttons.
- To update the design system: `scripts/dk-sync.sh /path/to/diseno-base`, then `pnpm check && pnpm build && pnpm e2e`.

## Brand

`site.brand` sets the product name (the wordmark reads `DK <b>Product</b>`), the two-letter seal and its color, a key of `apps` in `tokens.json` (`auth`, `mail`, `drive`…). After changing it, run `pnpm brand` to regenerate the icons and the social image.

## Company data and policies

Edit `src/app/site.ts`: legal name, tax id, registry, address, contact, supervisory authority, security contact, `privacyPolicyVersion`, AI policy, consent purposes, and social profiles (`sameAs`). Browser theme colours come from the DK tokens. The legal notice, the `Organization` structured data, `security.txt`, `llms.txt` and `robots.txt` are generated from it.

## Blog posts

Add `src/content/blog/en/<slug>.md` and, for the translation, `src/content/blog/es/<slug>.md` with the same file name:

```md
---
title: Up to 70 characters
description: Between 50 and 160 characters, used for search results and social cards.
published: 2026-12-01
updated: 2026-12-15
author: Jane Doe
image:
  src: ../../../assets/blog/cover.png
  alt: What the image shows
draft: false
---
```

Unknown or missing fields fail the build. Drafts are visible in `pnpm dev` and left out of production builds. Images live in `src/assets/` and are converted to AVIF and WebP at build time; the cover also becomes the 1200×630 social image.

## Legal pages

`src/content/legal/{en,es}/{privacy,cookies,terms,accessibility}.md` are templates for an EU operator established in Spain. Review them with counsel, keep `updated` current, and bump `privacyPolicyVersion` when the privacy policy changes materially (stored consents are then asked again). The legal notice is generated from `site.ts`.

## Home page and messages

The home page is `src/app/Home.astro`; its text is in `src/app/messages/{en,es}.ts` under `product_` keys. `es` is typed as `typeof en`, so a missing key fails `pnpm check`. Core texts (navigation, footer, legal labels, consent) are in `src/core/i18n/`.

## New pages

1. Add the route under `src/pages/[locale]/`, using `Base` with a title, a description, its `path` (`localePath(locale, "pricing")`) and `alternates`.
2. Add the page to `src/core/seo/catalog.ts` so it reaches the sitemap and `llms.txt`. `pnpm build` fails if an indexable page is missing from the sitemap.
3. Write semantic HTML: one `<h1>`, real links and buttons, images with `alt` and dimensions.

## Scripts

Prefer HTML (`<details>`, links, forms). If a page needs behaviour, write a `<script>` in the component that imports a TypeScript module: Astro bundles it into `/_astro/*.js`, which the CSP allows. Never use `is:inline`, `define:vars`, `set:html` with markup, `innerHTML`, or `client:*` islands; the build and the CSP reject them.

## Optional services and consent

See `PLAN.md` §8.2. Purposes use the backend's names (`analytics`, `personalized_ads`).

## AI and answer engines

`site.ai.search` controls answer crawlers and `ai-input`; `site.ai.training` controls training crawlers, `ai-train` and the TDM reservation. Keep Cloudflare's AI Crawl Control consistent with these values.

## Adding a locale

1. Add the code to `locales`, `localeNames` and `ogLocales` in `src/core/i18n/locales.ts`.
2. Add `src/core/i18n/<code>.ts` and `src/app/messages/<code>.ts` typed as `typeof en`, and register both in `src/core/i18n/messages.ts`.
3. Add content folders `src/content/{blog,legal}/<code>/`.
4. Add a redirect for the language at `/` in `deploy/Caddyfile`, next to the Spanish one.
