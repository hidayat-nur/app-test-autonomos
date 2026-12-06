# Spec: Dorong Rating otomatis (admin-web)

## Objective
Tiap hari ±14.00 WIB, task `RATE_APP` untuk app yang `rateDate` = hari ini dibuat otomatis —
sama dengan tombol "⭐ Dorong ke Rating" di tab Rating (`admin-web/app/page.tsx` `handleBulkPush`),
supaya owner tidak perlu memencet manual.

## Keputusan (owner, 2026-12-06)
- Vercel Cron (paket Hobby): `0 7 * * *` UTC = 14.00 WIB, jalan kapan saja 14.00–14.59 WIB.
- Target: master app `rateDate` == tanggal WIB hari ini, status bukan DELETED/ARCHIVED.
  Tanggal task = hari ini (default tombol manual).
- Anti-dobel: lewati app yang sudah punya task `RATE_APP` di tanggal itu (mis. sudah didorong manual).
  Task cron memakai id tetap `rate-<tanggal>-<masterId>` agar panggilan cron ganda tidak membuat dobel.
- Endpoint `GET /api/cron/push-rating` dikunci `Authorization: Bearer $CRON_SECRET`.
- Tombol manual tetap ada dan ikut melewati app yang sudah didorong (cron sudah jalan → tidak dobel). Tab Uninstall TIDAK diotomatiskan (ikut mengarsipkan master).

## Tidak dicakup
Notifikasi ke owner, otomatisasi uninstall, jam presisi (butuh Pro / Hermes).

## Plan
1. `lib/auto-push.ts`: fungsi murni `wibToday()` + `pickRatingToPush()` + test `node --test`.
2. Route `app/api/cron/push-rating/route.ts` + `createTaskWithId` di `lib/firestore.ts`.
3. `vercel.json` dengan jadwal cron. Verifikasi: `npm run lint`, `npm run build`.
4. Set `CRON_SECRET` di Vercel (Production), push → deploy, panggil endpoint sekali, cek /schedule.

## Verifikasi
- Test logika lolos; build + lint lolos.
- Tanpa/dengan secret salah → 401. Dengan secret → JSON `{date, pushed, alreadyPushed}`; panggil kedua kali → pushed 0.
