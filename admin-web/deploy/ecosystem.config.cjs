/* eslint-disable @typescript-eslint/no-require-imports -- PM2 memuat file ini sebagai CommonJS */
const fs = require("node:fs");
const { parseEnv } = require("node:util");

const home = process.env.HOME;
const secrets = parseEnv(fs.readFileSync(`${home}/app/shared/.env`, "utf8"));

module.exports = {
  apps: [
    {
      name: "appautomation-web",
      cwd: `${home}/app/current`,
      script: "node_modules/next/dist/bin/next",
      args: "start -p 3500 -H 127.0.0.1", // port: vps-ops/ports.md
      exec_mode: "cluster", // reload tanpa putus
      instances: 1,
      listen_timeout: 15000,
      kill_timeout: 25000, // panggilan AI bisa 20 dtk
      max_memory_restart: "400M",
      // TZ=UTC: sama dengan Vercel (server VPS memakai WIB).
      env: { ...secrets, NODE_ENV: "production", TZ: "UTC" },
    },
  ],
};
