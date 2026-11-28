# Plan — Rombak Android App v2

> Sumber: `SPEC.md` (produk) + `tasks/spec-visual.md` (visual). Satu task = satu commit. Checklist eksekusi: `tasks/todo.md`.

## Arsitektur singkat
- **Logika murni** (`domain/daily`) tanpa `android.*`: planner antrian langkah, heuristik login, kamus tombol,
  turunan status, progres. Semua ber-unit-test JVM.
- **Langkah** (`service/daily/steps`) = kelas kecil `suspend fun run(ctx): StepResult`, memakai helper
  accessibility + `AppLauncher` + `PackageManager`. Tiap langkah punya timeout dari `DailyRunTimings`.
- **Orkestrator** `DailyRunManager` (singleton Hilt): `StateFlow<DailyRunState>`, tulis status ke Room
  **sebelum** dan **sesudah** tiap langkah, pause/stop/resume, tidak jalan bersamaan `AutomationManager`.
- **UI** dibangun di atas token (`Tokens.kt`) + komponen bersama; layar hanya menyusun komponen.

## Dependency
```
A1–A4 bug (independen)
A5 Room status ─┐
A6 domain login/tombol ─┤
A7 domain planner/status ─┼→ A8 helper accessibility → A9 steps → A10 DailyRunManager + FG service
B1 tokens/theme/font → B2 komponen → B3 Hari ini (butuh A10, A5, A7) → B4 Jalankan (A10) → B5 nav+Test+Izin → B6 Riwayat
C1 review 5 sumbu → C2 lint/simplify → C3 handoff memori
```

## Phase A — Bug & mesin pipeline (tanpa UI baru)
- [ ] **A1** B1: guard relaunch browser hanya saat sesi gesture aktif. _(XS)_ AC: buka Chrome tanpa otomasi → tidak ada BACK.
- [ ] **A2** B2 + B4: `openUrlSafely()` + `Locale.US` untuk kunci tanggal. _(S)_ AC: URL kosong → toast, tidak crash.
- [ ] **A3** B3: deklarasi `POST_NOTIFICATIONS`, minta izin di layar izin, `lintDebug` 0 error NotificationPermission. _(S)_
- [ ] **A4** B5 + B7: guard `isRunning()` sebelum Test/Rating; tandai "tested today" saat app sukses. _(S)_
- [ ] **A5** Room: `TaskRunStatus` entity + DAO + `TaskStatusRepository`, DB v2. _(S)_ AC: upsert & flow per tanggal.
- [ ] **A6** Domain: `NodeSnapshot`, `ButtonText`, `LoginFormHeuristics` + test. _(M)_
- [ ] **A7** Domain: `DailyRunPlanner`, `RunProgress`, `TaskStatusDerivation` + test. _(M)_
- [ ] **A8** Accessibility helper: `snapshotTree()`, `clickFirst(texts, timeout)`, `awaitPackage(pkg)`, `awaitInstalled(pkg)`, `awaitGone(texts)`. _(M)_
- [ ] **A9** Steps: Uninstall, OptIn, Install, Login, Update, Rate + `DailyRunTimings`. _(L)_
- [ ] **A10** `DailyRunManager` + integrasi `AutomationForegroundService` (notifikasi tahap/progres/pause/stop) + `RunLock` dengan `AutomationManager`. _(L)_
- **Checkpoint A:** `assembleDebug` + `testDebugUnitTest` hijau; pipeline bisa dipicu dari tombol sementara di DailyTaskScreen lama.

## Phase B — Visual & layar
- [ ] **B1** `Tokens.kt` (light+dark, kontras di komentar), `Theme.kt` dynamic OFF, `Type.kt` IBM Plex Sans, status bar ikut permukaan. _(M)_
- [ ] **B2** Komponen: `StatusChip`, `TaskCard`, `StageRail`, `RunButton`, `EmptyState`, `ErrorState`, `SkeletonList`, `CredentialSheet`, `SectionHeader`. _(M)_
- [ ] **B3** `TodayScreen` + `TodayViewModel` (status turunan, tombol besar, sheet mulai, 4 state, manual per item). Hapus `DailyTaskScreen`. _(L)_
- [ ] **B4** `RunScreen` + `RunViewModel` (gabung `DailyRunState` & `AutomationState`), ringkasan akhir + "Coba lagi yang gagal". Hapus `MonitoringScreen`. _(M)_
- [ ] **B5** `MainActivity` bottom nav Hari ini · Test · Riwayat; `TestScreen` (poles App Selection pakai token/komponen); `PermissionsScreen` poles + notif + catatan akun. _(M)_
- [ ] **B6** `HistoryScreen` + `HistoryViewModel`. _(S)_
- **CHECKPOINT 1 owner:** screenshot emulator light+dark: Hari ini (isi/kosong/gagal), Jalankan, Test, Riwayat, Izin.

## Phase C — Review & serah terima
- [ ] **C1** Review 5 sumbu (`/review`), perbaiki temuan. 
- [ ] **C2** `lintDebug` bersih, grep hex/fontSize = 0, simplify.
- [ ] **C3** Memori handoff + daftar uji manual di HP untuk operator.

## Risiko
| Risiko | Mitigasi |
|---|---|
| Teks tombol Play Store/dialog hapus beda per OEM/locale | Kamus id+en, cocokkan contentDescription juga; gagal → `PERLU_MANUAL`, bukan hang |
| Chrome belum login akun tester → tombol "Become a tester" tak ada | Deteksi teks "Sign in"/"Masuk" → `PERLU_MANUAL` dengan alasan jelas |
| Form login app beragam (Google sign-in, OTP) | Heuristik hanya untuk form user+pass; selain itu `PERLU_MANUAL` + sheet kredensial |
| Install besar > 4 menit | Timeout bisa dinaikkan di `DailyRunTimings`; status `GAGAL` "timeout install" bisa Coba lagi (akan lanjut karena Play Store meneruskan unduhan) |
| Overlap dengan Test/Rating lama | `RunLock` satu pemilik; tombol lain disabled + keterangan |
| Tidak ada HP fisik di sesi ini | Verifikasi unit + emulator untuk UI; alur Play Store wajib diuji operator (daftar uji di C3) |
