# Changelog

Breaking changes to `src/core/` exports, `Site` fields, message keys or URLs are listed here with a migration note.

## 0.2.0 — 2026-11-27

Breaking: the site is now designed with DK (`diseno-base`).

- Tailwind and `src/app/theme.css` are gone. Styles are DK `tokens.css` + `kit.css` (copied unmodified to `src/dk/`, pinned in `dk.lock`) + `src/core/ui/site.css`. Migration: replace utility classes with kit classes and `site.css` layout classes (`.frame`, `.hero`, `.sec-head`, `.chapter`, `.article-head`, `.prose`).
- `Site.name` and `Site.themeColor` are replaced by `Site.brand` (`product`, `seal`, `color`); the full name is `DK <product>` (`siteName` in `src/core/brand.ts`).
- New product messages: `product_kicker`, `product_hero_accent`, `product_features_label`, `product_faq_label`, `product_cta_label`.
- Favicon is now `favicon-32.png`; `pnpm brand` regenerates icons and the social image.
- CSP allows `img-src data:` for the DK seal mask.

## 0.1.0 — 2026-11-26

- Static Astro 7 site with `en` and `es`, home, blog and legal pages.
- Caddy image on the shared distroless base; compose stack and tunnel for `www` and the apex.
- SEO: canonical, `hreflang` with `x-default`, sitemap, JSON-LD, Open Graph.
- Answer engines: `llms.txt`, `llms-full.txt`, Markdown twins, content signals, TDMRep.
- Privacy: no cookies; opt-in consent manager with GPC, off by default.
- Build verification, unit tests and Playwright/axe end-to-end tests against the real server.
