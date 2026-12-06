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

---

# Spec 2: Uninstall otomatis app yang sudah publik (2026-12-06)

## Objective
Menggantikan alur manual: Copy URL Play Store → `link-checker/link_checker.py` → app yang "OK"
di-uninstall (task `DELETE_APP` hari ini + master jadi ARCHIVED, sama dengan tombol uninstall).
`link_checker.py` hanya GET halaman publik Play Store tanpa login, jadi bisa jalan di server.

## Keputusan
- Satu cron harian `/api/cron/daily` (14.00–14.59 WIB): dorong rating dulu, lalu uninstall.
- Daftar = sama dengan tombol Copy URL: master bukan ARCHIVED/DELETED, punya packageName.
- "Publik" = status 200, URL akhir tetap di halaman detail Play Store (`&gl=ID`), isi halaman memuat
  package-nya dan tag nama app (`itemprop="name"`).
- Pengaman (uninstall dibatalkan total hari itu): >10% cek gagal (status selain 404 yang bukan halaman app,
  tanda diblokir Google), atau yang "publik" > 20 app / > 25% dari daftar.
- App yang jadwal ratingnya hari ini tidak di-uninstall hari itu (rating dulu, uninstall besoknya).
- Task DELETE_APP + master ARCHIVED ditulis dalam satu batch; hanya langkah Firestore yang di-retry.
- Task id tetap `delete-<tanggal>-<masterId>` → aman bila terpanggil dua kali.
- `?dryRun=1` = hanya daftar, tanpa menulis. Semua app OK di-uninstall (owner tidak mengecualikan).

## Plan
5. Logika murni `isPublicPlayPage` + `decideUninstall` + test.
6. `lib/cron-jobs.ts` (pushRating, uninstallPublic) + route `uninstall-public` & `daily`; vercel.json → daily.
7. Deploy → dry run di Vercel, bandingkan dengan `link_checker.py` lokal → kalau sama, jalankan sungguhan untuk hari ini.
