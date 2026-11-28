# Web Boilerplate — Implementation Plan

Public website foundation for products built on [`backend-boilerplate`](https://github.com/acpdk/backend-boilerplate) and [`frontend-boilerplate`](https://github.com/acpdk/frontend-boilerplate). A static Astro site served from the same VPS by a hardened Caddy container, behind its own Cloudflare Tunnel. It is the "public website" the frontend plan reserves in its §14: static output on `www.example.com`, no access to the session, and the look of the **DK design system** ([`diseno-base`](https://github.com/acpdk/diseno-base)): its tokens, kit, fonts and editorial register, unmodified.

Status: implemented and verified locally. Research pass: 2026-11-26, against backend `PLAN.md` (2026-11-25) and frontend `PLAN.md` §17–18 (VPS setup).

---

## 1. Goals

| Goal | Definition of done |
|---|---|
| Reusable base | A new product edits `src/app/`, `src/content/` and `public/` without touching core code |
| Upgradable | Core updates arrive via `git merge upstream`; message or config gaps surface as type errors |
| Secure by default | No server runtime, no inline code, strict CSP with Trusted Types, no third-party requests, read-only container without an open port |
| Privacy compliant | No cookies, no trackers, no access logs; legal pages (EU, Spain) and an opt-in consent manager that honours GPC |
| Findable | Valid canonical, `hreflang`, sitemap, structured data and Open Graph on every page; checked at build time |
| Ready for answer engines | `llms.txt`, `llms-full.txt`, a Markdown twin of every content page, content signals and a machine-readable training opt-out |
| Designed with DK | Tokens, kit and fonts copied unmodified from `diseno-base` and pinned in `src/dk/dk.lock`; site CSS only lays out pages, with no raw colors and no kit component redefined (both tested) |
| Fast | 0 KB of JavaScript by default; HTML + CSS of a landing page under 14 KB Brotli; edge-cached HTML; budgets enforced in CI |
| Minimal | Smallest dependency set and code surface that meets the goals above |

Non-goals: server-side rendering at request time, a CMS, client-side frameworks or islands, forms that process personal data (the app does that), analytics by default.

---

## 2. Code Principles

They mirror the backend and frontend:

1. English only: identifiers, message keys, docs, commit messages. User-facing text lives in message catalogs or content files, never in components.
2. No comments in code. Rationale lives in this plan and in commit messages.
3. Minimal code: no abstraction without two real uses. No Astro integrations where twenty lines of our own do the job (sitemap, robots, `llms.txt`).
4. Generate instead of write: every machine-readable file (sitemap, robots, `llms.txt`, `security.txt`, manifest, structured data) is generated from `src/app/site.ts`, the message catalogs and the content collections.
5. Parse at the boundary: content front matter is validated by strict Zod schemas; a missing field or an unknown key fails the build.
6. Fail closed: an inline script, a third-party resource, a broken internal link or a page missing from the sitemap fails the build.
7. One way to do each thing: one layout, one SEO component, one URL helper, one catalogue of pages.
8. Strict tooling: TypeScript `strictest`, Biome with the frontend's rules plus full Astro template support, warnings are errors in CI.

---

## 3. What the Other Repositories Dictate

| Fact | Consequence for the website |
|---|---|
| The app lives on `app.example.com`, same origin as `/api`, with the `__Host-session` cookie | The website never proxies `/api`, never sets or reads cookies, and only links to `APP_ORIGIN` (`/sign-in`, `/sign-up`) |
| `__Host-` cookies are host-only | Nothing on `www` can read or overwrite the session, even if the site were compromised |
| The frontend runs as its own compose stack and tunnel (`name: frontend`), the backend as `name: backend` | The website is a third stack (`name: website`) with its own tunnel and a private network. It joins neither `backend_edge` nor the frontend's networks |
| The frontend image is Caddy 2.11.9 on `gcr.io/distroless/cc-debian13:nonroot`, same digest as the backend | Same binary, same base digest, same compose hardening; the layers are shared on the VPS |
| `diseno-base` (DK): `tokens.css`/`tokens.json`, `kit.css`, Hanken Grotesk and IBM Plex Mono, rules in `docs/DESIGN.md` and `docs/UI.md` | `src/dk/` is an exact copy (`scripts/dk-sync.sh`, `dk.lock`); pages use the kit's classes (`.btn-*`, `.wm`, `.seal`, `.disclosure`, `.list`, `.kv`, `.table`, `.empty`, `.check-box`) and the editorial register of `web/index.html` (sticky blurred bar, `fs-4xl` headline, numbered chapters, pillars, colophon) |
| Locales `en` and `es`; locale on the account | Same locales; the website negotiates only at `/` and keeps the language in the URL afterwards |
| Supply chain: 14/60-day release age, frozen lockfile, Actions pinned by SHA, `zizmor`, SBOM and provenance, deploy by digest | Copied as is (`pnpm-workspace.yaml`, `renovate.json`, workflows) |
| `security.txt` must be served from the public origin and refreshed yearly | Generated at build time with `Expires` one year ahead |
| Backend privacy purposes (`PRIVACY_PURPOSES`, `PRIVACY_GPC_PURPOSES`) | The website's consent manager uses the same purpose names and the same GPC rule |
| Backend `docs/legal` outlines (privacy notice, subprocessors) | The website's legal pages cover only the website and point to the app's own policies |

---

## 4. Technology Stack

Exact versions are pinned and locked in `pnpm-lock.yaml`, adopted only after 14 days (60 for majors), as in the frontend.

| Concern | Choice |
|---|---|
| Generator | Astro 7, `output: "static"`, `trailingSlash: "always"`, `build.format: "directory"` |
| Language | TypeScript 5.9 (`astro check` needs the JavaScript compiler API) |
| Styling | DK `tokens.css` + `kit.css` + `src/core/ui/site.css` (layout only, `var(--acp-*)` only), one external stylesheet (`inlineStylesheets: "never"`) |
| Fonts | Hanken Grotesk (preloaded) and IBM Plex Mono from `src/dk/fonts`, hashed and served from the site |
| Markdown | Sätteri (Astro 7 default) with one hast plugin that renders tables as the kit's `.table` in a focusable `.table-wrap` |
| Content | Astro content layer with `glob` loaders and strict Zod schemas |
| Images | `astro:assets` with sharp at build time: AVIF and WebP, explicit width and height |
| i18n | Typed message modules per locale (`es: typeof en`), no library |
| Web server | Caddy 2.11.9 on distroless, admin API off, no access logs |
| Edge | Cloudflare (TLS, WAF, cache) through a dedicated tunnel |
| Lint and format | Biome 2.6 with `html.experimentalFullSupportEnabled` for `.astro` templates |
| Tests | `node --test` for pure logic, Playwright with `axe-core` against the real Caddy |
| Tool runtime | Node.js 26, pnpm 12 |

Every package is a dev dependency: nothing from `node_modules` reaches the browser unless a page opts into the consent script (1 KB gzip, our own code).

### 4.1 Why these choices

- **Static output.** The website has no per-request state, so it needs no server code. The attack surface is a file server; the Astro and Vite advisories that concern SSR, middleware or the dev server do not apply in production.
- **No islands.** Astro would add an inline `astro-island` bootstrap and a framework runtime. Interactive needs are covered by HTML (`<details>`, links, forms) and, when unavoidable, a small external module loaded by `<script>` (bundled to `/_astro/*.js`).
- **Own SEO files instead of `@astrojs/sitemap`.** The catalogue in `src/core/seo/catalog.ts` feeds the sitemap with `hreflang`, `llms.txt` and `llms-full.txt` at once. Fewer dependencies, one source of truth.
- **The DK kit unmodified instead of a subset.** DK forbids local variants of its components, so the site loads `tokens.css` and `kit.css` as they are and adds only page layout. The cost is CSS: 10.9 KB Brotli instead of about 3 KB, cached for a year at the edge. The kit is written for apps (`body` without scroll or text selection), so `site.css` resets only those two document properties.
- **Caddy instead of a CDN-only host.** Same server, same headers and same deployment as the frontend; Cloudflare still serves almost every request from cache.

---

## 5. Architecture

### 5.1 Request flow

```
Browser ──HTTPS──▶ Cloudflare edge (www.example.com, example.com: TLS, WAF, HTML + asset cache)
                     ▼  website tunnel (QUIC, outbound only)
VPS ┌──────────────────────────────────────────────────────────────┐
    │ website stack: cloudflared ×2 ──▶ site ×2 (Caddy, read-only)  │
    │                                   ├─ /          302 by Accept-Language
    │                                   ├─ /_astro/*  immutable, precompressed
    │                                   ├─ /*         HTML, edge TTL 5 min
    │                                   └─ errors     localized 404
    │ frontend stack: cloudflared ×2 ──▶ web ×2 ──▶ backend app ×2   │
    │ backend stack:  app ×2, postgres, vault-db, backups, tunnel    │
    └──────────────────────────────────────────────────────────────┘
```

### 5.2 Repository layout

```
.
├── PLAN.md, README.md, CHANGELOG.md, SECURITY.md
├── astro.config.ts           static output, env schema, Markdown processor
├── Dockerfile                Caddy + dist/ on the shared distroless base
├── deploy/
│   ├── Caddyfile             headers, cache, redirects, MIME types, localized 404
│   ├── compose.yaml          site ×2 and cloudflared ×2 on a private network
│   ├── cloudflared/config.yaml
│   └── .env.example          SITE_IMAGE digest, hosts
├── scripts/
│   ├── html-rules.ts         CSP, SEO and link rules for built HTML (unit tested)
│   ├── verify-dist.ts        runs the rules on dist/, checks sitemap and budgets
│   └── precompress.ts        .br and .gz next to every text file
├── public/                   favicon, icons, default Open Graph image
├── src/
│   ├── app/                  product-owned: site.ts (brand, company, policies), messages/, Home.astro
│   ├── content/              product-owned: blog/{en,es}/*.md, legal/{en,es}/*.md
│   ├── content.config.ts     collection schemas
│   ├── core/
│   │   ├── i18n/             locales, core messages, catalog merge, dates
│   │   ├── seo/              URLs, page catalogue, JSON-LD, crawler lists, legal links
│   │   ├── consent/          consent state (pure, tested) and the browser module
│   │   ├── content/          collection helpers and translation lookup
│   │   └── ui/               Seo, Header, Footer, Wordmark, Breadcrumbs, ConsentBanner, site.css
│   ├── dk/                   exact copy of diseno-base: tokens.css, tokens.json, kit/kit.css, fonts/, dk.lock
│   ├── layouts/Base.astro
│   └── pages/                [locale]/…, robots.txt, sitemap.xml, llms*.txt, manifest, .well-known/
├── e2e/                      Playwright specs against Caddy
└── .github/workflows/        ci.yml, release.yml
```

### 5.3 URL scheme

| URL | Page |
|---|---|
| `/` | Redirect (302, `Vary: Accept-Language`, `no-store`) to `/es/` or `/en/`; `x-default` in `hreflang` |
| `/{locale}/` | Home |
| `/{locale}/blog/`, `/{locale}/blog/{slug}/` | Blog index and posts; `{slug}.md` is the Markdown twin |
| `/{locale}/legal/{notice,privacy,cookies,terms,accessibility}/` | Legal pages; Markdown twins except the notice |
| `/{locale}/404/` | Served by Caddy for any missing path under that locale, with status 404 |
| `/robots.txt`, `/sitemap.xml`, `/llms.txt`, `/llms-full.txt`, `/manifest.webmanifest`, `/speculation-rules.json`, `/.well-known/security.txt`, `/.well-known/tdmrep.json` | Generated |

Every locale is prefixed, so every page has exactly one URL per language. `/path/index.html` and `/path` redirect (308) to `/path/`. Translations share the file name across locale folders; a page without a translation simply has no `hreflang` for that language.

### 5.4 Product contract

`src/app/site.ts` is the only configuration a product edits:

```ts
export const site: Site = {
  brand: { product: "Example", seal: "Ex", color: "auth" },
  organization: { legalName, taxId, registry, address, email },
  supervisoryAuthority: { name, url },
  securityContact: "security@example.com",
  privacyPolicyVersion: "2026-11-26",
  ai: { search: true, training: true },
  consent: { purposes: [], gpcPurposes: [] },
  sameAs: [],
};
```

Environment-specific values are build variables validated by `astro:env`: `SITE_ORIGIN`, `APP_ORIGIN`, `SITE_INDEXABLE` (default `false`, so a forgotten variable never exposes staging to search engines).

Product messages live in `src/app/messages/{en,es}.ts` with keys prefixed `product_`; `es` is typed as `typeof en`, so a missing translation is a type error.

### 5.5 Upgrade model

As in the frontend: this repository is the `upstream` remote. Upstream never edits `src/app/`, `src/content/` or `public/` after the first release. The legal templates ship once; products own them from then on.

---

## 6. Web Server

`deploy/Caddyfile` is the whole server. Rules are inside one `route` block, so they run in the written order.

| Request | Behavior |
|---|---|
| Not `GET`/`HEAD` | `405` with `Allow: GET, HEAD` |
| Host `APEX_HOST` | `301` to `https://SITE_HOST{uri}` |
| `/` | `302` to `/es/` when the first `Accept-Language` is Spanish, else `/en/`; `Vary: Accept-Language`, `Cache-Control: private, no-store` |
| `*/index.html` | `308` to the directory URL |
| `/_astro/*` | `Cache-Control: public, max-age=31536000, immutable` (deferred, so only on a real file), precompressed Brotli or gzip |
| everything else | `Cache-Control: public, max-age=0, must-revalidate` for browsers, `CDN-Cache-Control: max-age=300, stale-while-revalidate=86400` for Cloudflare, `ETag`, precompressed, explicit MIME types for `.txt`, `.md`, `.xml`, `.webmanifest`, `.woff2` and the speculation rules |
| 404 | The localized `/{locale}/404/` page, `noindex`, edge TTL 60 s |
| other errors | Plain text, `no-store` |

`Server` is removed everywhere. Admin API, config persistence and automatic HTTPS are off. No access log: Cloudflare already sees the traffic and the VPS keeps no IP addresses. MIME types are explicit because distroless has no `/etc/mime.types` and the defaults differ from a developer machine (found by running the end-to-end suite against the image: `sitemap.xml` was `text/xml` locally and `application/xml` in the container).

The `.md` twins are excluded from speculative prefetch; HTML pages are prefetched on hover through the `Speculation-Rules` header, which needs no inline script.

---

## 7. Security

### 7.1 Headers

```
Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; connect-src 'self'; manifest-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'; require-trusted-types-for 'script'; trusted-types 'none'; upgrade-insecure-requests
Cross-Origin-Opener-Policy: same-origin
Cross-Origin-Resource-Policy: same-site
X-Content-Type-Options: nosniff
Referrer-Policy: strict-origin-when-cross-origin
Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=(), usb=(), browsing-topics=()
```

`img-src data:` is there only for the DK seal, whose shape is a `data:` SVG mask in `kit.css`. Stricter than the app's policy because the website has no third parties: no `'unsafe-inline'` for styles, no Trusted Types policy at all (`trusted-types 'none'`), `default-src 'none'`. JSON-LD blocks are data, not script, so the CSP does not apply to them; they are serialized with `<` escaped. HSTS with preload is set at Cloudflare, as for the other hosts.

`Cross-Origin-Resource-Policy: same-site` instead of `same-origin` lets `app.example.com` reuse logos or images if it ever needs to.

### 7.2 Build-time enforcement

`scripts/verify-dist.ts` reads every built page and fails the build on:

- an inline `<script>` (other than JSON-LD), a `<style>` element, a `style` attribute, an `on*` handler or a `javascript:` URL;
- any script, stylesheet, image, icon or manifest that is not same-origin, and any `<iframe>`, `<object>` or `<embed>`;
- a broken internal link;
- an indexable page without `lang`, one `<title>`, one `<h1>`, a meta description, an absolute canonical URL, or images without `alt`, `width` and `height`;
- a sitemap entry without a page, or an indexable page missing from the sitemap;
- more than 40 KB of HTML, 20 KB of JavaScript or 20 KB of CSS (gzip) on any page.

The end-to-end suite then loads every sitemap URL in Chromium under the real CSP and fails on any console error, CSP violation, script request or request to another origin.

### 7.3 Container and host

Same hardening as the other stacks: read-only root file system, `tmpfs` for `/tmp`, `cap_drop: ALL`, `no-new-privileges`, non-root user, CPU and memory limits (64 MiB; the container uses about 15 MiB). The `site` containers join only a private `tunnel` network shared with their cloudflared. The host's nftables rules from the backend (`deploy/host/nftables.conf`) already drop all inbound traffic; nothing changes there.

### 7.4 Supply chain

Identical to the frontend: `minimumReleaseAge` 14 days, `trustPolicy: no-downgrade`, `strictDepBuilds` with no build scripts allowed, `blockExoticSubdeps`, Renovate with a 60-day delay for majors, `pnpm audit`, Actions pinned by SHA and linted with `zizmor`, images pushed with SBOM and provenance and deployed by digest.

---

## 8. Privacy and Compliance

The website's strongest privacy control is that it collects nothing: no cookies, no local storage, no analytics, no third-party requests, no access logs. That removes the need for a cookie banner under the ePrivacy Directive (art. 5(3)) and LSSI-CE (art. 22.2).

### 8.1 Compliance matrix

| Requirement | Source | Implementation |
|---|---|---|
| Information to visitors | GDPR art. 12–14 | `legal/privacy` template: controller, purposes, legal bases, recipients, transfers, retention, rights, complaint |
| Provider identification | LSSI-CE art. 10; e-Commerce Directive art. 5 | `legal/notice`, generated from `site.organization`, plus `Organization` JSON-LD from the same data |
| Device storage and cookies | ePrivacy art. 5(3); LSSI-CE art. 22.2 | None by default. `legal/cookies` explains the Cloudflare security cookies that are exempt |
| Consent, when a product adds optional services | GDPR art. 4(11), 7; EDPB Guidelines 05/2020 and 03/2022 (deceptive patterns) | Opt-in consent manager: nothing granted before a choice, "Reject all" next to "Accept all", per-purpose choices, withdrawal from every footer, versioned by `privacyPolicyVersion` |
| Opt-out preference signals | CCPA/CPRA and other US state laws | `navigator.globalPrivacyControl` withdraws `gpcPurposes`, as the backend does with `Sec-GPC` |
| Privacy by design and default | GDPR art. 25 | Zero third parties, enforced by CSP, `verify-dist` and the end-to-end suite; no access logs |
| International transfers | GDPR art. 44–49 | Only Cloudflare sees visitor traffic (DPF and SCCs, as in the backend's `subprocessors.md`). Fonts and images are self-hosted (the 2022 Munich Google Fonts ruling) |
| Accessibility | European Accessibility Act (Directive (EU) 2019/882, applicable since 28 June 2025); EN 301 549; Spain Ley 11/2023 | `axe-core` with WCAG 2.2 AA tags on every page in light and dark mode, skip link, focus styles, reduced motion; `legal/accessibility` statement |
| Text and data mining opt-out | DSM Directive art. 4(3); AI Act art. 53(1)(c) obliges general-purpose model providers to respect it | One switch (`site.ai.training`) drives `robots.txt` groups, `Content-Signal: ai-train`, `/.well-known/tdmrep.json` and `<meta name="tdm-reservation">` |
| Vulnerability contact | RFC 9116; Cyber Resilience Act reporting practice | `/.well-known/security.txt` generated with a fresh `Expires`; `SECURITY.md` |
| Online dispute resolution link | Regulation (EU) 524/2013, repealed by Regulation (EU) 2024/3228 (platform closed 20 July 2025) | No ODR link; `terms` keeps consumers' forum rights |

Legal texts are templates for counsel to review, as the backend says for its own outlines. They are written for an EU (Spanish) operator; other jurisdictions need their own review.

### 8.2 Adding analytics or other optional services

1. Prefer what needs no consent: Cloudflare's zone analytics need no script and no cookie.
2. Otherwise, add the purpose to `site.consent.purposes` (and to `gpcPurposes` if it is sale, sharing or targeted advertising). The banner and the footer link appear on every page.
3. Load the service only from `onConsent("analytics", …)` in `src/core/consent/consent.ts`.
4. Self-host the script, or add its host to the CSP and a named Trusted Types policy in the Caddyfile and to `verify-dist` deliberately. Update `legal/privacy`, `legal/cookies` and the backend's `subprocessors.md`.

---

## 9. Search Engines

- One canonical URL per page, absolute, with trailing slash; duplicates redirect.
- `hreflang` for every available translation plus `x-default` (the language-negotiating `/` for the home, the default locale elsewhere), in both `<head>` and the sitemap.
- `sitemap.xml` with `lastmod` from content dates, linked from `robots.txt` and `<link rel="sitemap">`.
- Open Graph and Twitter cards with a 1200×630 image (per post: the cover, rendered to JPEG at build time).
- JSON-LD `@graph`: `Organization` and `WebSite` with stable `@id`s, `WebPage`, `BreadcrumbList`, `BlogPosting` with dates and author, `FAQPage` on the home.
- `robots` meta with `max-image-preview:large, max-snippet:-1` on indexable builds; `noindex, nofollow` and `Disallow: /` on any build without `SITE_INDEXABLE=true`.
- Semantic HTML checked at build time (one `<h1>`, `lang`, image dimensions) and accessible names checked by axe.
- Cloudflare Crawler Hints (IndexNow) notifies Bing and others when cached pages change.

---

## 10. Answer Engines and LLMs

| Signal | Purpose |
|---|---|
| `/llms.txt` | [llms.txt](https://llmstxt.org) index: name, summary, operator, links to every page in the default locale (Markdown twins where they exist), other locales under `## Optional` |
| `/llms-full.txt` | The default-locale home text, FAQ and every Markdown page in one file |
| `{page}.md` + `<link rel="alternate" type="text/markdown">` | Clean text of each post and legal page without navigation |
| `robots.txt` `Content-Signal` | Cloudflare's [content signals](https://contentsignals.org): `search`, `ai-input` (answers with links), `ai-train` |
| Crawler groups | `site.ai.search: false` blocks answer crawlers (`OAI-SearchBot`, `ChatGPT-User`, `Claude-SearchBot`, `Claude-User`, `PerplexityBot`…); `site.ai.training: false` blocks training crawlers (`GPTBot`, `ClaudeBot`, `Google-Extended`, `Applebot-Extended`, `CCBot`…) |
| TDMRep | `/.well-known/tdmrep.json` and `<meta name="tdm-reservation">` for the EU opt-out |
| Structured data and FAQ | Facts that assistants quote: who operates the site, prices or features, questions and answers |

The default (`search: true, training: true`) maximizes visibility, which is what a marketing site usually wants. Cloudflare's own "AI Crawl Control" and managed `robots.txt` must agree with `site.ai` (new zones block AI training crawlers by default); see `docs/deployment.md`.

---

## 11. Performance

| Measure | Value (example content) |
|---|---|
| JavaScript per page | 0 B (consent manager, when enabled: 1 KB gzip) |
| Home HTML + CSS, Brotli | 2.1 KB + 10.9 KB (the whole DK kit, unmodified) |
| Fonts | Hanken Grotesk 34.7 KB (variable, preloaded), IBM Plex Mono 14.9 KB (chapter numbers and data only) |
| Blog post HTML, Brotli | 2.0 KB; cover as AVIF/WebP at 640/960/1280 w with `fetchpriority="high"` |
| Container memory | ~15 MiB per replica |

- HTML is cached at the edge for 5 minutes and served stale for a day while revalidating; the browser always revalidates with `ETag`, so a deploy is visible within 5 minutes without purging.
- Hashed assets are immutable for a year and precompressed once at build time. Each release carries over the previous release's assets (those built in the last 30 days), so edge-cached HTML from before a deploy never references a deleted file.
- Speculation rules prefetch same-origin pages on hover (Chromium); cross-document view transitions (`@view-transition`) make navigation feel instant without JavaScript, disabled under `prefers-reduced-motion`.
- No render-blocking third party, no layout shift from images (dimensions are required).

---

## 12. Environments

| Environment | Host | Build variables |
|---|---|---|
| Local | `http://localhost:4321` (`pnpm dev`, or `pnpm preview` with the production Caddyfile) | defaults: not indexable, app on `http://localhost:5173` |
| Staging | `staging-www.example.com` behind Cloudflare Access | `SITE_INDEXABLE=false` |
| Production | `www.example.com`, apex redirects | `SITE_INDEXABLE=true` |

---

## 13. Testing

| Layer | Tool | Covers |
|---|---|---|
| Lint, types | Biome, `astro check` | Code rules, templates, content schemas |
| Unit | `node --test` | Consent decisions (GPC, versions, malformed storage), HTML rules |
| Build | `scripts/verify-dist.ts` | §7.2 |
| Server | `caddy validate` on the image | Caddyfile syntax |
| End to end | Playwright + axe against the real Caddy (the built image in CI), desktop and mobile | Every sitemap URL: status, canonical, one `<h1>`, WCAG 2.2 AA in light and dark, no console errors, no scripts, no third-party requests; headers, cache, redirects, 404, 405, MIME types, skip link, language switch, JSON-LD validity |

---

## 14. CI and Deploy

| Stage | Gate |
|---|---|
| Every push | `pnpm check`, indexable build with `verify-dist`; image build, `caddy validate`, container started read-only and the end-to-end suite run against it; `pnpm audit`, `zizmor` |
| Push to `main` | `release.yml` builds with the `staging` environment variables, adds the assets of the current `:staging` image, and pushes `ghcr.io/<repo>:staging` with SBOM and provenance |
| Tag `v*` | Same with `production` variables, as `ghcr.io/<repo>:vX.Y.Z` and the moving `:production`; the summary prints the digest |
| Deploy | On the VPS, set `SITE_IMAGE` to the digest and `docker compose up -d --wait` |
| Rollback | Previous digest, same command |

Content changes are releases too: a new post is a commit, a build and a digest. Cloudflare and VPS setup is in `docs/deployment.md`.

---

## 15. Decisions

| Topic | Decision |
|---|---|
| Rendering | Static Astro, no adapter, no islands |
| Hosting | Same VPS, own compose stack and tunnel, private network only |
| Hosts | `www.example.com` canonical, apex redirects in Caddy |
| Locales | `en`, `es`, all prefixed; negotiation only at `/` |
| Cookies | None. Consent manager shipped but off |
| Analytics | None by default |
| AI | Visible to search and answer engines; training allowed by default, one switch to reserve |
| Design | DK (`diseno-base`), copied unmodified and pinned by hash; Tailwind removed |
| Brand | `DK` + product wordmark, two-letter seal in a `--acp-app-*` color; icons and social image generated by `pnpm brand` |
| Dependencies | Nine dev dependencies, zero runtime dependencies |

## 16. Verification (2026-11-26)

Run in this repository with Node 26.13.1, pnpm 12.19.0, Caddy 2.11.9 and Docker:

- `pnpm check`: Biome, `astro check` (0 errors), 12 unit tests.
- `pnpm build` with `SITE_INDEXABLE=true`: 19 pages verified.
- `pnpm e2e`: 22 tests pass against Caddy on the host and against the built image running read-only with no capabilities.
- Negative check: an injected inline script and a third-party image fail both `verify-dist` and the end-to-end suite.
- The consent manager was enabled with two purposes and exercised under the production CSP: banner, accept, reload, reopen from the footer, per-purpose save, GPC forcing `personalized_ads` off, no CSP errors, no axe violations.

### DK adaptation (2026-11-27)

- `pnpm check` verifies `src/dk/` against `dk.lock`, that site CSS has no raw colors, and that it redefines no kit class (the list is read from `kit.css`); each check was seen failing on a planted violation.
- 26 end-to-end tests pass three runs in a row against Caddy, with axe in light and dark mode (reduced motion, so the kit's 120 ms transitions do not skew contrast sampling).
- Found and fixed while adapting: accent `<code>` on `surface-sunk` (4.36:1, now on `accent-soft`), the wordmark losing its accessible name when narrow, a horizontally scrolling table unreachable by keyboard, touch targets under 44/48 px on the bar, index and colophon, a fixed bar height that would clip enlarged text, and a stray separator in the wrapped kicker.
- The consent banner (enabled in a scratch build) passes axe in light and dark mode under the production CSP; Reject and Accept have equal weight.
- Not verified: a real screen reader and iOS Safari.

## 17. Future

- **RSS/Atom feed** for the blog once there is a reader for it.
- **Localized slugs** (`/es/legal/privacidad/`) with a `translationKey` in front matter if SEO in Spanish demands it.
- **Self-hosted web fonts** through Astro's font API (downloads at build time, still same-origin).
- **DK in the app.** The frontend still uses its own Tailwind tokens; adopting `diseno-base` there would make the website and the app one family.
- **Upstream to `diseno-base`:** `.btn-sm` has no touch size and `table()` leaves `.table-wrap` unfocusable when it scrolls; the site works around both locally.
