import type { APIRoute } from "astro";

export const GET: APIRoute = () =>
  Response.json(
    {
      prefetch: [
        {
          where: { and: [{ href_matches: "/*" }, { not: { href_matches: "/*.md" } }] },
          eagerness: "moderate",
        },
      ],
    },
    { headers: { "Content-Type": "application/speculationrules+json" } },
  );
