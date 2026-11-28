import { type Choice, type ConsentPolicy, type ConsentState, decide, resolve } from "./consent-state.ts";

const STORAGE_KEY = "consent";
const EVENT = "consentchange";

declare global {
  interface Navigator {
    globalPrivacyControl?: boolean;
  }
}

function read(): unknown {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw === null ? null : JSON.parse(raw);
  } catch {
    return null;
  }
}

function write(choice: Choice): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(choice));
  } catch {
    return;
  }
}

function policyFrom(element: HTMLElement): ConsentPolicy {
  return {
    version: element.dataset.version ?? "",
    purposes: (element.dataset.purposes ?? "").split(" ").filter(Boolean),
    gpcPurposes: (element.dataset.gpcPurposes ?? "").split(" ").filter(Boolean),
  };
}

let current: ConsentState = { granted: {}, blocked: [], prompt: false };

export function onConsent(purpose: string, callback: () => void): void {
  if (current.granted[purpose] === true) {
    callback();
    return;
  }
  const listener = () => {
    if (current.granted[purpose] === true) {
      window.removeEventListener(EVENT, listener);
      callback();
    }
  };
  window.addEventListener(EVENT, listener);
}

function render(banner: HTMLElement, state: ConsentState): void {
  for (const input of banner.querySelectorAll<HTMLInputElement>("input[name=purpose]")) {
    input.checked = state.granted[input.value] === true;
    input.disabled = state.blocked.includes(input.value);
  }
  banner.querySelector<HTMLElement>("[data-consent-gpc]")?.toggleAttribute("hidden", state.blocked.length === 0);
}

function start(banner: HTMLElement): void {
  const policy = policyFrom(banner);
  const gpc = navigator.globalPrivacyControl === true;
  current = resolve(policy, gpc, read());
  render(banner, current);
  banner.hidden = !current.prompt;

  const apply = (requested: Record<string, boolean>) => {
    const choice = decide(policy, gpc, requested);
    write(choice);
    const withdrawn = Object.keys(current.granted).some(
      (purpose) => current.granted[purpose] && !choice.granted[purpose],
    );
    if (withdrawn) {
      location.reload();
      return;
    }
    current = resolve(policy, gpc, choice);
    render(banner, current);
    banner.hidden = true;
    window.dispatchEvent(new CustomEvent(EVENT));
  };
  const all = (granted: boolean) => Object.fromEntries(policy.purposes.map((purpose) => [purpose, granted]));

  banner.querySelector("[data-consent-accept]")?.addEventListener("click", () => apply(all(true)));
  banner.querySelector("[data-consent-reject]")?.addEventListener("click", () => apply(all(false)));
  banner.querySelector("form")?.addEventListener("submit", (event) => {
    event.preventDefault();
    const checked = new FormData(event.currentTarget as HTMLFormElement).getAll("purpose");
    apply(Object.fromEntries(policy.purposes.map((purpose) => [purpose, checked.includes(purpose)])));
  });
  for (const opener of document.querySelectorAll("[data-consent-open]")) {
    opener.addEventListener("click", () => {
      banner.hidden = false;
      banner.querySelector<HTMLElement>("h2")?.focus();
    });
  }
}

const banner = document.getElementById("consent");
if (banner !== null) {
  start(banner);
}
