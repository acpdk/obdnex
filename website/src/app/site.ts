import type { Site } from "#src/core/site.ts";

export const site: Site = {
  brand: {
    product: "ObdNex",
    prefix: "",
    seal: "On",
    // The gauge from the app's launcher icon.
    glyph: ["M4.7 15.8A8 8 0 1 1 19.3 15.8", "M12 12.5 16.2 8.3"],
    color: "auth",
  },
  organization: {
    // Same operator details as acpdk.com.
    legalName: "ACPDK",
    email: "obdnex@acpdk.com",
  },
  supervisoryAuthority: { name: "Agencia Española de Protección de Datos", url: "https://www.aepd.es" },
  securityContact: "obdnex@acpdk.com",
  privacyPolicyVersion: "2026-11-28",
  ai: { search: true, training: false },
  consent: { purposes: [], gpcPurposes: [] },
  sameAs: [
    "https://acpdk.com",
    "https://github.com/acpdk",
    "https://twitter.com/acpdk",
    "https://linkedin.com/in/acpdk",
  ],
  links: {
    developer: { name: "acpdk", url: "https://acpdk.com" },
    patreon: "https://www.patreon.com/acpdk",
  },
};
