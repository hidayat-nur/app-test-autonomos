# Spec & plan: admin-web pindah dari Vercel ke VPS `apps-1` (2026-12-27)

## Masalah
Tim Vercel di-pause ±28 Des 01.22 WIB (kuota gratis habis, owner menolak Pro). Yang ikut mati: halaman admin, proxy AI
untuk HP tim (`/api/ai/chat`), dan cron 14.00 WIB (dorong rating + uninstall app publik).

## Selesai bila
- Admin dilayani `apps-1` (43.129.38.210) lewat HTTPS di domain sendiri: tanpa password 401, dengan password 200.
- `/api/ai/chat` di domain baru menjawab panggilan AI asli; APK v1.14.1 menunjuk ke sana.
- Cron 14.00 WIB jalan dari VPS.
- TokoTelegram, Panen Ads, Hermes, jasatester tetap normal sebelum & sesudah tiap langkah. Build tidak pernah di VPS.

## Di luar cakupan
Perubahan fitur/UI, aturan Firestore tahap 3, GitHub Actions, project Vercel lain.

## Keputusan
- User `appautomation`, port 127.0.0.1:3500, Node 24, PM2 sendiri, `max_memory_restart` 400M, tanpa database.
- Pola deploy = jasatester (build di laptop, `npm ci` di VPS, rilis berdampingan, cek sehat, rollback otomatis).
- Domain: `ops.jasatestergoogleplay.com` (owner 27 Des). TLS Let's Encrypt.
- ADMIN_PASSWORD kosong = admin terbuka untuk umum (perilaku kode) → deploy menolak env kosong.
- Rahasia: APP_PROXY_TOKEN + DeepSeek dari `local.properties` (diuji masih berlaku 27 Des); CRON_SECRET baru;
  ADMIN_PASSWORD baru (nilai lama tidak bisa dibaca dari Vercel).

## Risiko
- Nameserver domain baru pindah ke Cloudflare 27 Des 08.33; resolver publik masih menyimpan NS Vercel (TTL s/d 48 jam)
  dan wildcard Vercel menjawab nama apa pun. Record A harus dibuat di Cloudflare DAN Vercel.
  Belum diketahui apakah DNS Vercel tetap menjawab saat tim di-pause.
- HP dengan APK ≤1.14.0 kehilangan panggilan AI setelah pause; jalur heuristik tetap jalan.
- `lib/firestore` memakai Web SDK dengan aturan terbuka: VPS tidak butuh kredensial Firebase.
- Cron ganda (Vercel + VPS) aman: id task tetap per tanggal.

## Plan
- [x] T1 Skrip `admin-web/deploy/` + `.env.vps.local`; test, lint, build lulus; `next start` lokal 401/200/400.
- [x] CHECKPOINT owner: domain, izin server + DNS, password.
- [x] T2 Catat kondisi 4 aplikasi; `ports.md` 3500; `new-app appautomation 3500 <domain> 24 1m --no-db`; cek ulang.
- [x] T3 Deploy pertama; uji 127.0.0.1:3500 dari dalam VPS.
- [x] T4 Record A di Cloudflare + Vercel; sertifikat; Nginx; uji HTTPS publik + 1 panggilan AI asli.
- [x] T5 Pasang cron 14.00 WIB (uji dengan `uninstall-public?dryRun=1`).
- [x] T6 APK v1.14.1 (versionCode 20, `ai.proxyUrl` baru), smoke emulator, ke `dist/`; owner bagikan ke tim.
- [x] T7 Review, perbarui vps-ops + memori.

Titik balik T2–T5: cabut site Nginx + stop PM2 `appautomation`; Vercel tak tersentuh (hanya berguna sampai di-pause).

Selesai 27 Des ±09.30: publik 401/200/400, AI asli 200, DeepSeekSmokeTest 7/7 lewat domain baru, smoke emulator (timpa v1.14.0) tanpa crash,
4 aplikasi lain normal. Tersisa: owner bagikan APK v1.14.1; cek `~/app/shared/cron.log` setelah 14.00; ganti kunci DeepSeek; hapus record
`ops` di DNS Vercel setelah 29 Des.
