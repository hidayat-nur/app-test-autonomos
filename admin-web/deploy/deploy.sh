#!/usr/bin/env bash
# Deploy admin-web ke VPS apps-1. Dijalankan di LAPTOP: build di sini, VPS hanya menerima hasilnya.
#   deploy/deploy.sh            build + kirim + aktifkan (rollback otomatis bila tidak sehat)
#   deploy/deploy.sh --env      kirim .env.vps.local ke VPS lebih dulu (setelah env berubah)
# Env produksi: .env.vps.local (di-gitignore, 600). Push ke GitHub TIDAK men-deploy ke VPS.
set -euo pipefail
cd "$(dirname "$0")/.."
HOST="${VPS_HOST:-appautomation@43.129.38.210}"
ENV_FILE=.env.vps.local
SOURCES=(app lib public deploy proxy.ts package.json package-lock.json next.config.ts tsconfig.json postcss.config.mjs)

[[ -f $ENV_FILE ]] || { echo "✗ $ENV_FILE belum ada"; exit 1; }
[[ -z "$(git status --porcelain -- "${SOURCES[@]}")" ]] || { echo "✗ ada perubahan yang belum di-commit"; exit 1; }
node deploy/check-env.mjs $ENV_FILE

ID="$(date -u +%Y%m%d-%H%M%S)-$(git rev-parse --short=7 HEAD)"
echo "→ build $ID"
# Semua env dibaca saat jalan, bukan saat build.
NEXT_TELEMETRY_DISABLED=1 npm run build

echo "→ kirim"
REL="app/releases/$ID"
ssh "$HOST" "mkdir -p $REL"
rsync -az --exclude '.next/dev' --exclude '.next/cache' --exclude '*.test.ts' --exclude '.DS_Store' \
  .next "${SOURCES[@]}" "$HOST:$REL/"
if [[ "${1:-}" == --env ]]; then
  chmod 600 $ENV_FILE; rsync -a $ENV_FILE "$HOST:app/shared/.env"
fi
ssh "$HOST" "bash $REL/deploy/activate.sh $ID"
