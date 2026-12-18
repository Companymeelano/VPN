/** A small HTTPS check made only through the local HTTP CONNECT proxy. */
import { connect as connectTcp, type Socket } from "node:net";
import { connect as connectTls, type ConnectionOptions, type TLSSocket } from "node:tls";

export interface ProbeEndpoint {
  host: string;
  port: number;
  path: string;
}

const ENDPOINTS: readonly ProbeEndpoint[] = [
  { host: "cp.cloudflare.com", port: 443, path: "/generate_204" },
  { host: "www.google.com", port: 443, path: "/generate_204" },
];

/**
 * One bounded CONNECT + certificate-verified HTTPS request, with no redirects or direct fallback.
 * `ca` and endpoints are injectable for local tests; production uses the system trust store.
 */
export function probeEndpoint(
  proxyPort: number, endpoint: ProbeEndpoint, timeoutMs = 6000, signal?: AbortSignal,
  ca?: ConnectionOptions["ca"],
): Promise<boolean> {
  return new Promise((resolve) => {
    if (signal?.aborted) { resolve(false); return; }
    let done = false;
    let secure: TLSSocket | undefined;
    let raw: Socket | undefined;
    const timer = setTimeout(() => finish(false), timeoutMs);
    const abort = () => finish(false);
    const finish = (ok: boolean) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      signal?.removeEventListener("abort", abort);
      secure?.destroy();
      raw?.destroy();
      resolve(ok);
    };
    signal?.addEventListener("abort", abort, { once: true });
    raw = connectTcp({ host: "127.0.0.1", port: proxyPort });
    raw.on("error", () => finish(false));
    raw.on("connect", () => {
      raw?.write(`CONNECT ${endpoint.host}:${endpoint.port} HTTP/1.1\r\nHost: ${endpoint.host}:${endpoint.port}\r\nConnection: keep-alive\r\n\r\n`);
    });
    let header = Buffer.alloc(0);
    const onProxyData = (chunk: Buffer) => {
      header = Buffer.concat([header, chunk]);
      if (header.length > 8192) { finish(false); return; }
      const end = header.indexOf("\r\n\r\n");
      if (end < 0) return;
      raw?.off("data", onProxyData);
      const status = header.subarray(0, end).toString("latin1").split("\r\n", 1)[0];
      if (!/^HTTP\/1\.[01] 200(?: |$)/.test(status ?? "") || header.length !== end + 4 || !raw) {
        finish(false); return;
      }
      secure = connectTls({ socket: raw, servername: endpoint.host, rejectUnauthorized: true, ca });
      secure.on("error", () => finish(false));
      secure.on("secureConnect", () => {
        secure?.write(`GET ${endpoint.path} HTTP/1.1\r\nHost: ${endpoint.host}\r\nConnection: close\r\n\r\n`);
      });
      let response = "";
      secure.on("data", (data: Buffer) => {
        response += data.toString("latin1");
        if (response.length > 8192) { finish(false); return; }
        const headersEnd = response.indexOf("\r\n\r\n");
        if (headersEnd >= 0) {
          const lineEnd = response.indexOf("\r\n");
          finish(lineEnd >= 0 && /^HTTP\/1\.[01] 204(?: |$)/.test(response.slice(0, lineEnd)));
        }
      });
      secure.on("end", () => finish(false));
    };
    raw.on("data", onProxyData);
    raw.on("end", () => finish(false));
  });
}

/** A single exact 204 is sufficient; failure is inconclusive when probe services are blocked. */
export async function verifyLocalProxy(proxyPort: number, signal?: AbortSignal): Promise<boolean> {
  const checks = await Promise.all(ENDPOINTS.map((endpoint) => probeEndpoint(proxyPort, endpoint, 6000, signal)));
  return checks.some(Boolean);
}
