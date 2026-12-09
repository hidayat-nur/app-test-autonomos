# Spec: Langkah 0 — identitas tester + rilis v1.12.0 ke tim

Bagian dari rencana 9 Des 2026 (Telegram satu pintu + Penjaga + jatah HP). Langkah 0 menyiapkan dasarnya: semua HP tim
memakai versi terbaru yang mengirim laporan, dan tiap laporan membawa **nama tester**.

## Objective
- **Masalah:** HP tim masih banyak di versi lama (Accept manual → Error 429, tanpa laporan). Laporan HP versi baru memakai
  nama "Samsung SM-A155F · 7f2c" yang susah dikenali owner. Commit hemat-Firestore (H1–H6) masih lokal, belum di-push.
- **Pengguna:** tester (HP tim) dan owner (admin web, nanti Telegram).
- **Sukses:** semua HP tim memakai v1.12.0; tiap HP punya identitas tester; admin web halaman Jadwal menampilkan
  "Linda · Galaxy A71 · border11"; admin web hemat-Firestore sudah live.

### Perilaku identitas tester (keputusan owner 9 Des)
1. Saat app dibuka dan identitas **belum lengkap** → dialog "Kenalan dulu, ya" yang **tidak bisa ditutup** (tanpa Batal,
   Back tidak menutup); MULAI tidak bisa ditekan selama dialog tampil. Dua isian:
   - **Nama kamu** (wajib, 1–24 karakter, dirapikan).
   - **Email Google yang login di HP ini** (wajib, harus memuat `@`) — disimpan ke `RegisterProfileStore.email` yang sudah
     ada (dipakai AI daftar via Google), tidak dobel.
2. Layar HP: judul Hari ini (tanggal hari ini saja) = **"Hai, <nama>"**, tanggal di bawahnya. Hari lain tetap
   "Kemarin"/"Besok"/"Task".
   **Nama HP otomatis** (owner 9 Des): `Settings.Global.DEVICE_NAME` (mis. "Galaxy A71", tanpa izin), cadangan
   "Merek Model" dari `Build` bila kosong; maks 24 karakter.
3. **Pengaturan HP**: bagian "Identitas tester" (nama, email + Simpan) untuk mengubah kapan saja; menggantikan
   isian lama "Email akun Google tester (opsional)".
4. Laporan `daily_reports`: `phone` = **"<nama> · <nama HP> · <email sebelum @>"**, mis. "Linda · Galaxy A71 · border11".
   Field baru `tester` = nama. **Email lengkap tidak pernah dikirim** (rules Firestore masih terbuka). Identitas belum
   lengkap → label lama ("Samsung SM-A155F · 7f2c").
5. Ganti identitas → laporan berikutnya (≤1 menit) memakai label baru.
6. **Layar tester netral** (owner 9 Des): tidak menyebut laporan/admin. Dialog: "Isi sekali saja. Bisa diubah nanti di
   Pengaturan HP."; kartu Pengaturan tanpa baris "Dikirim ke admin".

### H7 (tertunda dari 7 Des, lihat `tasks/todo.md`)
Cek data/laporan/cron seperlunya, buka Master sekali, lalu push (= deploy Vercel admin web).

## Tech Stack
Android Kotlin 1.9.20, Compose M3, Hilt, SharedPreferences (pola `DeviceIdStore`), Firestore. Admin web Next.js 15 (tanpa
perubahan kode — `phone` sudah ditampilkan apa adanya).

## Commands
- `./gradlew test` · `./gradlew lint` · `./gradlew assembleRelease`
- `cd admin-web && npm test && npm run lint && npm run build`
- Emulator saja (A71 jangan dipakai).

## Project Structure (file yang disentuh)
- `domain/daily/TesterIdentity.kt` (baru, murni): rapikan nama/HP, cek email, `label()`
- `domain/daily/DailyReport.kt`: `phoneLabel(...)` menerima nama; `build(...)` menambah `tester`
- `data/repository/TesterIdentityStore.kt` (baru): simpan/baca nama (email tetap di `RegisterProfileStore`); nama HP
  dibaca saat lapor
- `service/DailyReporter.kt`: pakai nama dari store
- `presentation/ui/screens/TodayScreen.kt` + `TodayViewModel.kt`: judul "Hai, <nama>" + dialog wajib
- `presentation/ui/screens/PermissionsScreen.kt` + `SettingsViewModel.kt`: bagian "Nama tester"
- `app/build.gradle.kts`: v1.12.0 (versionCode 15); `tasks/uji-hp.md`: daftar cek

## Code Style
Ikuti kode sekitar: logika murni di `domain/` + unit test; UI teks Indonesia inline; token `t.*`/`AppSpace.*`.
```kotlin
object TesterIdentity {
    const val MAX = 24
    /** "  linda   sari " → "linda sari"; blank → null; too long → cut to [MAX]. */
    fun clean(raw: String): String? =
        raw.trim().replace(Regex("\\s+"), " ").take(MAX).trim().ifEmpty { null }
    /** "Linda · Galaxy A71 · border11" — the email's local part only, never the whole address. */
    fun label(name: String, phone: String, email: String): String = "$name · $phone · ${email.substringBefore('@')}"
}
```

## Testing Strategy
- Unit (JUnit, `app/src/test`): `TesterIdentityTest` (rapikan, kosong, panjang, email tanpa @, label hanya bagian
  sebelum @), `DailyReportTest` (label dengan/tanpa identitas, field `tester` ada/tidak, tidak ada `@` di dokumen).
- Emulator: install di atas versi lama (data tetap), dialog muncul sekali, judul "Hai, …", ganti nama di Pengaturan,
  laporan di Firestore memuat `tester` (1× GET), dialog tidak muncul lagi setelah buka ulang.

## Boundaries
- **Always:** test + lint sebelum commit; commit per task; screenshot terang + gelap + font 1.3 di 360 dp.
- **Ask first:** apa pun yang mengubah alur MULAI; membagikan APK (owner yang membagikan).
- **Never:** pakai A71; kirim tap/key buta ke emulator (memuat task asli); nama tester jangan dipakai sebagai id dokumen.

## Success Criteria
- [ ] Install baru / update dari versi tanpa nama → dialog muncul, tidak bisa ditutup tanpa nama valid.
- [ ] Setelah Simpan: judul "Hai, <nama>"; buka ulang app → dialog tidak muncul.
- [ ] Pengaturan HP → ubah nama → judul dan laporan berikutnya ikut berubah.
- [ ] `daily_reports` memuat `tester` dan `phone = "Linda · Galaxy A71 · border11"` (tanpa `@`); admin web Jadwal menampilkannya.
- [ ] Semua test + lint hijau; H7 selesai; admin web ter-deploy; `dist/AppAutomation-v1.12.0.apk` siap untuk owner.

## Open Questions
- Tidak ada. (Batas 24 karakter per isian = asumsi.)
