# Spec: Hemat baca Firestore (7 Des 2026)

## Objective
Kuota baca harian Firestore `app-automation-1d01e` (50.000/hari, paket gratis) habis 7 Des ±08.05 WIB. Saat itu
HP tim tidak bisa memuat task, proxy AI gagal, dan admin web rusak sampai reset ±15.00 WIB. Jumlah app dan HP akan
terus bertambah, dan owner akan pindah ke Blaze + budget alert. Karena itu pemakaian harus hemat supaya tagihan tidak
ikut naik berlipat.

Hasil ukur di kode (7 Des, rinciannya ada di percakapan):
1. **Admin web, halaman Master** (`app/page.tsx`): sekali buka membaca seluruh `master_apps` (±2.000 dokumen) dua kali
   (`loadCounts` + `loadApps`). Setiap ganti tab membaca seluruh koleksi lagi. Perkiraan ±60.000 baca/hari.
2. **Listener di HP**: v1.11.0 menambah listener `daily_tasks` di `DailyReporter` yang hidup seharian, karena aksesibilitas
   membuat app tetap hidup. Setiap HP menyambung ulang setelah putus lebih dari 30 menit, semua task hari itu terbaca ulang.
3. **Cron harian, tombol Copy URL, halaman Earnings**: masing-masing membaca seluruh `master_apps`.

Sukses = tampilan dan perilaku sama persis di mata owner, HP tim, dan Hermes, tetapi jumlah dokumen yang dibaca per
aksi turun drastis.

## Cakupan (keputusan owner 7 Des: A + B + C; APK ditahan sampai v1.11.1)
- **A. Halaman Master**
  - Angka di tab dihitung pakai agregasi `count()` untuk DRAFT, PUBLISHED, ARCHIVED (±1 baca per 1.000 dokumen).
    Angka RATE_TODAY, DELETE_TODAY, dan WARNING diambil dari query kecil berfilter (`rateDate == hari ini`,
    `deleteDate == hari ini`, `warning == true`) lalu disaring di klien seperti sekarang.
  - Daftar per tab cukup mengambil yang sesuai tab:
    - ALL → `status in [DRAFT, PUBLISHED]`
    - DRAFT/PUBLISHED → `status ==`
    - ARCHIVED → `status == ARCHIVED`
    - RATE_TODAY/DELETE_TODAY → `rateDate/deleteDate == tanggal`
    - WARNING → `warning == true`
  - Copy Accept URL dan Copy Play URL memakai query ALL (aktif).
- **B. Pelapor HP (v1.11.1)**: `DailyReporter` membaca daftar task hari itu dari **cache lokal** Firestore
  (`Source.CACHE`, 0 baca server) tiap tick 1 menit. Listener 24 jam dicabut. Kalau cache kosong, laporan tidak ditulis,
  sama dengan aturan sekarang "tanpa daftar placeholder".
- **C. Cron dan Earnings**
  - `pushRating` memakai `rateDate == tanggal`.
  - `uninstall-public` memakai query aktif.
  - Earnings mengambil `createdAt` dalam rentang filter yang dipilih (bulan ini sebagai default). "Semua waktu" tetap
    membaca semua.

## Di luar cakupan
Listener HP lain (`daily_tasks` di layar Hari ini, `master_apps` PUBLISHED/warning): sudah hidup hanya selama layarnya
terbuka. Akan diukur ulang setelah A–C. Juga di luar cakupan: paginasi tab ARCHIVED, mengubah rules Firestore,
upgrade Blaze (owner sendiri).

## Tech Stack
Admin web: Next.js 15 + Firebase Web SDK 12 (`getCountFromServer`, `where in`). App: Kotlin, Firestore Android SDK
(`get(Source.CACHE)`), Hilt, coroutines.

## Commands
- App: `./gradlew test` · `./gradlew lint` · `./gradlew assembleRelease`
- Admin: `cd admin-web && npm test && npm run lint && npm run build`

## Project Structure
- `admin-web/lib/firestore.ts`: query baru (`getActiveMasterApps`, `getMasterAppsOn(field, date)`,
  `getWarningMasterApps`, `countMasterApps`, `getMasterAppsCreatedBetween`)
- `admin-web/lib/master-tabs.ts` (baru): aturan saring per tab yang murni + test
- `admin-web/app/page.tsx`, `app/earnings/page.tsx`, `lib/cron-jobs.ts`
- `app/.../data/repository/DailyTaskRepository.kt` (`cachedTasks`), `service/DailyReporter.kt`

## Code Style
Ikuti gaya yang sudah ada: fungsi Firestore kecil di `lib/firestore.ts`, aturan murni di `lib/*.ts` dengan `node --test`.
Komentar pendek menjelaskan *kenapa* (biaya baca), contoh:
```ts
// One count per status tab: ±1 read per 1,000 docs instead of reading every master app.
```

## Testing Strategy
- Murni: `lib/master-tabs.test.ts` membuktikan saringan per tab sama dengan perilaku lama (fixture semua status,
  termasuk DELETED/ARCHIVED, tanggal rate/delete, warning).
- Android: test untuk bagian murni pelapor kalau ada yang dipisah. `./gradlew test` hijau.
- Runtime (setelah kuota pulih ≥15.00, hemat): satu kali buka halaman Master lewat `npm run build && npm start`
  (bukan dev, karena StrictMode membaca dobel). Angka tab dan daftar harus sama dengan hitungan lama. Cron dijalankan
  dengan `?dryRun=1`.

## Boundaries
- **Always**: nama field/koleksi `master_apps`, `daily_tasks`, `daily_reports` tetap. Hermes memakai `clientName`,
  `packageName`, `status`, `publishedAt`, `date`, `taskType`. Commit per task. Test hijau sebelum commit.
- **Ask first**: menambah composite index di Firestore, mengubah data atau status yang tersimpan, membagikan APK.
- **Never**: run penuh atau menyentuh A71; kirim key event/tap buta ke emulator; buka admin web berulang di mode dev
  saat kuota menipis.

## Success Criteria
1. Buka halaman Master (tab ALL) membaca ≤ (jumlah app DRAFT+PUBLISHED) + jumlah app rate/delete/warning hari ini
   + ±5, bukan lagi ±4.000. Angka di tab dan isi daftar sama dengan versi lama.
2. Ganti tab hanya membaca dokumen tab itu.
3. Cron `pushRating` dan `uninstall-public` memberi hasil yang sama (dryRun) tanpa membaca seluruh koleksi.
4. Earnings bulan ini: total sama dengan versi lama untuk bulan yang sama.
5. v1.11.1: `DailyReporter` tidak lagi memasang listener Firestore. Laporan tetap terisi setelah run di emulator.
6. Semua test lulus, lint 0 error, build lulus.

## Diterima setelah review (7 Des)
- Laporan HP bisa telat untuk task yang ditambah atau dihapus di tengah hari, sampai HP membuka layar Hari ini atau MULAI.
  Saat itu cache diperbarui dari server. Tim run jam 20.00 dari layar itu, jadi laporan malam tetap memuat daftar
  task yang benar. Di siang hari, task baru tampil sebagai "belum ada HP lapor", bukan "N HP belum".

## Open Questions
- Apakah ada dokumen `master_apps` dengan `status` kosong atau di luar 4 nilai itu? Kalau ada, query `in [DRAFT,
  PUBLISHED]` akan melewatkannya, padahal versi lama menampilkannya di ALL. Ini juga berlaku untuk Copy URL dan
  daftar cron uninstall. **Cek ≥15.00**: hitung total lalu bandingkan
  dengan jumlah per status (±5 baca).
- Dokumen tanpa `createdAt`: query lama (`orderBy createdAt`) diam-diam melewatkannya, query baru menyertakannya.
  Cek ≥15.00: count semua dokumen vs count dengan `orderBy('createdAt')`.
- `where('status','in',…)` dengan `orderBy('createdAt')` butuh composite index. Hindari dengan mengurutkan di klien.
