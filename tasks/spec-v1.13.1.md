# Spec: v1.13.1 — Test memakai daftar app web terbaru + laporan "terpasang"

> Status: DISETUJUI owner 10 Des 2026 ("oke do the best"). Open question 1 → biarkan dulu (L1). Asal: cek data `daily_reports` untuk Buku Aturan L2 (Penjaga Telegram).

## 1. Objective

**Bug (prioritas 1).** Saat MULAI, langkah Test mengambil daftar app web aktif (`master_apps` PUBLISHED) dengan
`observeActivePackages().firstOrNull { … }` (`TestAllPlanner.kt:39`). Listener Firestore selalu mengirim hasil **cache**
dulu, jadi Test memakai daftar lama. Cache hanya segar bila tester membuka tab Manual.

Bukti 9 Des (HP tim Lin · Galaxy A32): 13 app baru terpasang (task TEST_APP DONE), **0 dites**; yang dites 19 app lama
(app termuda terbit 19 Nov, semua lewat `deleteDate`). Sari · Galaxy A21s sama persis. Artinya app pembeli baru tidak
dites di HP mana pun yang tidak membuka tab Manual. Hal yang sama terjadi di Pengaturan HP → "app yang belum terpasang"
(`SettingsViewModel.refreshMissing`): app baru tidak muncul.

**Data untuk Penjaga (prioritas 2).** Laporan harian HP belum berisi app mana yang terpasang. Penjaga 21.30 di Hermes
butuh itu untuk pesan seperti "Sari 5/10 terpasang · belum: Kas Warung, …". Tambah satu field `installed`.

Pengguna: tester (tidak melihat perubahan apa pun di layar) dan owner (lewat Penjaga, nanti).

## 2. Perilaku

1. **Daftar app web segar.** Satu fungsi di `MasterAppRepository`, `fresh()`: menunggu hasil dari **server**
   (`fromCache == false`), paling lama 20 dtk. Hasil server diingat 10 mnt di memori, jadi panggilan berdekatan tidak
   membaca Firestore lagi. Server diam → kegagalan diingat 1 mnt (pemanggil lain tidak antre 20 dtk lagi), dan hasil
   **server** terakhir yang umurnya < 6 jam tetap dipakai (sinyal putus sebentar tidak menghentikan run). Tidak ada
   hasil server sama sekali → `null` = "tidak termuat". **Cache basi tidak pernah dipakai** untuk menentukan apa yang
   dites. (Review 10 Des.)
   - Hari ini (angka "Test semua") hanya membaca hasil server terakhir, tidak mengambil sendiri (kuota; "…" bila belum ada).
   - `TestAllPlanner.remaining()` dan `SettingsViewModel.refreshMissing()` memakai `fresh()`.
   - Akibat di layar yang sudah ada: offline → MULAI berhenti dengan pesan lama "Daftar app web tidak termuat — cek
     internet…"; Pengaturan → "Coba lagi". Tidak ada teks atau layar baru.
   - Tab Manual tidak diubah (listener hidup: cache dulu, lalu diperbarui server).
2. **Laporan `installed`.** `daily_reports/{date}_{deviceId}.installed` = daftar package app web (hasil server terakhir)
   yang terpasang di HP itu, diurutkan. Dihitung ulang tiap tick reporter (1 mnt, cek PackageManager, tanpa Firestore).
   - Belum ada hasil server di proses ini → field tidak ditulis (nilai lama tetap; reporter menulis dengan mergeFields).
   - `DayRunCoordinator` memanggil `fresh()` di awal MULAI, supaya `installed` sudah terisi sejak awal run, bukan
     baru saat tahap Test.
3. Versi **1.13.1 (versionCode 18)**. Admin web: `normalizeReport` membaca `installed` (opsional), belum ditampilkan.

## 3. Biaya Firestore

Re-listen query yang sama dalam 30 mnt memakai resume token, jadi yang dibayar hanya dokumen yang berubah. Query penuh
= ±221 baca. Yang mengambil hanya MULAI (awal + Test) dan Pengaturan HP saat dibuka: ≤ ±2–3 query penuh per HP per
hari, ±20 HP → ±9–13 rb baca/hari (kuota 50 rb). Hari ini tidak mengambil (review: tiap buka layar = ±35 rb/hari).
Cek kuota di Firebase console 1–2 hari setelah tim update.

## 4. Commands

```
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew lintDebug
cd admin-web && npm test && npm run lint && npm run build
```

## 5. Struktur (file yang disentuh)

```
app/src/main/java/com/appautomation/
  data/repository/MasterAppRepository.kt   + fresh(), lastServer, memo
  domain/daily/ActiveList.kt (baru)        fungsi murni: firstFromServer(flow, timeout), isFresh(now, at, maxAge)
  service/TestAllPlanner.kt                pakai fresh()
  service/DayRunCoordinator.kt             fresh() di awal MULAI
  service/DailyReporter.kt                 installed dari lastServer
  domain/daily/DailyReport.kt              build(..., installed: Set<String>?)
  presentation/viewmodel/SettingsViewModel.kt  pakai fresh()
app/src/test/.../domain/daily/ActiveListTest.kt (baru), DailyReportTest.kt
admin-web/lib/reports.ts (+test)           installed?: string[]
app/build.gradle.kts                        1.13.1 / 18
```

## 6. Code style

Seperti kode sekitar: KDoc pendek bahasa Inggris, fungsi murni di `domain/daily`, inject lewat Hilt.

```kotlin
/** First server answer (never the stale cache); null when the server stays silent [timeoutMs]. */
suspend fun firstFromServer(answers: Flow<ActivePackages>, timeoutMs: Long): ActivePackages.Ok? =
    withTimeoutOrNull(timeoutMs) { answers.filterIsInstance<ActivePackages.Ok>().firstOrNull { !it.fromCache } }
```

## 7. Testing

- Unit `ActiveListTest` (coroutines-test): cache dulu lalu server → hasil server; hanya cache → null setelah timeout;
  server kosong (memang tidak ada app) → Ok kosong, bukan null; Error lalu selesai → null; `isFresh` batas 10 mnt.
- Unit `DailyReportTest`: `installed` ditulis terurut; `null` → field tidak ada.
- admin-web: `normalizeReport` dengan/tanpa `installed`, nilai bukan string dibuang.
- Runtime (emulator AVD uji, tanpa key event/tap buta): pasang build, buka app, cek `daily_reports` emulator berisi
  `installed`. Uji MULAI penuh di emulator = task asli tim → **tidak** dijalankan tanpa izin owner.

## 8. Boundaries

- **Always:** test dulu, commit per task, kuota Firestore dihitung.
- **Ask first:** push ke GitHub; membagikan APK (owner yang membagikan); menjalankan MULAI di emulator.
- **Never:** layar/teks/izin baru; status opt-in (tidak bisa diketahui pasti — di luar cakupan); mengubah arti "app aktif"
  (tetap master PUBLISHED); A71.

## 9. Success criteria

1. Test semua memakai daftar server: app yang terbit hari ini dan terpasang ikut dites (unit test + logika terbukti).
2. Cache basi tidak pernah dipakai sebagai daftar Test; offline → pesan "tidak termuat" yang sudah ada.
3. Laporan berisi `installed` yang benar (cek dokumen emulator).
4. Semua test, lint, build hijau (app + admin-web). APK `dist/AppAutomation-v1.13.1.apk`.

## 10. Out of scope

Opt-in per app; jatah HP / hapus app lewat `deleteDate` (L1, ditunda); Penjaga Hermes (spec terpisah setelah ini);
menampilkan `installed` di admin web.

## 11. Open questions

1. App lama yang sudah lewat `deleteDate` tapi masih terpasang (19 app di Lin/Sari) **tetap ikut dites** setelah perbaikan,
   karena master-nya masih PUBLISHED. Ini memakan waktu Test (±1,4 mnt/app). Biarkan dulu (saran), atau ikut dibereskan
   di L1?
