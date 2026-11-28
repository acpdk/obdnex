import type { APIRoute } from "astro";
import { site } from "#src/app/site.ts";

export const GET: APIRoute = () => Response.json([{ location: "/", "tdm-reservation": site.ai.training ? 0 : 1 }]);
