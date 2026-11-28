import type { APIRoute, GetStaticPaths } from "astro";
import { legalPages } from "#src/core/content/entries.ts";

export const getStaticPaths = (async () =>
  (await legalPages()).map((page) => ({
    params: { locale: page.locale, slug: page.slug },
    props: { title: page.entry.data.title, body: page.entry.body ?? "" },
  }))) satisfies GetStaticPaths;

export const GET: APIRoute = ({ props }) =>
  new Response(`# ${props.title}\n\n${props.body.trim()}\n`, {
    headers: { "Content-Type": "text/markdown; charset=utf-8" },
  });
