# Todo: Langkah 0 — lihat `tasks/plan.md`, `tasks/spec-langkah0.md`

Perintah: `./gradlew test` · `./gradlew lint` · `cd admin-web && npm test && npm run lint && npm run build`.
Commit per task. Push hanya di T6 (push = deploy Vercel). Emulator saja (A71 jangan).

- [x] **T1 — Domain identitas tester** · S
  - Acceptance: `TesterIdentity.clean` (rapikan spasi, ≤24, kosong=null), `validEmail`, `deviceName(settings, maker, model)`,
    `label(name, phone, email)` = "Linda · Galaxy A71 · border11" (tanpa `@`). `DailyReport.build` menerima `tester: String?`
    (field `tester` hanya bila ada).
  - Verify: `TesterIdentityTest`, `DailyReportTest`; `./gradlew test`.
  - Files: `domain/daily/TesterIdentity.kt` (baru), `domain/daily/DailyReport.kt`, 2 test.

- [x] **T2 — Store + pelapor** · S
  - Acceptance: `TesterIdentityStore` (nama di prefs, `StateFlow`), `identity` = nama + email dari `RegisterProfileStore`
    (lengkap bila keduanya ada); `DailyReporter` menulis label & `tester` terkini dan menulis ulang saat identitas berubah.
  - Verify: `./gradlew test lint`.
  - Files: `data/repository/TesterIdentityStore.kt` (baru), `data/repository/RegisterProfileStore.kt`, `service/DailyReporter.kt`.

- [x] **T3 — Hari ini: dialog wajib + sapaan** · M
  - Acceptance: identitas belum lengkap & run tidak aktif → dialog 2 isian (nama, email Google) tanpa Batal, Back tidak
    menutup, Simpan aktif bila valid; judul hari ini "Hai, <nama>".
  - Verify: emulator (tanpa menekan MULAI), screenshot.
  - Files: `presentation/viewmodel/TodayViewModel.kt`, `presentation/ui/screens/TodayScreen.kt`, `components/IdentityDialog.kt` (baru).

- [x] **T4 — Pengaturan HP: Identitas tester** · S
  - Acceptance: bagian "Identitas tester" (nama + email + Simpan) menggantikan "Email akun Google tester (opsional)";
    tanpa menyebut admin/laporan (owner 9 Des: layar tester netral).
  - Verify: emulator, screenshot.
  - Files: `presentation/viewmodel/SettingsViewModel.kt`, `presentation/ui/screens/PermissionsScreen.kt`.

- [x] Checkpoint A: test + lint hijau; screenshot 360 dp terang/gelap/font 1.3.

- [x] **T5 — v1.12.0 (versionCode 15)** · XS
  - Files: `app/build.gradle.kts`, `tasks/uji-hp.md` (§Langkah 0).

- [x] Review 5 sumbu (agent) + perbaikan: 1 kritis (email di kolom nama → dipotong sebelum @), 3 penting (dialog saat state belum terbaca, email lama prefill, `tester` selalu ditulis) + save @Synchronized.

- [~] **T6 — H7 + rilis** · S — 9 Des 22.10: master_apps 1763 = 48+220+1494+1 = count(orderBy createdAt) ✅; daily_reports
      hanya 1 dok uji emulator 7 Des → dihapus (belum ada HP tim yang melapor); cron 14.36 WIB buat 7 RATE + DELETE ✅;
      admin 35 test + build hijau; push 97625d7 → Vercel Production Ready ✅; `dist/AppAutomation-v1.12.0.apk` (15/1.12.0)
      terbuka di emulator. **Sisa:** owner buka Master sekali; laporan bernama dicek dari HP tim pertama yang update
      (emulator tak bisa memicu laporan tanpa menyentuh task asli).
  - Acceptance:
    - count `master_apps` total vs per status cocok (kalau tidak, tanya owner).
    - 1× GET `daily_reports`: bentuk benar, dok uji emulator lama dihapus; laporan emulator v1.12.0 memuat `tester`, tanpa `@`.
    - log cron 14.00 hari ini sehat (kalau gagal kuota → `?dryRun=1` lalu sekali).
    - Master dibuka sekali via `npm start` (profil bordercell): angka & daftar sama.
    - push → Vercel Ready → `dist/AppAutomation-v1.12.0.apk` diserahkan ke owner.
