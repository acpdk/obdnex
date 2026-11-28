import { satteri } from "@astrojs/markdown-satteri";
import { defineConfig, envField } from "astro/config";
import { dkTables } from "./src/core/content/dk-tables.ts";

export default defineConfig({
  site: process.env.SITE_ORIGIN ?? "http://localhost:4321",
  output: "static",
  trailingSlash: "always",
  build: { format: "directory", inlineStylesheets: "never" },
  compressHTML: true,
  devToolbar: { enabled: false },
  prefetch: false,
  markdown: { processor: satteri({ hastPlugins: [dkTables] }) },
  env: {
    schema: {
      APP_ORIGIN: envField.string({ context: "server", access: "public", url: true, default: "http://localhost:5173" }),
      SITE_INDEXABLE: envField.boolean({ context: "server", access: "public", default: false }),
    },
    validateSecrets: true,
  },
  vite: {
    build: { assetsInlineLimit: 0 },
  },
});
