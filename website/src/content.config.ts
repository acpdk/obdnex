import { defineCollection } from "astro:content";
import { glob } from "astro/loaders";
import { z } from "astro/zod";

const legal = defineCollection({
  loader: glob({ base: "./src/content/legal", pattern: "*/*.md" }),
  schema: z.strictObject({
    title: z.string().min(1).max(70),
    description: z.string().min(50).max(160),
    updated: z.coerce.date(),
  }),
});

export const collections = { legal };
