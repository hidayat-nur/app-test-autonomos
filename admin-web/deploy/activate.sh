#!/usr/bin/env bash
# Berjalan di VPS sebagai user appautomation (dipanggil deploy.sh). Memasang dependensi Linux, mengalihkan
# `current`, memeriksa kesehatan, dan kembali ke rilis lama bila gagal. Tidak menyentuh Nginx/aplikasi lain.
#   bash activate.sh <id-rilis>    (juga untuk rollback manual ke rilis lama)
set -euo pipefail
export PATH="$HOME/.local/node/bin:$HOME/.local/npm/bin:$PATH"
BASE="$HOME/app"; REL="$BASE/releases/${1:?id rilis}"; KEEP=3
die() { echo "✗ $*" >&2; exit 1; }

[[ -d "$REL/.next" ]] || die "rilis tidak lengkap: $REL"
[[ -f "$BASE/shared/.env" ]] || die "shared/.env belum ada"
node "$REL/deploy/check-env.mjs" "$BASE/shared/.env"
PREV=""; [[ -d "$BASE/current/" ]] && PREV="$(readlink -f "$BASE/current")"

cd "$REL"
if [[ ! -d node_modules ]]; then
  # Lengkap dengan devDependencies: `next start` butuh typescript untuk membaca next.config.ts.
  if [[ -n "$PREV" && -d "$PREV/node_modules" ]] && cmp -s "$PREV/package-lock.json" package-lock.json; then
    cp -al "$PREV/node_modules" node_modules
  else
    systemd-run --user --scope -q -p MemoryMax=900M nice -n 19 \
      npm ci --no-audit --no-fund --loglevel=error
  fi
fi

switch_to() { ln -sfn "$1" "$BASE/current.tmp" && mv -T "$BASE/current.tmp" "$BASE/current"; }
reload() { pm2 startOrReload "$BASE/current/deploy/ecosystem.config.cjs" --update-env >/dev/null; }

switch_to "$REL"; reload
if ! node "$REL/deploy/health.mjs" "$BASE/shared/.env"; then
  if [[ -n "$PREV" && "$PREV" != "$REL" ]]; then switch_to "$PREV"; reload; die "tidak sehat; kembali ke $(basename "$PREV")"; fi
  die "rilis tidak sehat; cek: pm2 logs"
fi
pm2 save >/dev/null
ls -1dt "$BASE"/releases/*/ | { grep -vF "$REL/" || true; } | tail -n +"$KEEP" | xargs -r rm -rf
echo "✓ aktif: $(basename "$REL")"
