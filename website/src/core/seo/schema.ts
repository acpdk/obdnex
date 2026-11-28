import { site } from "#src/app/site.ts";
import { siteName } from "#src/core/brand.ts";
import type { Locale } from "#src/core/i18n/locales.ts";

type Thing = Record<string, unknown>;

export interface Crumb {
  name: string;
  path: string;
}

const id = (origin: URL, fragment: string) => `${origin.origin}/#${fragment}`;

export function organization(origin: URL): Thing {
  const { organization: org } = site;
  return {
    "@type": "Organization",
    "@id": id(origin, "organization"),
    name: siteName,
    legalName: org.legalName,
    url: origin.origin,
    logo: new URL("/icon-512.png", origin).href,
    email: org.email,
    ...(org.taxId === undefined ? {} : { taxID: org.taxId }),
    ...(org.address === undefined
      ? {}
      : {
          address: {
            "@type": "PostalAddress",
            streetAddress: org.address.street,
            postalCode: org.address.postalCode,
            addressLocality: org.address.locality,
            addressRegion: org.address.region,
            addressCountry: org.address.country,
          },
        }),
    ...(site.sameAs.length > 0 ? { sameAs: site.sameAs } : {}),
  };
}

export function website(origin: URL, locale: Locale): Thing {
  return {
    "@type": "WebSite",
    "@id": id(origin, "website"),
    name: siteName,
    url: origin.origin,
    inLanguage: locale,
    publisher: { "@id": id(origin, "organization") },
  };
}

export function webPage(origin: URL, page: { url: string; name: string; description: string; locale: Locale }): Thing {
  return {
    "@type": "WebPage",
    "@id": `${page.url}#webpage`,
    url: page.url,
    name: page.name,
    description: page.description,
    inLanguage: page.locale,
    isPartOf: { "@id": id(origin, "website") },
  };
}

export function breadcrumbs(origin: URL, crumbs: readonly Crumb[]): Thing {
  return {
    "@type": "BreadcrumbList",
    itemListElement: crumbs.map((crumb, index) => ({
      "@type": "ListItem",
      position: index + 1,
      name: crumb.name,
      item: new URL(crumb.path, origin).href,
    })),
  };
}

export function blogPosting(
  origin: URL,
  post: {
    url: string;
    title: string;
    description: string;
    locale: Locale;
    author: string;
    published: Date;
    modified: Date;
    image: string;
  },
): Thing {
  return {
    "@type": "BlogPosting",
    "@id": `${post.url}#article`,
    mainEntityOfPage: post.url,
    headline: post.title,
    description: post.description,
    inLanguage: post.locale,
    author: { "@type": "Person", name: post.author },
    publisher: { "@id": id(origin, "organization") },
    datePublished: post.published.toISOString(),
    dateModified: post.modified.toISOString(),
    image: post.image,
  };
}

export function faqPage(url: string, items: readonly { question: string; answer: string }[]): Thing {
  return {
    "@type": "FAQPage",
    "@id": `${url}#faq`,
    mainEntity: items.map((item) => ({
      "@type": "Question",
      name: item.question,
      acceptedAnswer: { "@type": "Answer", text: item.answer },
    })),
  };
}

export function serialize(graph: readonly Thing[]): string {
  return JSON.stringify({ "@context": "https://schema.org", "@graph": graph }).replace(/</g, "\\u003c");
}

export function mobileApplication(
  origin: URL,
  app: { name: string; description: string; locale: string; features: readonly string[]; store?: string },
): Thing {
  return {
    "@type": "MobileApplication",
    "@id": id(origin, "app"),
    name: app.name,
    description: app.description,
    operatingSystem: "Android",
    applicationCategory: "UtilitiesApplication",
    applicationSubCategory: "Car diagnostics",
    inLanguage: app.locale,
    featureList: app.features,
    image: new URL("/icon-512.png", origin).href,
    offers: { "@type": "Offer", price: "0", priceCurrency: "EUR" },
    author: { "@id": id(origin, "organization") },
    ...(app.store === undefined ? {} : { installUrl: app.store, downloadUrl: app.store }),
  };
}
