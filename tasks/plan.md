# Todo: v1.13.1 — Test pakai daftar app web terbaru + laporan `installed` — lihat `tasks/spec-v1.13.1.md`

Riwayat sebelumnya (Mode Malam v1.13.0) ada di git (`9d8884a`). Perintah: `./gradlew testDebugUnitTest` ·
`./gradlew assembleDebug` · `./gradlew lintDebug` · admin-web `npm test`. Commit per task. Emulator tanpa key event/tap buta.

- [x] **T1 ActiveList murni** — `firstFromServer(flow, timeout)` + `isFresh(now, at, maxAge)` di `domain/daily/ActiveList.kt`.
  - Terima: `ActiveListTest` hijau (cache→server, hanya cache→null, server kosong→Ok kosong, Error→null, batas 10 mnt).
- [x] **T2 Daftar segar dipakai** — `MasterAppRepository.fresh()` (memo 10 mnt, `lastServer`), dipakai `TestAllPlanner`,
  `SettingsViewModel.refreshMissing`, dan dipanggil di awal MULAI (`DayRunCoordinator`).
  - Terima: build + test hijau; tidak ada lagi `firstOrNull` cache di jalur Test/Pengaturan.
- [x] **T3 Laporan `installed`** — `DailyReport.build(installed)` + `DailyReporter` dari `lastServer`.
  - Terima: `DailyReportTest` hijau (terurut; null → field tidak ada).
- [x] **T4 Admin web** — `normalizeReport` membaca `installed?: string[]`.
  - Terima: `npm test` + lint hijau.
- [x] **T5 Rilis** — 1.13.1 / versionCode 18, lint, APK `dist/AppAutomation-v1.13.1.apk`, cek dokumen emulator berisi
  `installed`, review 5 sumbu, memori.

Review 5 sumbu (agent code-reviewer): REQUEST CHANGES → temuan 1–3 + saran diperbaiki (ff8842a, 4a77ab9) → APPROVE.
Runtime emulator `appautomation_uji` (tanpa MULAI): tidak crash; Pengaturan "221 app belum terpasang" = jumlah PUBLISHED
di server (dulu angka dari cache); Hari ini "Test semua …" sampai ada daftar server. Field `installed` di dokumen
laporan belum terlihat (emulator tidak MULAI) → cek dokumen HP tim pertama yang MULAI dengan v1.13.1.
