// Sehat = admin terkunci (401 tanpa password), terbuka dengan password (200), dan proxy AI mengenali token HP
// (400 karena tanpa id HP: tidak memanggil DeepSeek). Pakai: node health.mjs <file env> [alamat]
import { readFileSync } from "node:fs";
import { parseEnv } from "node:util";

const env = parseEnv(readFileSync(process.argv[2], "utf8"));
const base = process.argv[3] ?? "http://127.0.0.1:3500";
const status = async (path, init) => {
  try {
    return (await fetch(base + path, { ...init, signal: AbortSignal.timeout(5000) })).status;
  } catch {
    return 0;
  }
};
const basic = `Basic ${Buffer.from(`admin:${env.ADMIN_PASSWORD}`).toString("base64")}`;

let got = "";
for (let i = 0; i < 40; i++) {
  got = [
    await status("/"),
    await status("/", { headers: { authorization: basic } }),
    await status("/api/ai/chat", { method: "POST", headers: { authorization: `Bearer ${env.APP_PROXY_TOKEN}` }, body: "{}" }),
  ].join(" ");
  if (got === "401 200 400") break;
  await new Promise((r) => setTimeout(r, 1000));
}
console.log(`${got === "401 200 400" ? "✓ sehat" : "✗ tidak sehat"}: ${got} (harus 401 200 400)`);
process.exit(got === "401 200 400" ? 0 : 1);
