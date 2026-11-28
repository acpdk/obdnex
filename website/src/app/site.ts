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
    // Same operator details as acpdk.com (acpdk/web-acpdk), with the ObdNex contact address.
    legalName: "Iván Martínez Muñoz",
    taxId: "45857972C",
    address: {
      street: "Calle de Pau Claris, 162",
      postalCode: "08037",
      locality: "Eixample",
      region: "Barcelona",
      country: "ES",
    },
    email: "obdnex@acpdk.com",
  },
  supervisoryAuthority: { name: "Agencia Española de Protección de Datos", url: "https://www.aepd.es" },
  securityContact: "obdnex@acpdk.com",
  privacyPolicyVersion: "2026-11-28",
  ai: { search: true, training: false },
  consent: { purposes: [], gpcPurposes: [] },
  sameAs: ["https://acpdk.com", "https://www.linkedin.com/in/acpdk"],
  links: {
    developer: { name: "acpdk", url: "https://acpdk.com" },
    // Patreon: add the page URL here to show the support buttons. acpdk.com has none yet.
  },
};
