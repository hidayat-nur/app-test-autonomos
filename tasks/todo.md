# Todo: Rombak UI Mode Malam — lihat `tasks/plan.md`, `tasks/spec-rombak-malam.md`

Perintah: `./gradlew testDebugUnitTest` · `./gradlew assembleDebug` · `./gradlew lintDebug`.
Commit per task. Emulator saja (A71 jangan), tanpa key event. Push hanya di T11.

- [ ] **T1 Fondasi malam** — `NightTokens` (spec §4, warn oranye) + tema selalu gelap + Plex Sans Condensed Bold +
  `displayLarge` 88 / `displayMedium` 32 condensed tnum. Kontras dihitung dan ditulis di komentar token.
  - Terima: build hijau; semua layar lama tampil gelap tanpa teks tak terbaca (screenshot Hari ini + Pengaturan).
  - File: `theme/Tokens.kt`, `theme/Theme.kt`, `theme/Typography.kt`, `res/font/*`.
- [ ] **T2 DayRingModel untuk angka besar** — field `stageName`, `countDone/countTotal`, `appName`, `remaining`,
  `StageRow.fraction`. Test unit diperluas.
  - Terima: `DayRingModelTest` hijau termasuk kasus berjalan, dijeda, selesai, idle.
  - File: `viewmodel/DayRingModel.kt`, `test/.../DayRingModelTest.kt`.
- [ ] **T3 Komponen khas** — `StartOrb` (bulat amber + bezel, tekan = tenggelam + getar), `BigCount` (angka roll per
  digit, mengecil otomatis), `StageSegments`, `SummaryRows`.
  - Terima: build hijau; tiap komponen punya `@Preview`; reduced-motion dihormati.
  - File: `components/night/*.kt`.
- [ ] **T4 Hari ini** — `NightDay` menggantikan `DayRing` (LOADING/IDLE/RUNNING/PAUSED/DONE/ENDED/NOTHING_LEFT),
  transisi bola → angka, kepala layar ("Hai, Linda" kecil + tanggal + ikon), tanggal lain tetap daftar.
  - Terima: semua mode tampil sesuai spec §6; `DayRing.kt` dihapus; build + test hijau.
  - File: `screens/TodayScreen.kt`, `components/night/NightDay.kt`, `components/DayRing.kt`.
- [ ] **T5 Verifikasi CP1** — screenshot emulator 360/411dp × font 1.0/1.3 (IDLE, BERJALAN via wifi mati, SELESAI bila
  bisa), dilihat sendiri; APK debug `dist/AppAutomation-v1.13.0-cp1.apk` untuk dicoba owner.
  - **CHECKPOINT 1 — STOP, owner mencoba di HP tim.**
- [ ] **T6 Nav bawah + chrome** — item aktif garis amber di atas ikon (bukan pil), tombol sekunder lewat theme.
- [ ] **T7 Progres (RunScreen)** — angka besar + segmen + baris ringkasan + Jeda/Hentikan.
- [ ] **T8 Manual + App gagal** — baris task tanpa kartu, strip status 3dp.
- [ ] **T9 Riwayat + Pengaturan HP + dialog identitas + sheet** — dikulit ulang, isi tetap.
- [ ] **T10 Uji tukar buta** (house-ui §2e D, ≥3 penguji per versi) + perbaikan temuan jelas.
  - **CHECKPOINT 2 — owner.**
- [ ] **T11 Review 5 sumbu + rilis** — v1.13.0 (versionCode 16), `dist/AppAutomation-v1.13.0.apk`, grep hex/fontSize = 0,
  registri identitas diperbarui, handoff memori.
