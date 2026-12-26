/** Exact WinINET values touched by the app. Values may be absent in the registry. */
export type ProxyValue = { kind: "DWord" | "String" | "ExpandString"; value: number | string } | null;
export type ProxySnapshot = Record<"ProxyEnable" | "ProxyServer" | "ProxyOverride" | "AutoConfigURL", ProxyValue>;

export interface ProxyBackend {
  read(): Promise<ProxySnapshot>;
  /** Compare current values with allowed snapshots before modifying anything. */
  replace(expected: ProxySnapshot[], desired: ProxySnapshot): Promise<boolean>;
}

/** Own only changes we made; preserve an external tool's newer proxy settings. */
export class ProxyOwner {
  private previous: ProxySnapshot | null = null;
  private applied: ProxySnapshot | null = null;
  private partial = false;
  constructor(private readonly backend: ProxyBackend, private readonly target: ProxySnapshot) {}

  get owned(): boolean { return this.previous !== null; }

  async enable(): Promise<void> {
    if (this.previous && this.applied) {
      const current = await this.backend.read();
      if (Object.keys(this.applied).every((name) => {
        const key = name as keyof ProxySnapshot;
        return sameValue(current[key], this.applied![key]);
      })) return;
      this.previous = null;
      this.applied = null;
      this.partial = false;
      throw new Error("proxy_changed_externally");
    }
    const before = await this.backend.read();
    this.previous = before;
    this.applied = this.target;
    try {
      if (!await this.backend.replace([before], this.target)) throw new Error("proxy_changed_externally");
    } catch (error) {
      // Keep an unresolved snapshot if rollback itself fails, so the caller can retry.
      let resolved = false;
      let now: ProxySnapshot | null = null;
      try {
        now = await this.backend.read();
        const compatible = Object.keys(before).every((name) => {
          const key = name as keyof ProxySnapshot;
          return sameValue(now![key], before[key]) || sameValue(now![key], this.target[key]);
        });
        resolved = !compatible || await this.backend.replace([now], before);
      } catch { /* Retain ownership to retry on disconnect. */ }
      if (resolved) {
        this.previous = null;
        this.applied = null;
        this.partial = false;
      } else {
        this.applied = this.target;
        this.partial = true;
      }
      throw error;
    }
  }

  /** True means restored; false means another program changed the settings and was left alone. */
  async restore(): Promise<boolean> {
    if (!this.previous || !this.applied) return true;
    let expected = this.applied;
    if (this.partial) {
      const now = await this.backend.read();
      const before = this.previous;
      const target = this.applied;
      const compatible = Object.keys(before).every((name) => {
        const key = name as keyof ProxySnapshot;
        return sameValue(now[key], before[key]) || sameValue(now[key], target[key]);
      });
      if (!compatible) {
        this.previous = null; this.applied = null; this.partial = false;
        return false;
      }
      expected = now;
    }
    const restored = await this.backend.replace([expected], this.previous);
    this.previous = null;
    this.applied = null;
    this.partial = false;
    return restored;
  }
}

export function sameValue(a: ProxyValue, b: ProxyValue): boolean {
  return a === null || b === null ? a === b : a.kind === b.kind && a.value === b.value;
}
