// Env wajib terisi. ADMIN_PASSWORD kosong = halaman admin terbuka untuk umum, jadi deploy harus berhenti. Tidak mencetak nilai.
import { readFileSync } from "node:fs";
import { parseEnv } from "node:util";

const env = parseEnv(readFileSync(process.argv[2], "utf8"));
const missing = ["ADMIN_PASSWORD", "APP_PROXY_TOKEN", "DEEPSEEK_API_KEY", "CRON_SECRET"].filter((k) => !env[k]);
if (missing.length) {
  console.error(`✗ env kosong: ${missing.join(", ")}`);
  process.exit(1);
}
console.log("✓ env lengkap");
