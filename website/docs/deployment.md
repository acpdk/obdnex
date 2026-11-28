# Deployment

The website runs on the backend's VPS as its own compose stack (`deploy/compose.yaml`, project `website`):

- `site` ×2: Caddy serving the built site, read-only, 64 MiB each.
- `cloudflared` ×2: a Cloudflare Tunnel that publishes `www.example.com` and `example.com`. The VPS opens no port.

The stack uses only its private `tunnel` network. It does not join `backend_edge` and never reaches the API.

## Environments

| Environment | Host | Image | Variables (GitHub environment) |
|---|---|---|---|
| Staging | `staging-www.example.com` behind Cloudflare Access | `ghcr.io/<repo>:staging` | `SITE_ORIGIN`, `APP_ORIGIN`, `SITE_INDEXABLE=false` |
| Production | `www.example.com` (apex redirects) | `ghcr.io/<repo>:vX.Y.Z` | `SITE_ORIGIN`, `APP_ORIGIN`, `SITE_INDEXABLE=true` |

`SITE_INDEXABLE` defaults to `false`: a build without it is `noindex` and its `robots.txt` disallows everything.

## First deploy

On the VPS (Debian 13, hardened by the backend's `deploy/host/bootstrap.sh`):

```sh
git clone <website repository> /opt/website && cd /opt/website/deploy
cf="docker run --rm -it --user $(id -u):$(id -g) -e HOME=/cf -v $HOME/.cloudflared:/cf/.cloudflared cloudflare/cloudflared:2026.11.2"
$cf tunnel create website
$cf tunnel route dns website www.example.com
$cf tunnel route dns website example.com
cp ~/.cloudflared/<tunnel-id>.json secrets/cloudflared_credentials.json
chmod 0700 secrets && chmod 0444 secrets/cloudflared_credentials.json
cp .env.example .env
```

Then put the tunnel id and hosts in `cloudflared/config.yaml`, set `SITE_IMAGE`, `SITE_HOST` and `APEX_HOST` in `.env`, and start:

```sh
docker compose --env-file .env up -d --wait
```

## Cloudflare

Zone settings for the website hosts:

| Setting | Value | Why |
|---|---|---|
| SSL/TLS | Full; minimum TLS 1.2 (1.3 preferred); Always Use HTTPS | TLS ends at the edge; the tunnel is encrypted |
| HSTS | `max-age=63072000; includeSubDomains; preload` | Same as the app hosts |
| 0-RTT | Off | Same as the backend |
| Cache rule | Hostname `www.example.com`: eligible for cache, edge TTL "use cache-control header if present", browser TTL "respect origin" | Caches HTML for 5 minutes (`CDN-Cache-Control`) and assets for a year; `/` is `no-store` and never cached |
| Crawler Hints | On | IndexNow notifications when pages change |
| Email Address Obfuscation | Off | Injects an inline script that the CSP blocks |
| Rocket Loader, Zaraz, automatic Web Analytics (RUM) | Off | They inject scripts; the site promises none |
| Bot Fight Mode | Off for these hosts, or JavaScript detections off | JavaScript detections inject an inline script; WAF managed rules and rate limiting protect a static site |
| AI Crawl Control / managed `robots.txt` | Match `site.ai` in `src/app/site.ts` | New zones block AI training crawlers by default, which overrides the site's own `robots.txt` |
| WAF | Managed rules on; rate limiting rule (e.g. 100 requests per 10 s per IP) | First layer; Caddy rejects every method except `GET` and `HEAD` |

Staging: put the staging host behind a Cloudflare Access application, as the backend does for `admin` and `ssh`.

## Release

```sh
git tag v1.2.0
git push origin v1.2.0
```

The release job prints `SITE_IMAGE=ghcr.io/<repo>@sha256:...`. On the VPS:

```sh
cd /opt/website/deploy
sed -i "s|^SITE_IMAGE=.*|SITE_IMAGE=ghcr.io/<repo>@sha256:...|" .env
docker compose --env-file .env up -d --wait
```

The release job copies the hashed assets of the previous image for that environment (`:production` or `:staging`) into the new one, dropping those not rebuilt in 30 days, so HTML still cached at the edge never points at a missing stylesheet or image. Pages refresh at the edge within 5 minutes. Purge the cache in the dashboard only for urgent corrections (a legal text, a wrong price).

## Yearly rebuild

`/.well-known/security.txt` gets an `Expires` date one year after the build. Release at least once a year (any tag) so it never expires, and check the date after long quiet periods.

## Rollback

Set `SITE_IMAGE` to the previous digest and run the same command.

## Search consoles

Verify the domain in Google Search Console and Bing Webmaster Tools with a DNS TXT record (no verification file or meta tag needed), and submit `https://www.example.com/sitemap.xml`.
