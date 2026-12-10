# Spec v1.14.0 — Firestore hemat + aman (10 Des 2026)

Owner: "do the best, APK dibagikan nanti malam, perbaiki sekalian". Sebelumnya: v1.13.1 (`tasks/archive-2026-12-*-v1.13.1.md`).

## 1. Masalah
- **Kuota baca** (gratis 50 rb/hari): perkiraan 20–45 rb/hari. Terbesar: tiap HP membaca 220 master PUBLISHED 2–3×/malam
  (`fresh()`, memo 10 mnt), tab Manual memantau 220 master terus (listener ViewModel, baca ulang tiap sambung ulang),
  AI proxy 2 baca/panggilan, halaman Master admin membaca ulang ±300 dok tiap aksi. 7 Des kuota habis → HP tim berhenti.
- **Keamanan**: aturan Firestore `allow read, write: if true` (sejak Des 2025); admin web `app-test-autonomos.vercel.app`
  terbuka tanpa login. Siapa pun yang membongkar APK bisa baca/ubah/hapus semua (termasuk login akun uji pembeli).

## 2. Perilaku baru
**HP (APK v1.14.0)**
1. **Sidik daftar app aktif**: sebelum membaca ulang 220 dokumen, HP menanyakan server `count + sum(updatedAt)` master
   PUBLISHED (1 baca agregasi). Sama dengan daftar yang dipegang → daftar itu dipakai lagi (tetap jawaban server, bukan
   cache). Beda / belum punya → baca penuh. Semua penulis master (admin, cron, Hermes, L3) mengisi `updatedAt`.
   Jawaban tanpa sidik ulang hanya ≤2 mnt. Aturan lain v1.13.1 tetap (tunggu server 20 dtk, gagal diingat 1 mnt,
   fallback server <6 jam, "Coba lagi").
2. **Tab Manual** memakai `fresh()` (sekali saat dibuka / "Coba lagi"), bukan listener hidup.
3. **Login anonim Firebase** saat app mulai (tanpa layar, tanpa langkah tester; gagal → app tetap jalan seperti sekarang).
   Laporan harian menulis `authUid` → bisa dicek semua HP sudah login sebelum aturan dikunci.

**Admin web (langsung live lewat Vercel)**
4. **Password** untuk semua halaman admin (Basic Auth, env `ADMIN_PASSWORD`; tanpa env = tidak dikunci agar tidak
   terkunci sendiri). `/api/*` tidak ikut (HP memanggil `/api/ai/chat`, Vercel cron `/api/cron`).
5. **AI proxy**: total harian dibaca dari server paling sering 1×/menit per instance (bukan tiap panggilan).
6. **Halaman Master**: setelah aksi, hitungan tab tidak dibaca ulang bila tidak perlu (detail di plan).

**Belum (tahap 3, setelah semua HP v1.14 — cek `authUid` di daily_reports)**: kunci aturan Firestore (`request.auth != null`,
tulis master/task hanya admin), admin web + AI proxy login dulu. Draf aturan: `firestore.rules` (TIDAK di-deploy).

## 3. Selesai bila
- Unit test sidik (sama → pakai lagi tanpa baca penuh; beda/kosong/gagal → aturan lama) hijau; semua test lama hijau.
- `./gradlew assembleRelease` → `dist/AppAutomation-v1.14.0.apk` (versionCode 19), emulator: buka app, Hari ini,
  Pengaturan, tab Manual tanpa crash; log menunjukkan login anonim + sidik.
- Admin: tanpa password → 401; dengan password → halaman tampil; `/api/ai/chat` tidak minta password. Build + lint hijau.
- Review 5 sumbu, push.

## 4. Di luar cakupan
Paket Blaze; App Check; login owner di admin (tahap 3); perubahan alur L1; tampilan.
