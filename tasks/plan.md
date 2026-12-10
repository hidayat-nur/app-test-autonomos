# Todo: v1.13.1 — Test pakai daftar app web terbaru + laporan `installed` — lihat `tasks/spec-v1.13.1.md`

Riwayat sebelumnya (Mode Malam v1.13.0) ada di git (`9d8884a`). Perintah: `./gradlew testDebugUnitTest` ·
`./gradlew assembleDebug` · `./gradlew lintDebug` · admin-web `npm test`. Commit per task. Emulator tanpa key event/tap buta.

- [ ] **T1 ActiveList murni** — `firstFromServer(flow, timeout)` + `isFresh(now, at, maxAge)` di `domain/daily/ActiveList.kt`.
  - Terima: `ActiveListTest` hijau (cache→server, hanya cache→null, server kosong→Ok kosong, Error→null, batas 10 mnt).
- [ ] **T2 Daftar segar dipakai** — `MasterAppRepository.fresh()` (memo 10 mnt, `lastServer`), dipakai `TestAllPlanner`,
  `SettingsViewModel.refreshMissing`, dan dipanggil di awal MULAI (`DayRunCoordinator`).
  - Terima: build + test hijau; tidak ada lagi `firstOrNull` cache di jalur Test/Pengaturan.
- [ ] **T3 Laporan `installed`** — `DailyReport.build(installed)` + `DailyReporter` dari `lastServer`.
  - Terima: `DailyReportTest` hijau (terurut; null → field tidak ada).
- [ ] **T4 Admin web** — `normalizeReport` membaca `installed?: string[]`.
  - Terima: `npm test` + lint hijau.
- [ ] **T5 Rilis** — 1.13.1 / versionCode 18, lint, APK `dist/AppAutomation-v1.13.1.apk`, cek dokumen emulator berisi
  `installed`, review 5 sumbu, memori.
