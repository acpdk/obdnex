export interface Tag {
  name: string;
  attrs: Map<string, string>;
}

export interface Page {
  tags: Tag[];
  noindex: boolean;
  canonical: string | undefined;
}

const TAG = /<([a-zA-Z][a-zA-Z0-9-]*)((?:\s+[^\s=/>]+(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+))?)*)\s*\/?>/g;
const ATTR = /([^\s=/>]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+)))?/g;
const RESOURCE_RELS = new Set(["stylesheet", "preload", "modulepreload", "icon", "apple-touch-icon", "manifest"]);

export function parse(html: string): Page {
  const tags = [...html.matchAll(TAG)].map((match) => ({
    name: (match[1] ?? "").toLowerCase(),
    attrs: new Map(
      [...(match[2] ?? "").matchAll(ATTR)].map((attr) => [
        (attr[1] ?? "").toLowerCase(),
        attr[2] ?? attr[3] ?? attr[4] ?? "",
      ]),
    ),
  }));
  const robots = tags.find((tag) => tag.name === "meta" && tag.attrs.get("name") === "robots")?.attrs.get("content");
  const canonical = tags.find((tag) => tag.name === "link" && tag.attrs.get("rel") === "canonical")?.attrs.get("href");
  return { tags, noindex: robots?.includes("noindex") ?? false, canonical };
}

const isSameOrigin = (url: string) => url.startsWith("/") && !url.startsWith("//");

function srcsetUrls(value: string): string[] {
  return value
    .split(",")
    .map((candidate) => candidate.trim().split(/\s+/)[0] ?? "")
    .filter(Boolean);
}

export function resourceUrls(page: Page): string[] {
  return page.tags.flatMap((tag) => {
    const src = tag.attrs.get("src");
    const srcset = tag.attrs.get("srcset");
    const urls = [
      ...(src !== undefined && tag.name !== "a" ? [src] : []),
      ...(srcset === undefined ? [] : srcsetUrls(srcset)),
    ];
    const rel = tag.attrs.get("rel")?.split(/\s+/) ?? [];
    if (tag.name === "link" && rel.some((value) => RESOURCE_RELS.has(value))) {
      urls.push(tag.attrs.get("href") ?? "");
    }
    return urls;
  });
}

export function securityProblems(page: Page): string[] {
  const problems: string[] = [];
  for (const tag of page.tags) {
    if (tag.name === "script" && !tag.attrs.has("src") && tag.attrs.get("type") !== "application/ld+json") {
      problems.push("inline <script> is blocked by the CSP");
    }
    if (tag.name === "style") {
      problems.push("<style> element is blocked by the CSP");
    }
    if (tag.name === "iframe" || tag.name === "object" || tag.name === "embed") {
      problems.push(`<${tag.name}> is not allowed`);
    }
    for (const [name, value] of tag.attrs) {
      if (name === "style") {
        problems.push(`style attribute on <${tag.name}> is blocked by the CSP`);
      }
      if (name.startsWith("on")) {
        problems.push(`event handler ${name} on <${tag.name}> is blocked by the CSP`);
      }
      if (/^\s*javascript:/i.test(value)) {
        problems.push(`javascript: URL on <${tag.name}>`);
      }
    }
  }
  for (const url of resourceUrls(page)) {
    if (!isSameOrigin(url)) {
      problems.push(`third-party resource ${url}`);
    }
  }
  return problems;
}

export function seoProblems(page: Page): string[] {
  if (page.noindex) {
    return [];
  }
  const problems: string[] = [];
  const body = page.tags.findIndex((tag) => tag.name === "body");
  const head = body === -1 ? page.tags : page.tags.slice(0, body);
  const count = (name: string, tags = page.tags) => tags.filter((tag) => tag.name === name).length;
  const html = page.tags.find((tag) => tag.name === "html");
  if (!html?.attrs.get("lang")) {
    problems.push("missing <html lang>");
  }
  if (count("title", head) !== 1) {
    problems.push("needs exactly one <title>");
  }
  if (count("h1") !== 1) {
    problems.push("needs exactly one <h1>");
  }
  const description = head.find((tag) => tag.name === "meta" && tag.attrs.get("name") === "description");
  if (!description?.attrs.get("content")) {
    problems.push("missing meta description");
  }
  if (page.canonical === undefined || !/^https?:\/\//.test(page.canonical)) {
    problems.push("missing absolute canonical URL");
  }
  for (const img of page.tags.filter((tag) => tag.name === "img")) {
    if (!img.attrs.has("alt")) {
      problems.push(`<img src="${img.attrs.get("src")}"> has no alt`);
    }
    if (!img.attrs.has("width") || !img.attrs.has("height")) {
      problems.push(`<img src="${img.attrs.get("src")}"> has no width and height`);
    }
  }
  return problems;
}

export function internalLinks(page: Page): string[] {
  return page.tags
    .filter((tag) => tag.name === "a")
    .map((tag) => tag.attrs.get("href") ?? "")
    .filter(isSameOrigin)
    .map((href) => href.replace(/[?#].*$/, ""));
}

export function scriptUrls(page: Page): string[] {
  return page.tags.flatMap((tag) => {
    const src = tag.attrs.get("src");
    return tag.name === "script" && src !== undefined ? [src] : [];
  });
}

export function stylesheetUrls(page: Page): string[] {
  return page.tags.flatMap((tag) =>
    tag.name === "link" && tag.attrs.get("rel") === "stylesheet" ? [tag.attrs.get("href") ?? ""] : [],
  );
}
