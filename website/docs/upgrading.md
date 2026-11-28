# Upgrading from upstream

This site lives in `website/` of `acpdk/obd2-diag` and was copied from `acpdk/web-boilerplate` at commit `e3b8386`. To bring in later upstream changes, apply the upstream diff to this folder:

```sh
git clone https://github.com/acpdk/web-boilerplate /tmp/web-boilerplate
git -C /tmp/web-boilerplate diff e3b8386 HEAD -- . ':!src/app' ':!src/content' ':!public' > /tmp/upstream.patch
git apply --3way --directory=website /tmp/upstream.patch
cd website && pnpm install && pnpm check && pnpm build && pnpm e2e
```

Then update the commit above. Upstream never edits `src/app/`, `src/content/` or `public/` after the first release. Read `CHANGELOG.md` for breaking changes: new `Site` fields and new core message keys surface as type errors. The core changes made here are listed in `README.md`; on a conflict, keep them.

If `deploy/Caddyfile` conflicts, keep the additions here (short legal redirects, no Spanish redirect) and take upstream's other changes.
