import { readFileSync } from "node:fs";
import { chromium } from "@playwright/test";
import { en } from "#src/app/messages/en.ts";
import { site } from "#src/app/site.ts";

const dk = new URL("../src/dk/", import.meta.url);
const pub = new URL("../public/", import.meta.url);
const read = (path: string) => readFileSync(new URL(path, dk));
const font = (file: string) => `url("data:font/woff2;base64,${read(`fonts/${file}`).toString("base64")}")`;
const css = [
  read("tokens.css").toString(),
  read("kit/kit.css")
    .toString()
    .replace('url("../fonts/hanken-grotesk.woff2")', font("hanken-grotesk.woff2"))
    .replace('url("../fonts/ibm-plex-mono-500.woff2")', font("ibm-plex-mono-500.woff2")),
  `body { overflow: visible; }
   .icon { display: grid; place-items: center; width: 100vw; height: 100vh; }
   .icon.filled { background: var(--acp-bg); }
   .og { width: 1200px; height: 630px; padding: 72px 80px; display: grid; align-content: space-between; background: var(--acp-bg); border-bottom: 8px solid var(--app); }
   .og .wm { font-size: 34px; gap: 16px; }
   .og h1 { max-width: 15ch; font-size: 80px; font-weight: 650; line-height: 1.04; letter-spacing: -0.035em; }
   .og h1 em { font-style: normal; color: var(--acp-accent); }
   .og p { max-width: 640px; color: var(--acp-text-muted); font-size: 26px; }
   .og { position: relative; }
   .og .shot { position: absolute; right: 80px; top: 64px; width: 300px; border: 6px solid var(--acp-surface-sunk); border-radius: 32px; box-shadow: var(--acp-edge); }`,
].join("\n");

const screenshot = `data:image/png;base64,${readFileSync(new URL("../src/assets/screens/live-cards.png", import.meta.url)).toString("base64")}`;
const { product, prefix, seal, glyph, color } = site.brand;
const sealContent =
  glyph === undefined
    ? seal
    : `<svg viewBox="0 0 24 24" style="width:calc(var(--s) * 0.62);height:calc(var(--s) * 0.62)" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">${glyph.map((d) => `<path d="${d}"/>`).join("")}</svg>`;
const accentAt = en.product_hero_title.lastIndexOf(en.product_hero_accent);
const title =
  accentAt > 0
    ? `${en.product_hero_title.slice(0, accentAt)}<em>${en.product_hero_title.slice(accentAt)}</em>`
    : en.product_hero_title;
const page = (body: string) =>
  `<!doctype html><html data-theme="light" style="--app: var(--acp-app-${color})"><head><style>${css}</style></head><body>${body}</body></html>`;
const sealIcon = (size: number, filled: boolean) =>
  page(
    `<div class="icon${filled ? " filled" : ""}"><span class="seal" style="--s:${Math.round(size * (filled ? 0.72 : 1))}px">${sealContent}</span></div>`,
  );

const browser = await chromium.launch();
const shot = async (width: number, height: number, html: string, file: string, omitBackground: boolean) => {
  const tab = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: 1 });
  await tab.setContent(html);
  await tab.evaluate(() => document.fonts.ready);
  await tab.screenshot({ path: new URL(file, pub).pathname, omitBackground });
  await tab.close();
};

await shot(32, 32, sealIcon(32, false), "favicon-32.png", true);
await shot(192, 192, sealIcon(192, false), "icon-192.png", true);
await shot(512, 512, sealIcon(512, false), "icon-512.png", true);
await shot(180, 180, sealIcon(180, true), "apple-touch-icon.png", false);
await shot(
  1200,
  630,
  page(
    `<div class="og"><span class="wm"><span class="seal" style="--s:56px">${sealContent}</span><span>${prefix === "" ? "" : `${prefix} `}<b>${product}</b></span></span><div><h1>${title}</h1></div><img class="shot" src="${screenshot}" alt=""><p>${en.product_kicker.join(" · ")}</p></div>`,
  ),
  "og.png",
  false,
);
await browser.close();
process.stdout.write("Brand assets written to public/\n");
