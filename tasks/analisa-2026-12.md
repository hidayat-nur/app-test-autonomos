# Analisa mendalam app automation — 6 Des 2026

Sumber: 4 audit paralel (alur MULAI, DeepSeek, kualitas kode, UI/UX + inspirasi). Read-only; 185 unit test hijau,
lint 0 error / 110 warning. Path di bawah relatif ke `app/src/main/java/com/appautomation/`.

## Kesimpulan
Fondasi sehat (domain murni + test bagus). Yang kurang: (1) aturan login belum sesuai keinginan owner,
(2) kegagalan tidak dibedakan permanen vs bisa-diulang dan tidak sampai ke owner, (3) AI dipakai sempit dan boros
(tanpa ingatan, tanpa batas harian), (4) UI tidak menjawab "sedang apa / app mana / apa yang perlu saya lakukan",
(5) sisa kode v1 + dua kelas raksasa.

## 1. Alur MULAI — situasi yang belum tertangani
| Situasi | Sekarang | Usulan |
|---|---|---|
| HP tidak kompatibel | "Tombol Install tidak ditemukan" (PlayInstall.kt:66-77), diulang | kenali teks, gagal permanen |
| Tidak tersedia / not found | dikenali, alasan opt-in dibuang (PlayInstall.kt:25-28) | sertakan alasan opt-in |
| Unduhan macet / storage penuh | tunggu 4 mnt ×2 per app | cek sisa ruang (StatFs) sebelum task → jeda sekali |
| Verifikasi usia | dikenali, tapi diulang per app | masalah akun → jeda sekali, panggil tester |
| App crash saat dibuka, tanpa kredensial | dianggap **Selesai** (RegisterStep.kt:30-33) | Gagal + alasan |
| Dialog izin (AOSP/OPPO) | LoginStep tak kenal permissioncontroller | satu daftar paket bersama |
| Onboarding lalu minta akun | tak terdeteksi, Selesai diam-diam | AI lewati onboarding dulu |
| Internet putus saat AI | jadi Perlu manual selamanya | Gagal (bisa diulang) |
| Telepon masuk | tak ditangani (belum diverifikasi) | cek AudioManager.mode → jeda |
| Ketukan acak saat Test | hanya filter back/close (AutomationAccessibilityService.kt:651) | pakai daftar NEVER (Langganan, Keluar, Hapus akun…) |

## 2. Aturan login owner vs kode
Aturan: ada kredensial → login; butuh login tanpa kredensial → JANGAN daftar, tandai & lanjut; KECUALI ada
"Masuk dengan Google" → pakai Google.
Celah: masih daftar email/username (RegisterProfile.kt:18-22, AgentPrompt.kt:18-26); login Google diblokir
(LoginStep.kt:149, AgentPrompt.kt:14, ScreenAgent.kt:70); beberapa jalan "Selesai diam-diam" (RegisterStep.kt:26-33,
TaskStatusDerivation.kt:22); tak ada status "Butuh akun — dilewati". AI daftar memilih akun Google **pertama** di HP
(AgentPrompt.kt:23) — di HP pribadi bisa akun owner.

## 3. DeepSeek
- Hanya dipakai saat login/daftar. Fase Test = ketukan acak tiap 500 ms, tanpa AI.
- `deepseek-flash`, temp 0, max 200 token, JSON; 12 langkah/task; 20 dtk timeout + 1 retry.
- Boros: screenshot tiap langkah; nama app di system prompt (cache prefix gagal); tanpa ingatan per app
  (Platinum ±8 panggilan tiap hari); "Perlu manual" dijalankan ulang tiap MULAI (OREBITRA 14 panggilan);
  tak ada batas harian / circuit breaker; biaya di Riwayat bisa setengah biaya asli (jam sibuk 2×).
- Risiko kuota terbesar: API key tertanam di APK.
- Estimasi: ±Rp 250–1.100 / HP / hari bila AI juga dipakai di Test; ±Rp 100–300 dengan ingatan; batas keras ±Rp 1.500.

## 4. Kode
Skor: arsitektur 3, kelas besar 2, kode mati 3, duplikasi 3, konvensi 2, coroutine 3.5, error handling 4,
test 3 (domain 4 / koordinasi run 1), dokumen root 1.5.
Isu utama: foreground service START_STICKY + wakelock 10 jam bisa nyangkut (AutomationForegroundService.kt:76,247);
DayRunCoordinator jalan di scope layar (TodayScreen.kt:177); batch rating mati ±150 baris (AutomationManager.kt:406-505);
preflight/wakelock duplikat (AutomationManager.kt:274-324 vs DailyRunManager.kt:339-385); AccessibilityService 1012 baris;
koordinasi run tanpa test; 11 dok root dari v1; build.log ter-track.

## 5. UI/UX
- Sebelum MULAI: hanya hint charger; login Play/Chrome & verifikasi usia tersembunyi di Pengaturan HP.
- Saat jalan: ring tak menyebut app yang sedang dikerjakan; kartu task masih penuh tombol padahal "HP jangan dipakai".
- Jeda: alasan di dalam lingkaran, maks 3 baris → terpotong di font 1.3.
- Selesai: "3 perlu dicek" tanpa daftar; gagal Test tak terlihat; ketuk = hilang.
- Bug: Error pakai ikon centang hijau; tombol kartu `Row` meluber di 360 dp; notifikasi bahasa Inggris + emoji;
  kuning dipakai 4 arti; badge "App gagal 30" permanen; Riwayat 17 kartu identik.
- Inspirasi (struktur saja, identitas Papan Operator tetap): robot vacuum run screen (ruang saat ini + sisa waktu),
  Android 16 ProgressStyle (notifikasi bersegmen per tahap), GitHub Actions graph (durasi per tahap, lipat yang selesai),
  EasyRoutes driver ("Berikutnya: … — Buka"), workout-in-progress (hari → tahap → app sekarang).
  Gambar: scratchpad sesi 2026-12-06 `uiux/`.

## 6. Roadmap usulan
- **Fase 1 — Aturan & ketahanan (S–M):** aturan login owner + status "Butuh akun — dilewati"; gagal permanen vs
  bisa-diulang; masalah akun/HP = jeda sekali; tutup "Selesai diam-diam"; daftar NEVER untuk ketukan acak;
  cek storage & telepon; AI hemat (ingatan per app, screenshot hanya bila perlu, batas harian, circuit breaker).
- **Fase 2 — UI/UX kecil (S):** bug a11y (FlowRow, strip alasan jeda, ikon error), "sekarang & berikutnya" di ring,
  waktu per tahap, sembunyikan tombol manual saat jalan, cek-sebelum-mulai di bawah MULAI, rapikan copy & notifikasi.
  → CHECKPOINT owner (screenshot HP tim/emulator).
- **Fase 3 — Lebih pintar (M):** daftar "yang perlu kamu" di akhir hari; AI buka-blokir saat Test (onboarding/form)
  dengan pagar; laporan status per task ke admin web; install dua putaran.
- **Fase 4 — Kerapian (S–L, bisa paralel):** arsipkan dok lama, buang kode mati, START_NOT_STICKY, satukan duplikasi,
  test koordinator, pecah AccessibilityService (cek perangkat setelahnya).
