# Spec Fase 3 — Lebih pintar (v1.11.0)

Asal: `tasks/analisa-2026-12.md` §6 Fase 3 + "di luar cakupan" `tasks/spec-fase2.md` + catatan terbuka handoff 7 Des.
Standar: `house-ui` §3/§4 (identitas "Papan Operator" tetap, `tasks/spec-visual.md`). Jaga "scope sederhana":
mentok → manual, tanpa izin/layar setup baru. Status: **DISETUJUI owner 7 Des 2026** (lihat "Keputusan owner").

## Objective
Fase 1–2 membuat app benar dan jelas *selama* jalan. Fase 3 menjawab dua hal *sesudah* jalan:
1. **Tester:** "MULAI sudah selesai — apa yang masih harus saya kerjakan sendiri?" Sekarang lingkaran hanya bilang
   "3 perlu dicek" + "Coba lagi yang gagal"; tester harus menggulir kartu satu per satu untuk mencari yang merah/kuning.
2. **Owner:** "Hari ini HP mana sudah jalan, app mana yang belum dites oleh cukup HP?" Sekarang HP tidak melapor apa pun
   ke Firestore. Owner tidak tahu hasilnya tanpa bertanya ke tim, padahal syarat Play = 12 tester aktif × 14 hari.

## Cakupan usulan (inti — v1.11.0)
| # | Perubahan | Sekarang | Sesudah | Ukuran |
|---|---|---|---|---|
| P1 | Daftar "Yang perlu kamu" | lingkaran Selesai: "3 perlu dicek" + tombol coba lagi | di bawah lingkaran saat Selesai/Idle: daftar pendek tiap task yang butuh tangan tester, per baris: nama app · alasan singkat · tombol "Buka" (buka app, atau Play bila belum terpasang). Kelompok: *Perlu login manual* · *Butuh akun* · *Gagal (tidak bisa diulang hari ini)* · *Test belum jalan*. Ketuk = buka app, **tidak** menandai selesai (status tetap dari HP, `TaskStatusDerivation`). | S–M |
| P2 | Waktu per tahap | tidak dicatat | mesin run mencatat mulai/selesai tiap tahap (Hapus, Install, Update, Rating, Test). Ditampilkan saat Selesai di baris tahap yang sudah ada: "Install baru 3/3 · 18 mnt", "Test semua 10/10 · 45 mnt" | S |
| P3 | Laporan HP ke admin web | HP hanya membaca `daily_tasks` | di akhir tiap task + akhir run, HP menulis **satu dokumen per HP per hari** `daily_reports/{date}_{deviceId}` = `{ date, device, phone: "<Merek Model> · <4 huruf id>", appVersion, updatedAt, stages: { INSTALL: ms, … }, tasks: { <taskId>: { status, reason? } }, tested: [<package>…] }`. Admin web: halaman Jadwal per task "HP: 8 selesai · 2 perlu manual · 1 gagal" (rincian per HP saat diketuk); beranda master per app "Dites hari ini: 9 HP" (dari `tested`, karena Test harian diambil dari `master_apps`, bukan `daily_tasks`). | M |
| P4 | Lingkaran saat Test dijeda | "Dijeda" tanpa nama app | "Dijeda · Test · <app>" (expose app sesi Test yang dijeda) | XS |

Urutan: P4 → P2 → P1 → P3 (P3 memakai data P1/P2).

## Ditunda — butuh bukti dulu (usul: diputuskan setelah 1 minggu data P2/P3)
| Item | Kenapa ditunda |
|---|---|
| **AI buka-blokir saat Test** (onboarding/form) | Memakai kuota AI setiap hari di setiap HP (estimasi ±Rp 250–1.100/HP/hari, analisa §3), dan berisiko mengetuk hal yang salah. Belum ada data berapa sering Test benar-benar macet. P3 memberi angka itu. |
| **Install dua putaran** (putaran 1: tekan Install untuk semua app → Play mengunduh paralel; putaran 2: verifikasi + login) | Mengubah mesin run inti dan bergantung pada UI Play yang rapuh. Manfaatnya (hemat waktu) baru terukur setelah P2 menunjukkan berapa lama tahap Install sebenarnya. Catatan: putaran ulang untuk yang *gagal* sudah ada (`RunSweep`). |
| Riwayat 17 kartu identik, badge "App gagal 30" permanen | kosmetik, Fase 4 |
| Kunci Firestore rules (`ai_usage`, `daily_reports` bisa ditulis siapa saja) | Fase 4 (perlu Auth/App Check) |

## Tech stack & perintah
Android: Kotlin 1.9.20 · Compose M3 · Hilt · Room · Firestore SDK (sudah terpasang). Admin web: Next.js 15 · TS ·
Firestore modular. Dari root proyek:
```
./gradlew test            # unit test (248 saat ini)
./gradlew lint            # 0 error
./gradlew assembleRelease # → dist/AppAutomation-v1.11.0.apk (versionCode 13)
cd admin-web && npm run lint && npm run build
```

## Struktur yang disentuh (perkiraan)
- **Domain murni + test:** `domain/daily/NeedsYou.kt` (baru, P1: kelompokkan task dari `TaskProgress` + alasan),
  `domain/daily/StageTimes.kt` (baru, P2), `domain/daily/DailyReport.kt` (baru, P3: susun peta dokumen).
- `service/daily/DailyRunManager.kt`, `service/AutomationManager.kt`, `service/DayRunCoordinator.kt` — catat waktu
  tahap (P2), panggil reporter (P3), expose app Test yang dijeda (P4).
- `data/repository/DailyReportRepository.kt` (baru, P3) — tulis `daily_reports` (merge, best-effort, offline = antre
  di cache Firestore; gagal tulis tidak pernah menghentikan run).
- `presentation/viewmodel/DayRingModel.kt`, `TodayViewModel.kt`, `components/DayRing.kt`, `screens/TodayScreen.kt` — P1, P2, P4.
- `admin-web/lib/reports.ts` (baru, ringkas murni + `node --test`), `lib/firestore.ts`, `app/schedule/page.tsx`, `app/page.tsx` — P3.

## Gaya kode
Seperti Fase 1–2: logika di objek domain murni yang diuji, Compose hanya menampilkan, warna lewat `AppTheme.tokens`,
teks Indonesia inline.
```kotlin
/** One row of "Yang perlu kamu" (P1). Pure: built from effective status, never from UI state. */
data class NeedsYouItem(val taskId: String, val appName: String, val pkg: String, val group: Group, val reason: String) {
    enum class Group { LOGIN_MANUAL, NEEDS_ACCOUNT, FAILED_TODAY, TEST_NOT_RUN }
}
object NeedsYou { fun of(tasks: List<DailyTask>, effective: Map<String, TaskProgress>, reasons: Map<String, String>): List<NeedsYouItem> = TODO() }
```

## Strategi uji
- Unit test domain: `NeedsYouTest` (tiap kelompok, DONE tidak muncul, permanen → "Gagal (tidak bisa diulang)"),
  `StageTimesTest` (jeda tidak dihitung, tahap kosong tidak tampil), `DailyReportTest` (peta dokumen; tanpa kredensial).
- Admin web: fungsi ringkas per task murni + diuji bila ada runner; minimal `npm run lint` + `build`.
- Emulator: run uji kecil (`DEBUG_RUN_TASK`), cek dokumen `daily_reports` muncul + admin web menampilkannya.
  **Jangan kirim key event/tap buta** (insiden 7 Des).
- Screenshot 360 dp & 411 dp, terang & gelap, font 1.0 & 1.3.

## Batasan
- **Selalu:** commit per task; laporan tidak pernah berisi kredensial/password/nama akun Google; gagal tulis laporan
  tidak menghentikan run.
- **Tanya dulu:** koleksi Firestore baru selain `daily_reports`; mengubah alur/urutan mesin run; dependensi baru.
- **Jangan:** run penuh di A71; izin runtime/layar setup baru (nama HP diambil otomatis, bukan diketik tester); AI di tahap Test.

## Kriteria selesai
1. Setelah run selesai dengan ≥1 task bermasalah, daftar "Yang perlu kamu" menampilkan setiap task bermasalah
   tepat sekali, dengan alasan dan tombol Buka; task Selesai tidak muncul.
2. Layar Selesai menampilkan durasi per tahap yang benar ±1 menit (jeda tidak ikut dihitung).
3. Dalam ≤1 menit setelah task selesai (online), `daily_reports/{date}_{deviceId}` berisi statusnya; admin web
   menampilkan hitungan per task dari semua HP hari itu.
4. Test dijeda → lingkaran menyebut app-nya.
5. Test + lint hijau (Android & admin web); APK `dist/AppAutomation-v1.11.0.apk` (versionCode 13).
6. CHECKPOINT owner: screenshot + admin web dengan data dari emulator sebelum dibagikan ke tim.

## Keputusan owner (7 Des 2026)
1. Cakupan inti P1–P4; AI-Test & install dua putaran ditunda sampai ada ±1 minggu data P2/P3.
2. Nama HP di admin web otomatis: "Merek Model · 4 huruf id" (tanpa kolom baru di Pengaturan).
3. Mulai sekarang, paralel dengan uji HP tim v1.10.0; temuan HP tim disisipkan sebagai task pertama begitu masuk.
