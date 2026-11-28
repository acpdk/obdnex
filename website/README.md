# ObdNex website

Public website for ObdNex at `https://obdnex.com`: one landing page and the legal pages (legal notice, privacy policy for the app and the site, cookies, terms, accessibility). English only for now, with the routes (`/en/…`), `hreflang` and message catalogues ready for more languages.

Built from [`acpdk/web-boilerplate`](https://github.com/acpdk/web-boilerplate) and its DK design system. Astro generates plain HTML at build time; a hardened Caddy container serves it behind Cloudflare. No cookies, no trackers, no JavaScript.

## What is ObdNex-specific

| Path | Purpose |
|---|---|
| `src/app/site.ts` | Brand (ObdNex, gauge seal, teal `auth` colour), operator (same as acpdk.com), links to acpdk.com and, once they exist, Patreon and Google Play |
| `src/app/Home.astro`, `home.css` | The landing page |
| `src/app/messages/en.ts` | Every text on the landing page |
| `src/assets/screens/` | App screenshots from `../screenshots/`, converted to AVIF and WebP at build time |
| `src/content/legal/en/` | Privacy policy (app and site), terms, cookies, accessibility |

Changes to the boilerplate core, to keep in mind when merging upstream: no blog, only the `en` locale, optional tax id, registry and address in the legal notice, a `prefix` and a line-icon `glyph` for the brand, header and footer with section links, acpdk.com and Patreon, a `MobileApplication` schema, and short redirects in `deploy/Caddyfile` (`/privacy`, `/terms`, `/legal`).

When the app is on Google Play, set `links.googlePlay` in `src/app/site.ts`: the main button and the header switch to "Get the app".

## Layout

| Path | Purpose |
|---|---|
| `src/app/` | Product-owned: `site.ts` (brand, company, AI and consent policy), messages, home page |
| `src/dk/` | Exact copy of the DK tokens, kit and fonts, pinned in `dk.lock`. Never edit it: run `scripts/dk-sync.sh <diseno-base>` |
| `src/content/` | Product-owned: blog posts and legal texts, one folder per locale |
| `src/core/` | i18n, SEO, consent, layout components |
| `src/pages/` | Routes and generated files (`robots.txt`, `sitemap.xml`, `llms.txt`, …) |
| `scripts/` | Build verification (CSP, SEO, links, budgets) and precompression |
| `deploy/` | Caddyfile, compose stack and tunnel config for the VPS |

## Development

Requirements: Node.js 26 (`.nvmrc`), pnpm 12, and Caddy 2.11 for `pnpm preview`.

```sh
pnpm install
pnpm dev
```

| Script | Does |
|---|---|
| `pnpm dev` | Astro dev server on `http://localhost:4321` |
| `pnpm check` | Biome, `astro check`, unit tests |
| `pnpm build` | Static build, `verify-dist` (CSP, third parties, SEO, links, sitemap, budgets), precompression |
| `pnpm preview` | Caddy with the production `deploy/Caddyfile` serving `dist/` |
| `pnpm e2e` | Playwright and axe against `pnpm preview` (or `BASE_URL`) |
| `pnpm brand` | Regenerates the favicon, app icons and social image from `site.ts` with the DK seal and fonts |

Build variables: `SITE_ORIGIN` (`https://obdnex.com`), `APP_ORIGIN` (e.g. `https://app.example.com`), `SITE_INDEXABLE` (`true` only in production).

## Guides

- [Content, pages and translations](docs/content.md)
- [Deployment on the VPS and Cloudflare](docs/deployment.md)
- [Upgrading from upstream](docs/upgrading.md)

## Security notes

- Strict CSP without `'unsafe-inline'` and with `trusted-types 'none'`. The build fails on inline scripts or styles, event handlers and third-party resources; the end-to-end suite fails on any CSP violation.
- Disable Cloudflare features that inject scripts (email obfuscation, Rocket Loader, automatic Web Analytics, Bot Fight Mode JavaScript detections); see `docs/deployment.md`.
- Dependencies are adopted only after 14 days (60 for majors). No install scripts run.
- Legal pages are templates: have them reviewed for your company and jurisdiction.
