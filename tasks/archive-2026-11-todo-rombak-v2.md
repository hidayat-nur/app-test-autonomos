# TODO — Rombak v2 (checklist eksekusi; detail di `tasks/plan.md`)

## Phase A — Bug & mesin
- [x] A1 guard relaunch browser
- [x] A2 openUrlSafely + Locale.US
- [x] A3 POST_NOTIFICATIONS
- [x] A4 guard isRunning + tested-today saat sukses
- [x] A5 Room TaskRunStatus
- [x] A6 domain login/tombol + test
- [x] A7 domain planner/status/progres + test
- [x] A8 helper accessibility
- [x] A9 steps
- [x] A10 DailyRunManager + FG service
- [x] Checkpoint A: build + test hijau

## Phase B — Visual
- [x] B1 tokens/theme/font
- [x] B2 komponen
- [x] B3 TodayScreen
- [x] B4 RunScreen
- [x] B5 nav + TestScreen + Izin
- [x] B6 HistoryScreen
- [~] CHECKPOINT 1 owner — screenshot emulator `ss/v2/` + HP asli `ss/a71/` (Hari ini light/dark, sheet, progres, selesai, riwayat, test, izin); menunggu ACC owner

## Phase C
- [x] C1 review 5 sumbu — 10 temuan diperbaiki (commit 11bbeb5..5134e04)
- [x] C2 lint bersih, hex/fontSize di luar tokens = 0
- [x] C3 handoff memori + daftar uji HP

## Uji HP asli A71 (28 Nov 2026)
- [x] Tahap Install: 8/8 terpasang otomatis (opt-in Chrome + Install Play Store)
- [x] Login otomatis Liqaa (2 langkah) berhasil
- [ ] Login Axolotlku: form terisi, Masuk terklik, form tetap tampil → cek kredensial
- [ ] Login OREBITRA (pohon accessibility minim) & Platinum (login di menu) → manual, di luar jangkauan heuristik
- [ ] Tahap Hapus & Rating di HP asli → owner yang menekan (destruktif/publik)
