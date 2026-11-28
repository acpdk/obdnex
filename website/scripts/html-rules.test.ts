import assert from "node:assert/strict";
import { test } from "node:test";
import { internalLinks, parse, securityProblems, seoProblems } from "./html-rules.ts";

const page = (head: string, body: string) =>
  `<!doctype html><html lang="en"><head>${head}</head><body>${body}</body></html>`;
const seoHead =
  '<title>A</title><meta name="description" content="Description"><link rel="canonical" href="https://www.example.com/en/">';

test("a clean page has no problems", () => {
  const html = page(
    `${seoHead}<link rel="stylesheet" href="/_astro/a.css"><script type="module" src="/_astro/a.js"></script><script type="application/ld+json">{"a":"\\u003c/script>"}</script>`,
    '<h1>Title</h1><img src="/a.png" alt="" width="1" height="1"><a href="https://app.example.com/">App</a>',
  );
  assert.deepEqual(securityProblems(parse(html)), []);
  assert.deepEqual(seoProblems(parse(html)), []);
});

test("inline scripts, styles and handlers are reported", () => {
  const html = page(
    "<style>a{}</style><script>alert(1)</script>",
    '<a href="javascript:void 0" onclick="x()" style="color:red">x</a>',
  );
  assert.deepEqual(securityProblems(parse(html)), [
    "<style> element is blocked by the CSP",
    "inline <script> is blocked by the CSP",
    "javascript: URL on <a>",
    "event handler onclick on <a> is blocked by the CSP",
    "style attribute on <a> is blocked by the CSP",
  ]);
});

test("third-party resources are reported, outbound links are not", () => {
  const html = page(
    '<link rel="stylesheet" href="https://fonts.example.net/a.css"><script src="//cdn.example.net/a.js"></script>',
    '<img srcset="/a.png 1x, https://img.example.net/b.png 2x" alt="" width="1" height="1"><a href="https://example.net/">x</a>',
  );
  assert.deepEqual(securityProblems(parse(html)), [
    "third-party resource https://fonts.example.net/a.css",
    "third-party resource //cdn.example.net/a.js",
    "third-party resource https://img.example.net/b.png",
  ]);
});

test("missing SEO basics are reported unless the page is noindex", () => {
  const html = page("", '<h1>a</h1><h1>b</h1><img src="/a.png">');
  assert.deepEqual(seoProblems(parse(html)), [
    "needs exactly one <title>",
    "needs exactly one <h1>",
    "missing meta description",
    "missing absolute canonical URL",
    '<img src="/a.png"> has no alt',
    '<img src="/a.png"> has no width and height',
  ]);
  assert.deepEqual(seoProblems(parse(page('<meta name="robots" content="noindex">', ""))), []);
});

test("an inline SVG title does not count as a second page title", () => {
  const html = page(seoHead, '<h1>Title</h1><svg role="img"><title>Logo</title></svg>');
  assert.deepEqual(seoProblems(parse(html)), []);
});

test("internal links drop fragments and queries", () => {
  const html = page("", '<a href="/en/blog/?page=2#top">x</a><a href="#main">y</a><a href="mailto:a@b.c">z</a>');
  assert.deepEqual(internalLinks(parse(html)), ["/en/blog/"]);
});
