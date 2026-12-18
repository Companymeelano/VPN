import { afterEach, describe, expect, it } from "vitest";
import { createServer as tcpServer, connect as tcpConnect, type Server as TcpServer } from "node:net";
import { createServer as tlsServer, type Server as TlsServer } from "node:tls";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { probeEndpoint } from "../src/main/probe";

// Test-only self-signed certificate. No production private keys or external network are used.
const cert = readFileSync(resolve("tests/fixtures/local-test-cert.pem"));
const key = readFileSync(resolve("tests/fixtures/local-test-key.pem"));
const servers: Array<TcpServer | TlsServer> = [];
async function listen(server: TcpServer | TlsServer): Promise<number> {
  servers.push(server);
  await new Promise<void>((done) => server.listen(0, "127.0.0.1", done));
  const address = server.address();
  if (!address || typeof address === "string") throw new Error("no_port");
  return address.port;
}
afterEach(async () => {
  await Promise.all(servers.splice(0).map((server) => new Promise<void>((done) => server.close(() => done()))));
});

async function setup(status: number): Promise<{ port: number; endpoint: { host: string; port: number; path: string } }> {
  const origin = tlsServer({ key, cert }, (socket) => {
    socket.on("error", () => undefined);
    socket.once("data", () => socket.end(`HTTP/1.1 ${status} Response\r\nContent-Length: 0\r\n\r\n`));
  });
  const originPort = await listen(origin);
  const proxy = tcpServer((socket) => {
    socket.on("error", () => undefined);
    socket.once("data", () => {
      const upstream = tcpConnect(originPort, "127.0.0.1", () => {
        socket.write("HTTP/1.1 200 Connection Established\r\n\r\n");
        socket.pipe(upstream).pipe(socket);
      });
      upstream.on("error", () => socket.destroy());
      socket.on("close", () => upstream.destroy());
    });
  });
  return { port: await listen(proxy), endpoint: { host: "localhost", port: originPort, path: "/generate_204" } };
}

describe("local proxy proof", () => {
  it("requires a verified TLS response through CONNECT", async () => {
    const { port, endpoint } = await setup(204);
    expect(await probeEndpoint(port, endpoint, 2000, undefined, cert)).toBe(true);
  });
  it("rejects the wrong HTTP status", async () => {
    const { port, endpoint } = await setup(200);
    expect(await probeEndpoint(port, endpoint, 2000, undefined, cert)).toBe(false);
  });
  it("rejects an untrusted certificate", async () => {
    const { port, endpoint } = await setup(204);
    expect(await probeEndpoint(port, endpoint, 2000)).toBe(false);
  });
  it("rejects an incorrect TLS hostname", async () => {
    const { port, endpoint } = await setup(204);
    expect(await probeEndpoint(port, { ...endpoint, host: "wrong.example" }, 2000, undefined, cert)).toBe(false);
  });
  it("times out and can cancel a stalled proxy request", async () => {
    const server = tcpServer((socket) => {
      socket.on("error", () => undefined);
      socket.on("end", () => socket.destroy());
      socket.resume();
    });
    const port = await listen(server);
    const endpoint = { host: "localhost", port: 443, path: "/" };
    expect(await probeEndpoint(port, endpoint, 30)).toBe(false);
    const controller = new AbortController();
    const pending = probeEndpoint(port, endpoint, 2000, controller.signal);
    controller.abort();
    expect(await pending).toBe(false);
  });
  it("fails closed on refused CONNECT and cancellation", async () => {
    const server = tcpServer((socket) => socket.once("data", () => socket.end("HTTP/1.1 502 No\r\n\r\n")));
    const port = await listen(server);
    const endpoint = { host: "localhost", port: 443, path: "/" };
    expect(await probeEndpoint(port, endpoint, 2000, undefined, cert)).toBe(false);
    const controller = new AbortController(); controller.abort();
    expect(await probeEndpoint(port, endpoint, 2000, controller.signal, cert)).toBe(false);
  });
});
