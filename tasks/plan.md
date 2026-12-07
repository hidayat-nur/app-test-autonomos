# Plan Fase 3 — Lebih pintar (v1.11.0)

Spec: `tasks/spec-fase3.md` (disetujui owner 7 Des 2026). Fase 2 diarsipkan: `tasks/archive-2026-12-*-fase2.md`.

## Overview
Empat potong vertikal, dari yang paling kecil dan aman ke yang menyentuh sistem lain:
P4 (nama app saat Test dijeda) → P2 (waktu per tahap) → P1 (daftar "Yang perlu kamu") → P3 (laporan HP ke admin web).
P3 terakhir karena memakai status, alasan, dan waktu tahap yang sudah ada/dibuat sebelumnya.

## Keputusan arsitektur
- **Logika di domain murni + test** (`domain/daily/`), Compose/Next hanya menampilkan — sama seperti Fase 1–2.
- **Waktu tahap dicatat di `DayRunCoordinator`**, satu tempat yang melihat kedua mesin (harian + Test), dari
  perubahan state yang sudah dipancarkan (`DailyRunState.stage`/`phase`, `AutomationState`). Mesin run tidak diubah
  urutannya. Jeda tidak dihitung (state PAUSED menghentikan jam tahap).
- **"Yang perlu kamu" dibangun dari `TodayUiState`** (`effective` + `reasons` + jumlah Test tersisa) yang sudah ada,
  bukan dari state run → tetap benar setelah app ditutup/dibuka lagi.
- **Laporan = pengamat, bukan hook di mesin run.** `DailyReporter` (singleton, dimulai dari `AutomationApplication`)
  mengamati Room `observeByDate(today)` + `TestedTodayStore.tested` + waktu tahap, debounce ±5 dtk, lalu
  `set(merge)` ke `daily_reports/{date}_{deviceId}`. Firestore SDK mengantre saat offline; error hanya di-log.
  Tidak ada pemanggilan baru di `DailyRunManager`/`AutomationManager` → risiko regresi mesin run kecil.
- **Isi laporan tanpa rahasia:** hanya `status`, `reason` (dipotong 120 huruf), paket yang sudah dites, ms per tahap,
  label HP (`Build.MANUFACTURER Build.MODEL · 4 huruf deviceId`), versi app. Tidak ada `credentials`/
  `generatedCredentials`/akun Google. Diuji di `DailyReportTest`.
- Admin web membaca `daily_reports where date == hari ini` sekali saat halaman dibuka (+ tombol muat ulang yang sudah ada);
  ringkasan murni di `lib/reports.ts` diuji dengan `node --test` (runner yang sudah dipakai `ai-proxy.test.ts`).

## Urutan & checkpoint
1. T1 — P4 Test dijeda sebut app
2. T2 — P2 catat waktu per tahap (domain + coordinator)
3. T3 — P2 tampilkan waktu per tahap di layar Selesai
   → **Checkpoint A:** test + lint hijau; screenshot ring Dijeda & Selesai.
4. T4 — P1 domain `NeedsYou`
5. T5 — P1 UI daftar "Yang perlu kamu" + tombol Buka
   → **Checkpoint B:** screenshot 360/411 dp, terang/gelap, font 1.0/1.3.
6. T6 — P3 domain `DailyReport` (peta dokumen + label HP)
7. T7 — P3 `DailyReporter` + repository (tulis Firestore)
8. T8 — P3 admin web: ringkasan + Jadwal + beranda master
9. T9 — rilis v1.11.0 (versionCode 13), `uji-hp.md` §Fase 3, uji emulator ujung-ke-ujung
   → **Checkpoint C (owner):** screenshot HP + admin web berisi data emulator, sebelum dibagikan ke tim.

Temuan uji HP tim v1.10.0 yang masuk di tengah jalan disisipkan sebagai task berikutnya (sebelum task Fase 3 yang tersisa).

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Laporan menulis Firestore terlalu sering (biaya/kuota) | Sedang | debounce 5 dtk + `distinctUntilChanged`; 1 dokumen/HP/hari; ±50–200 tulis/HP/hari |
| Rules Firestore terbuka → siapa pun bisa menulis `daily_reports` | Rendah (data tak rahasia) | dicatat untuk Fase 4 (Auth/App Check) |
| Jam tahap salah saat run dihentikan/dilanjutkan/proses mati | Rendah | domain `StageTimes` murni + test untuk jeda/stop/lanjut; disimpan di memori saja (hilang bila proses mati = diterima) |
| Daftar "Yang perlu kamu" dobel dengan kartu task | Sedang (UX) | daftar ringkas (maks 5 baris + "n lainnya"), hanya saat run tidak aktif |
| Uji emulator memicu task asli | Tinggi | tanpa key event/tap buta; hanya `DEBUG_RUN_TASK` dengan task uji (memori emulator-real-tasks) |
| Hari baru saat HP masih jalan (lewat tengah malam) | Rendah | `DailyReporter` memakai tanggal dari `DateKeys.today()` per tulis; laporan baru = dokumen baru |

## Pertanyaan terbuka
- Tidak ada untuk mulai. Posisi persis daftar P1 (di bawah ring vs di atas kartu) diputuskan lewat screenshot di Checkpoint B.
