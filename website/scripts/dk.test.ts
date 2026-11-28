import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

const src = fileURLToPath(new URL("../src/", import.meta.url));
const dk = join(src, "dk");

function topLevelClasses(css: string): string[] {
  const selectors = css
    .replace(/\/\*[\s\S]*?\*\//g, "")
    .split("{")
    .slice(0, -1)
    .map((chunk) => chunk.slice(Math.max(chunk.lastIndexOf("}"), chunk.lastIndexOf(";")) + 1).trim())
    .filter((selector) => !selector.startsWith("@"));
  return selectors.flatMap((selector) =>
    selector.split(",").flatMap((part) => {
      const match = /^\.([a-z][\w-]*)/.exec(part.trim());
      return match?.[1] === undefined ? [] : [match[1]];
    }),
  );
}

function ownCss(): { file: string; css: string }[] {
  return readdirSync(src, { recursive: true, withFileTypes: true })
    .filter((entry) => entry.isFile() && entry.name.endsWith(".css") && !join(entry.parentPath).startsWith(dk))
    .map((entry) => {
      const file = join(entry.parentPath, entry.name);
      return { file, css: readFileSync(file, "utf8") };
    });
}

test("the design system copy matches dk.lock", () => {
  const lines = readFileSync(join(dk, "dk.lock"), "utf8")
    .split("\n")
    .filter((line) => line !== "" && !line.startsWith("#"));
  assert.ok(lines.length > 0);
  for (const line of lines) {
    const [hash, path] = line.split(/\s+/);
    assert.equal(
      createHash("sha256")
        .update(readFileSync(join(dk, path ?? "")))
        .digest("hex"),
      hash,
      path ?? "",
    );
  }
});

test("site styles use design tokens, not raw colors", () => {
  for (const { file, css } of ownCss()) {
    const raw = css.match(/#[0-9a-fA-F]{3,8}\b|\b(?:rgb|rgba|hsl|hsla|oklch)\(/g) ?? [];
    assert.deepEqual(raw, [], file);
  }
});

test("site styles never redefine a kit component", () => {
  const kit = new Set(topLevelClasses(readFileSync(join(dk, "kit/kit.css"), "utf8")));
  for (const { file, css } of ownCss()) {
    const clashes = [...new Set(topLevelClasses(css))].filter((name) => kit.has(name));
    assert.deepEqual(clashes, [], file);
  }
});
