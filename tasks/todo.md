# Todo: Hemat baca Firestore — lihat `tasks/plan.md`, `tasks/spec-hemat-firestore.md`

Perintah: `./gradlew test` · `./gradlew lint` · `cd admin-web && npm test && npm run lint && npm run build`.
Commit per task, **jangan push sebelum H7** (push = deploy Vercel). Emulator saja (A71 dipakai project lain).

- [x] **H1 — Query berfilter + aturan tab murni** · M
  - Acceptance:
    - `lib/master-tabs.ts` memuat saringan per tab (ALL/DRAFT/PUBLISHED/ARCHIVED/RATE_TODAY/DELETE_TODAY/WARNING) yang
      sama dengan perilaku lama.
    - `lib/firestore.ts` menambah `getMasterAppsForTab(tab, date)` (semua tab), `countMasterApps` (`getCountFromServer`), dan `getMasterAppsCreatedBetween`.
    - Semua query memakai `where` satu field tanpa `orderBy`, urut di klien.
  - Verify: `lib/master-tabs.test.ts` (fixture semua status, DELETED/ARCHIVED, tanggal, warning); `npm test`.
  - Files: `admin-web/lib/master-tabs.ts` (baru), `lib/master-tabs.test.ts` (baru), `lib/firestore.ts`.

- [x] **H2 — Halaman Master pakai count + query per tab** · S
  - Acceptance:
    - `loadCounts` tidak membaca seluruh koleksi. `loadApps` hanya membaca tab aktif.
    - Copy Accept/Play URL memakai app aktif.
    - Angka dan isi tab sama dengan sebelumnya.
  - Verify: `npm run lint && npm run build`; runtime di H7.
  - Files: `admin-web/app/page.tsx`.

- [x] **H3 — Cron tanpa baca seluruh koleksi** · S
  - Acceptance: `pushRating` memakai `getMasterAppsForTab('RATE_TODAY', date)`; `uninstall-public` memakai app aktif; hasil sama.
  - Verify: `npm test` (auto-push tetap hijau); dryRun di H7.
  - Files: `admin-web/lib/cron-jobs.ts`.

- [x] **H4 — Earnings baca sesuai rentang filter** · S
  - Acceptance:
    - Filter waktu mengambil `createdAt` dalam rentang filter itu. "Semua waktu" tetap membaca semua.
    - DELETED tetap dikecualikan. Angka sama dengan versi lama.
  - Verify: test rentang filter (murni); `npm run lint && npm run build`.
  - Files: `admin-web/app/earnings/page.tsx`, `lib/firestore.ts`, `lib/earnings-range.ts` (+ test) bila dipisah.

- [x] Checkpoint admin: `npm test && npm run lint && npm run build` hijau.

- [x] **H5 — Pelapor HP membaca task dari cache** · S
  - Acceptance:
    - `DailyTaskRepository.cachedTasks(date)` memakai `get(Source.CACHE)`. `DailyReporter` memanggilnya tiap tick
      dan tidak lagi memakai `observeTasks`.
    - Cache kosong = tidak menulis.
  - Verify: `./gradlew test lint`.
  - Files: `data/repository/DailyTaskRepository.kt`, `service/DailyReporter.kt`.

- [~] **H6 — Rilis v1.11.1 (versionCode 14)** · XS — APK jadi (aapt: 14 / 1.11.1); buka di emulator digabung ke H7
  - Acceptance: versi naik; `dist/AppAutomation-v1.11.1.apk`; catatan di `tasks/uji-hp.md` §Fase 3.
  - Verify: `./gradlew test lint assembleRelease`; APK terbuka di emulator.
  - Files: `app/build.gradle.kts`, `tasks/uji-hp.md`.

- [x] Review 5 sumbu (agent): 0 kritis. 2 race diperbaiki (Master: jawaban tab lama diabaikan + bulk push hanya app
      tab ini; Earnings: jawaban lama diabaikan). Laporan telat diterima (spec). Log di cache read.

- [ ] **H7 — Cek runtime ≥15.00 WIB (kuota pulih), hemat** · S
  - Acceptance:
    - Data: total `master_apps` = DRAFT + PUBLISHED + ARCHIVED + DELETED, dan total = count dengan `orderBy('createdAt')`
      (count, ±7 baca). Kalau tidak cocok, tanya owner (berpengaruh ke ALL, Copy URL, dan cron uninstall).
    - Laporan: 1× REST GET `daily_reports` (dari Fase 3). Bentuknya benar; dok uji emulator dihapus.
    - Cron 14.00: cek log Vercel. Kalau gagal karena kuota → `?dryRun=1` lalu jalankan sekali (izin owner 7 Des).
    - Halaman Master dibuka sekali via `npm run build && npm start` (profil bordercell): angka dan daftar sama.
    - Push = deploy. Kabari owner → bagikan `dist/AppAutomation-v1.11.1.apk` ke tim sebelum 20.00.
  - Files: —

Fase 3 yang masih terbuka ikut di H7 (lihat `archive-2026-12-todo-fase3.md`).
