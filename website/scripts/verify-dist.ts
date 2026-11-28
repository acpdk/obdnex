import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative } from "node:path";
import { fileURLToPath } from "node:url";
import { gzipSync } from "node:zlib";
import {
  internalLinks,
  type Page,
  parse,
  scriptUrls,
  securityProblems,
  seoProblems,
  stylesheetUrls,
} from "./html-rules.ts";

const BUDGET = { html: 40 * 1024, js: 20 * 1024, css: 20 * 1024 };
const root = fileURLToPath(new URL("../dist/", import.meta.url));
const problems: string[] = [];

const gzipped = (path: string) => gzipSync(readFileSync(path)).length;
const fileFor = (urlPath: string) =>
  join(root, decodeURIComponent(urlPath.endsWith("/") ? `${urlPath}index.html` : urlPath));

function exists(urlPath: string): boolean {
  const file = fileFor(urlPath);
  return existsSync(file) && statSync(file).isFile();
}

function budget(page: string, kind: keyof typeof BUDGET, bytes: number): void {
  if (bytes > BUDGET[kind]) {
    problems.push(`${page}: ${kind} is ${(bytes / 1024).toFixed(1)} KB gzip, budget ${BUDGET[kind] / 1024} KB`);
  }
}

const pages = new Map<string, Page>();
for (const entry of readdirSync(root, { recursive: true, withFileTypes: true })) {
  if (entry.isFile() && entry.name.endsWith(".html")) {
    const path = join(entry.parentPath, entry.name);
    pages.set(`/${relative(root, path)}`, parse(readFileSync(path, "utf8")));
    budget(`/${relative(root, path)}`, "html", gzipped(path));
  }
}

for (const [name, page] of pages) {
  const report = (problem: string) => problems.push(`${name}: ${problem}`);
  securityProblems(page).forEach(report);
  seoProblems(page).forEach(report);
  for (const link of internalLinks(page)) {
    if (!exists(link)) {
      report(`broken link ${link}`);
    }
  }
  const assets = (urls: string[]) => urls.filter(exists).reduce((total, url) => total + gzipped(fileFor(url)), 0);
  budget(name, "js", assets(scriptUrls(page)));
  budget(name, "css", assets(stylesheetUrls(page)));
}

const sitemap = readFileSync(join(root, "sitemap.xml"), "utf8");
const locations = new Set([...sitemap.matchAll(/<loc>([^<]+)<\/loc>/g)].map((match) => match[1] ?? ""));
for (const location of locations) {
  if (!exists(new URL(location).pathname)) {
    problems.push(`sitemap.xml: ${location} has no page`);
  }
}
for (const [name, page] of pages) {
  if (!page.noindex && page.canonical !== undefined && !locations.has(page.canonical)) {
    problems.push(`${name}: indexable page missing from sitemap.xml (${page.canonical})`);
  }
}

for (const required of ["robots.txt", "sitemap.xml", "llms.txt", ".well-known/security.txt"]) {
  if (!existsSync(join(root, required))) {
    problems.push(`missing /${required}`);
  }
}

if (problems.length > 0) {
  process.stderr.write(`${problems.join("\n")}\n`);
  process.exitCode = 1;
} else {
  process.stdout.write(`Verified ${pages.size} pages: CSP-safe, same-origin resources, SEO basics, links, budgets\n`);
}
