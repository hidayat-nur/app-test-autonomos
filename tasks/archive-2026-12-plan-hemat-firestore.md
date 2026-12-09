# Plan: Hemat baca Firestore — lihat `tasks/spec-hemat-firestore.md`

## Overview
Ada tiga penyedot baca yang dipotong tanpa mengubah tampilan, perilaku, atau nama field:
- A: halaman Master admin web
- B: pelapor HP (rilis v1.11.1)
- C: cron dan Earnings

Kode dibangun sekarang dengan test unit. Verifikasi runtime dan push menunggu kuota pulih (≥15.00 WIB), karena
**push ke `main` = deploy Vercel otomatis**. Commit tetap per task, tapi hanya di lokal sampai H7 lolos.

## Keputusan arsitektur
- **Query berfilter + saring di klien.** Setiap query hanya memakai `where` pada satu field, tanpa `orderBy`
  (urutkan `createdAt` di klien). Dengan begitu tidak butuh composite index baru dan tidak perlu menyentuh konsol.
- **Aturan tab dalam modul murni** (`lib/master-tabs.ts`): satu tempat untuk "app mana masuk tab apa", dites terhadap
  perilaku lama. Halaman dan query memakainya bersama.
- **`count()` hanya untuk tab status** (DRAFT/PUBLISHED/ARCHIVED). Tab berbasis tanggal dan warning kecil, jadi isinya
  dibaca lalu dihitung di klien. Tidak ada risiko index.
- **Pelapor membaca cache, bukan listener.** `get(Source.CACHE)` tidak memakai kuota. Cache sudah terisi oleh layar
  Hari ini atau saat MULAI. Kalau cache kosong, laporan dilewati, bukan ditulis kosong.

## Urutan
```
H1 lib + aturan tab ──┬── H2 halaman Master
                      ├── H3 cron
                      └── H4 Earnings
H5 pelapor cache ── H6 v1.11.1
review ── H7 cek runtime ≥15.00 → push/deploy → owner: APK ke tim
```
H1–H4 (admin web) dan H5–H6 (app) tidak saling bergantung.

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Ada `master_apps` tanpa `status` atau status lain → hilang dari ALL | Sedang | H7: hitung total vs jumlah per status sebelum push. Kalau ada, tambah query cadangan atau tanya owner. |
| Push sebelum verifikasi = live di Vercel | Tinggi | Tidak push sampai H7 lolos. |
| Cache HP kosong (layar Hari ini belum dibuka) → laporan telat | Rendah | Laporan muncul begitu layar dibuka atau MULAI, karena run selalu dimulai dari layar itu. |
| Verifikasi runtime menghabiskan kuota lagi | Sedang | Pakai `npm start` (bukan dev, tanpa StrictMode), sekali buka, cron dryRun sekali. |

## Checkpoint
- Setelah H1–H4: `npm test && npm run lint && npm run build` hijau.
- Setelah H5–H6: `./gradlew test lint assembleRelease` hijau, laporan terisi di emulator (setelah kuota pulih).
- Review 5 sumbu → H7 → owner.
