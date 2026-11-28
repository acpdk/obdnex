export interface ConsentPolicy {
  version: string;
  purposes: readonly string[];
  gpcPurposes: readonly string[];
}

export interface Choice {
  version: string;
  granted: Record<string, boolean>;
}

export interface ConsentState {
  granted: Record<string, boolean>;
  blocked: readonly string[];
  prompt: boolean;
}

function isChoice(value: unknown): value is Choice {
  if (typeof value !== "object" || value === null) {
    return false;
  }
  const { version, granted } = value as Record<string, unknown>;
  return (
    typeof version === "string" &&
    typeof granted === "object" &&
    granted !== null &&
    Object.values(granted).every((flag) => typeof flag === "boolean")
  );
}

export function blockedPurposes(policy: ConsentPolicy, gpc: boolean): string[] {
  return gpc ? policy.purposes.filter((purpose) => policy.gpcPurposes.includes(purpose)) : [];
}

export function decide(policy: ConsentPolicy, gpc: boolean, requested: Record<string, boolean>): Choice {
  const blocked = blockedPurposes(policy, gpc);
  return {
    version: policy.version,
    granted: Object.fromEntries(
      policy.purposes.map((purpose) => [purpose, requested[purpose] === true && !blocked.includes(purpose)]),
    ),
  };
}

export function resolve(policy: ConsentPolicy, gpc: boolean, stored: unknown): ConsentState {
  const blocked = blockedPurposes(policy, gpc);
  const choice = isChoice(stored) && stored.version === policy.version ? stored : undefined;
  const granted = decide(policy, gpc, choice?.granted ?? {}).granted;
  const open = policy.purposes.some((purpose) => !blocked.includes(purpose));
  return { granted, blocked, prompt: choice === undefined && open };
}
