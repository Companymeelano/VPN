import { describe, expect, it } from "vitest";
import { ProxyOwner, sameValue, type ProxyBackend, type ProxySnapshot } from "../src/main/proxy-state";

const snapshot = (): ProxySnapshot => ({
  ProxyEnable: { kind: "DWord", value: 1 },
  ProxyServer: { kind: "String", value: "existing.example:8080" },
  ProxyOverride: null,
  AutoConfigURL: { kind: "ExpandString", value: "%USERPROFILE%/proxy.pac" },
});
const target = (): ProxySnapshot => ({
  ProxyEnable: { kind: "DWord", value: 1 },
  ProxyServer: { kind: "String", value: "127.0.0.1:10808" },
  ProxyOverride: { kind: "String", value: "localhost" },
  AutoConfigURL: null,
});
class MemoryBackend implements ProxyBackend {
  current = snapshot();
  failMidWrite = false;
  failReads = 0;
  calls = 0;
  async read(): Promise<ProxySnapshot> {
    if (this.failReads > 0) { this.failReads--; throw new Error("read_failed"); }
    return structuredClone(this.current);
  }
  async replace(expected: ProxySnapshot[], desired: ProxySnapshot): Promise<boolean> {
    this.calls++;
    if (!expected.some((candidate) => Object.keys(candidate).every((name) => {
      const k = name as keyof ProxySnapshot;
      return sameValue(candidate[k], this.current[k]);
    }))) return false;
    if (this.failMidWrite) {
      this.failMidWrite = false;
      this.current.ProxyServer = desired.ProxyServer;
      throw new Error("write_failed");
    }
    this.current = structuredClone(desired);
    return true;
  }
}

describe("system proxy ownership", () => {
  it("restores previous proxy, PAC, types and missing values", async () => {
    const backend = new MemoryBackend();
    const owner = new ProxyOwner(backend, target());
    const original = await backend.read();
    await owner.enable();
    expect(backend.current).toEqual(target());
    expect(owner.owned).toBe(true);
    expect(await owner.restore()).toBe(true);
    expect(backend.current).toEqual(original);
    expect(owner.owned).toBe(false);
  });
  it("does not overwrite changes made by a different application", async () => {
    const backend = new MemoryBackend();
    const owner = new ProxyOwner(backend, target());
    await owner.enable();
    backend.current.AutoConfigURL = { kind: "String", value: "https://other.example/pac" };
    const current = await backend.read();
    expect(await owner.restore()).toBe(false);
    expect(backend.current).toEqual(current);
  });
  it("rolls back partially applied settings when no third party intervened", async () => {
    const backend = new MemoryBackend();
    const owner = new ProxyOwner(backend, target());
    const original = await backend.read();
    backend.failMidWrite = true;
    await expect(owner.enable()).rejects.toThrow("write_failed");
    expect(backend.current).toEqual(original);
    expect(owner.owned).toBe(false);
  });
  it("keeps a snapshot for a later retry if rollback cannot read the registry", async () => {
    const backend = new MemoryBackend();
    const replace = backend.replace.bind(backend);
    backend.replace = async (expected, desired) => {
      try { return await replace(expected, desired); }
      catch (error) { backend.failReads = 1; throw error; }
    };
    const original = await backend.read();
    const owner = new ProxyOwner(backend, target());
    backend.failMidWrite = true;
    await expect(owner.enable()).rejects.toThrow("write_failed");
    expect(owner.owned).toBe(true);
    expect(await owner.restore()).toBe(true);
    expect(backend.current).toEqual(original);
  });
  it("retains the original snapshot on a repeated enable", async () => {
    const backend = new MemoryBackend();
    const owner = new ProxyOwner(backend, target());
    const original = await backend.read();
    await owner.enable(); await owner.enable();
    expect(backend.calls).toBe(1);
    await owner.restore();
    expect(backend.current).toEqual(original);
  });
  it("refuses re-enable after an external change", async () => {
    const backend = new MemoryBackend();
    const owner = new ProxyOwner(backend, target());
    await owner.enable();
    backend.current.ProxyServer = { kind: "String", value: "other:1234" };
    await expect(owner.enable()).rejects.toThrow("proxy_changed_externally");
    expect(backend.current.ProxyServer?.value).toBe("other:1234");
    expect(owner.owned).toBe(false);
  });
});
