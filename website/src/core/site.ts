import type tokens from "#src/dk/tokens.json";

export type AppColor = keyof (typeof tokens)["apps"];

export interface Brand {
  product: string;
  /** Word before the product name in the wordmark, such as "DK". Empty for a standalone brand. */
  prefix: string;
  seal: string;
  /** Optional line icon drawn in the seal instead of the two letters: stroked paths on a 24×24 grid. */
  glyph?: readonly string[];
  color: AppColor;
}

export interface PostalAddress {
  street: string;
  postalCode: string;
  locality: string;
  region: string;
  country: string;
}

export interface Organization {
  legalName: string;
  taxId?: string;
  registry?: string;
  address?: PostalAddress;
  email: string;
  phone?: string;
}

export interface AiPolicy {
  search: boolean;
  training: boolean;
}

export interface ConsentPolicy {
  purposes: readonly string[];
  gpcPurposes: readonly string[];
}

export interface Site {
  brand: Brand;
  organization: Organization;
  supervisoryAuthority: { name: string; url: string };
  securityContact: string;
  privacyPolicyVersion: string;
  ai: AiPolicy;
  consent: ConsentPolicy;
  sameAs: readonly string[];
  links: {
    /** The developer's own website. */
    developer?: { name: string; url: string };
    patreon?: string;
    /** Store listing; while empty the site says the app is coming soon. */
    googlePlay?: string;
  };
}
