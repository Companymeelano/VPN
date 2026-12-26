/** WinINET per-user proxy management; never disable or replace another application's newer settings. */
import { spawn } from "node:child_process";
import { ProxyOwner, type ProxyBackend, type ProxySnapshot, type ProxyValue } from "./proxy-state";

const LAN_BYPASS = "<-loopback>;localhost;127.*;10.*;192.168.*;" +
  Array.from({ length: 16 }, (_, i) => `172.${16 + i}.*`).join(";") + ";*.ir;<local>";
const TARGET: ProxySnapshot = {
  ProxyEnable: { kind: "DWord", value: 1 },
  ProxyServer: { kind: "String", value: "http=127.0.0.1:10808;https=127.0.0.1:10808;socks=127.0.0.1:10808" },
  ProxyOverride: { kind: "String", value: LAN_BYPASS },
  AutoConfigURL: null,
};
const PREFIX = `
$ErrorActionPreference = 'Stop'
$k = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings', $true)
if ($null -eq $k) { throw 'registry_unavailable' }
$names = @('ProxyEnable','ProxyServer','ProxyOverride','AutoConfigURL')
function Read-State {
  $result = [ordered]@{}
  foreach ($name in $names) {
    if ($k.GetValueNames() -contains $name) {
      $kind = $k.GetValueKind($name).ToString()
      if ($kind -notin @('DWord','String','ExpandString')) { throw 'unsupported_registry_type' }
      $result[$name] = [ordered]@{ kind = $kind; value = $k.GetValue($name, $null, [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames) }
    } else { $result[$name] = $null }
  }
  return $result
}
function Same-Value($a, $b) {
  if ($null -eq $a -or $null -eq $b) { return $null -eq $a -and $null -eq $b }
  return $a.kind -ceq $b.kind -and $a.value -ceq $b.value
}
`;
const NOTIFY = `
$signature = @'
using System;
using System.Runtime.InteropServices;
public class WinInet {
  [DllImport("wininet.dll", SetLastError = true)]
  public static extern bool InternetSetOption(IntPtr h, int o, IntPtr b, int l);
}
'@
Add-Type -TypeDefinition $signature -ErrorAction SilentlyContinue
[WinInet]::InternetSetOption(0, 39, 0, 0) | Out-Null
[WinInet]::InternetSetOption(0, 37, 0, 0) | Out-Null
`;
function run(script: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const encoded = Buffer.from(script, "utf16le").toString("base64");
    const child = spawn("powershell.exe", ["-NoProfile", "-NonInteractive", "-EncodedCommand", encoded], {
      windowsHide: true, stdio: ["ignore", "pipe", "ignore"],
    });
    let output = "";
    child.stdout.on("data", (chunk: Buffer) => {
      output += chunk.toString("utf8");
      if (output.length > 65536) child.kill();
    });
    child.on("error", reject);
    child.on("close", (code) => code === 0 ? resolve(output.trim()) : reject(new Error("proxy_registry_failed")));
  });
}
function encode(value: unknown): string {
  return Buffer.from(JSON.stringify(value), "utf8").toString("base64");
}
function decodeValue(value: unknown): ProxyValue {
  if (value === null) return null;
  if (!value || typeof value !== "object") throw new Error("invalid_proxy_snapshot");
  const entry = value as Record<string, unknown>;
  if (entry.kind === "DWord" && typeof entry.value === "number" && Number.isInteger(entry.value))
    return { kind: "DWord", value: entry.value };
  if ((entry.kind === "String" || entry.kind === "ExpandString") && typeof entry.value === "string")
    return { kind: entry.kind, value: entry.value };
  throw new Error("invalid_proxy_snapshot");
}
const backend: ProxyBackend = {
  async read() {
    const output = await run(PREFIX + `
$json = ConvertTo-Json -InputObject (Read-State) -Compress -Depth 5
[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($json))
`);
    const obj: unknown = JSON.parse(Buffer.from(output, "base64").toString("utf8"));
    if (!obj || typeof obj !== "object") throw new Error("invalid_proxy_snapshot");
    const record = obj as Record<string, unknown>;
    return { ProxyEnable: decodeValue(record.ProxyEnable), ProxyServer: decodeValue(record.ProxyServer),
      ProxyOverride: decodeValue(record.ProxyOverride), AutoConfigURL: decodeValue(record.AutoConfigURL) };
  },
  async replace(expected, desired) {
    const data = encode({ expected, desired });
    const output = await run(PREFIX + `
$arg = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('${data}')) | ConvertFrom-Json
$current = Read-State
$match = $false
foreach ($candidate in $arg.expected) {
  $same = $true
  foreach ($name in $names) { if (-not (Same-Value $current[$name] $candidate.$name)) { $same = $false; break } }
  if ($same) { $match = $true; break }
}
if (-not $match) { Write-Output 'changed'; exit 0 }
foreach ($name in $names) {
  $v = $arg.desired.$name
  if ($null -eq $v) { $k.DeleteValue($name, $false) }
  else {
    $kind = [System.Enum]::Parse([Microsoft.Win32.RegistryValueKind], $v.kind)
    if ($v.kind -eq 'DWord') { $k.SetValue($name, [int]$v.value, $kind) }
    else { $k.SetValue($name, [string]$v.value, $kind) }
  }
}
${NOTIFY}
Write-Output 'ok'
`);
    if (output === "changed") return false;
    if (output !== "ok") throw new Error("proxy_registry_failed");
    return true;
  },
};
const owner = new ProxyOwner(backend, TARGET);
export function needsSystemProxyRestore(): boolean { return owner.owned; }
export async function setSystemProxy(enabled: boolean): Promise<void> {
  if (enabled) await owner.enable();
  else await owner.restore();
}
