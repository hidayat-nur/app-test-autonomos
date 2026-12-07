# Todo Fase 3 (v1.11.0) — lihat `tasks/plan.md`, `tasks/spec-fase3.md`

Perintah: `./gradlew test` · `./gradlew lint` · `cd admin-web && npm test && npm run lint && npm run build`.
Commit per task. Emulator: jangan kirim key event/tap buta.

- [x] **T1 — Test dijeda menyebut app (P4)** · XS
  - Acceptance: `AutomationState.Paused` membawa `appName`; ring Dijeda saat Test menampilkan "Test · <app>"; jeda harian tetap seperti sekarang.
  - Verify: `DayRingModelTest` kasus baru (Test dijeda, auto & manual); `./gradlew test`.
  - Files: `service/AutomationManager.kt`, `presentation/viewmodel/DayRingModel.kt`, `test/.../DayRingModelTest.kt`.

- [x] **T2 — Catat waktu per tahap (P2)** · S
  - Acceptance: domain `StageTimes` menjumlah ms aktif per tahap (Hapus/Install/Update/Rating/Test), jeda & stop tidak dihitung; `DayRunCoordinator.State.stageMs` terisi selama/sesudah run.
  - Verify: `StageTimesTest` (urut normal, jeda di tengah, stop, tahap tanpa item); `./gradlew test`.
  - Files: `domain/daily/StageTimes.kt` (baru), `service/DayRunCoordinator.kt`, `test/.../StageTimesTest.kt`.

- [x] **T3 — Tampilkan waktu per tahap di Selesai (P2)** · S
  - Acceptance: saat Selesai, baris tahap di bawah ring jadi "Install baru 3/3 · 18 mnt" / "Test semua 10/10 · 1 jam 5 mnt" (tanpa baris baru; tahap tak jalan tetap "3/3"; tidak tampil saat jalan); di 360 dp/font 1.3 detail turun baris setelah "·", nama tahap tidak terjepit.
  - Verify: `DayRingModelTest` (format); screenshot emulator.
  - Files: `presentation/viewmodel/DayRingModel.kt`, `presentation/ui/components/DayRing.kt`, test.

- [x] **Checkpoint A** — test + lint hijau; visual digabung ke B (ring Selesai butuh run penuh → galeri debug).

- [x] **T4 — Domain "Yang perlu kamu" (P1)** · S
  - Acceptance: `NeedsYou.of(...)` mengelompokkan: Perlu login manual · Butuh akun · Gagal (tidak bisa diulang hari ini) · Gagal (bisa dicoba lagi) · Test belum jalan (jumlah); task DONE/PENDING tidak muncul; setiap task maksimal sekali; urutan stabil.
  - Verify: `NeedsYouTest`; `./gradlew test`.
  - Files: `domain/daily/NeedsYou.kt` (baru), `test/.../NeedsYouTest.kt`.

- [x] **T5 — UI daftar "Yang perlu kamu" + tombol Buka (P1)** · M
  - Acceptance: saat tidak ada run aktif dan ada masalah, di bawah ring tampil daftar (maks 5 baris + "n lainnya" yang membuka semua); tiap baris: nama app · alasan · tombol "Buka" (app terpasang → buka app; belum → Play Store); target sentuh ≥ 48 dp; TalkBack membaca satu kalimat per baris; "Coba lagi yang gagal" tetap ada.
  - Verify: screenshot 360/411 dp, terang/gelap, font 1.0/1.3; `./gradlew test lint`.
  - Files: `presentation/viewmodel/TodayViewModel.kt`, `presentation/ui/components/NeedsYouList.kt` (baru), `presentation/ui/screens/TodayScreen.kt`.

- [x] **Checkpoint B** — galeri debug `DebugGalleryActivity` 411 dp/1.0, 360 dp/1.3 terang & gelap dilihat sendiri (`dist/screens-v1.11.0/`); test + lint hijau.

- [x] **T6 — Domain laporan harian (P3)** · S
  - Acceptance: `DailyReport.build(...)` → `Map<String, Any>` sesuai spec (date, device, phone, appVersion, updatedAt, stages, tasks{status, reason≤120}, tested); tidak pernah memuat credentials/generated login; label HP "Merek Model · xxxx".
  - Verify: `DailyReportTest` (termasuk task dengan credentials & reason panjang); `./gradlew test`.
  - Files: `domain/daily/DailyReport.kt` (baru), test.

- [x] **T7 — Pengirim laporan (P3)** · M
  - Acceptance: `DailyReporter` dimulai dari `AutomationApplication`; mengamati status Room hari ini + `tested` + waktu tahap; debounce 5 dtk; `set(merge)` ke `daily_reports/{date}_{deviceId}`; gagal tulis hanya di-log, run tidak terganggu.
  - Verify: `./gradlew test lint`; emulator: `DEBUG_RUN_TASK` task uji → dokumen muncul di Firestore ≤ 1 mnt (cek lewat admin web / skrip baca).
  - Files: `data/repository/DailyReportRepository.kt` (baru), `service/DailyReporter.kt` (baru), `AutomationApplication.kt`, `util/` (label HP bila perlu).

- [x] **T8 — Admin web menampilkan laporan (P3)** · M
  - Acceptance: `lib/reports.ts` meringkas laporan per task (selesai/perlu manual/gagal/belum + daftar HP) dan per paket (jumlah HP yang sudah Test); Jadwal: baris per task "HP: 8 selesai · 2 perlu manual · 1 gagal", rincian HP saat diketuk; beranda master: "Dites hari ini: n HP" per app aktif.
  - Verify: `npm test` (`lib/reports.test.ts`), `npm run lint`, `npm run build`; lihat di browser lokal (profil bordercell) dengan data emulator.
  - Files: `admin-web/lib/reports.ts` (baru), `lib/reports.test.ts` (baru), `lib/firestore.ts`, `app/schedule/page.tsx`, `app/page.tsx`.

- [x] **T9 — Rilis v1.11.0** · S
  - Acceptance: versionCode 13 / versionName 1.11.0; `dist/AppAutomation-v1.11.0.apk` terbuka di emulator; `tasks/uji-hp.md` §Fase 3; admin web di-deploy (setelah owner OK).
  - Verify: `./gradlew test lint assembleRelease`; screenshot `dist/screens-v1.11.0/`.
  - Files: `app/build.gradle.kts`, `tasks/uji-hp.md`.

- [x] Review 5 sumbu (agent) → 1 kritis + 3 penting diperbaiki (e471ecd, 8d196cb).
- [~] **Checkpoint C (owner)** — owner OK 7 Des 08.50: push + deploy admin web ✅ (6e673e2, Vercel Ready); bagikan APK ke tim SETELAH cek laporan 1× (≥15.00 WIB, kuota Firestore pulih).
- [ ] ≥15.00 WIB: 1× REST GET `daily_reports` (hapus dok uji emulator bila ada) → cek log cron `/api/cron/daily` 14.00; kalau gagal karena kuota → `?dryRun=1` lalu jalankan sekali. Uji pakai emulator saja (A71 dipakai project lain).
