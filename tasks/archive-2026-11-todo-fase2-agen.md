# TODO — Fase 2 Agen Layar (disederhanakan; detail di `tasks/plan.md`)

- [x] T1–T4 login dengan AI (domain, klien DeepSeek, loop + screenshot, LoginStep → agen, Room v3, Riwayat)
- [x] Fix A71: tunggu layar berubah; captcha via type_text
- [x] S1 uji login AI di A71: Platinum Selesai (≈Rp 39), OREBITRA → manual (≈Rp 52), Liqaa 0 AI — `tasks/uji-hp.md` §Fase 2
- [x] S2 daftar dengan AI (Google → email → manual), profil otomatis, aksi OTP/pilih akun dihapus
- [x] S3 akun hasil daftar di "Lihat login" + dipakai ulang; kartu profil di Izin (ikon ⚙ di Hari ini)
- [ ] S4 (nanti) AI untuk langkah lain yang terbukti sering mentok
- [x] S5 review 5 sumbu (0 kritis; 8 penting diperbaiki di b53f2bf kecuali API key di APK → keputusan owner), lint 0 error, memori

- [x] Uji tahap Hapus di A71: 2 app (dipasang dari Play lalu dihapus) → "Oke" otomatis, Selesai, 4 detik total
- [x] Uji tahap Rating di A71: diperbaiki (5 bug), LoketPro + WASIAT masukan pribadi 5★ terkirim; 7 app Rating lain belum terpasang di A71

## Audit ketahanan
- [x] R1 RunPreflight + jeda dengan alasan + layar tetap menyala
- [x] R2 batas waktu per task
- [x] R3 putaran sapu (FAILED + task baru) — unit test; belum diuji di HP
- [x] R4 Rating/Update pasang dulu — A71: Kloa dipasang lalu dirating
- [x] Uji A71: internet putus → jeda otomatis + Lanjutkan OK. Accessibility mati & layar terkunci: unit test (jalur jeda sama), tidak diuji di HP

## MULAI kerja hari ini (satu tombol)
- [x] D1 DayProgress (bobot waktu, persen, sisa, status tahap) + test
- [x] D2 TestAllPlanner + DayRunCoordinator + suara selesai/butuh kamu + notifikasi lintas tahap
- [x] D3 UI lingkaran + cincin + tahap + efek ringan
- [~] D4 rilis v1.7; A71 tampilan diam OK (terang/gelap). Alur penuh MULAI BELUM diuji di perangkat: emulator moduit terkunci PIN, A71 HP pribadi → uji di HP tim

## v1.8 — tab Manual + Pengaturan HP (29 Nov malam)
- [x] Tab Test → "Manual": cari, ✓ dites hari ini, sheet "Test app ini" / "Buka di Play Store"
- [x] ⚙ → "Pengaturan HP": lama test per app (stepper 1–60), "Pasang semua (N)" + konfirmasi, izin, profil daftar
- [x] Hapus AppSelectionScreen/VM (batch, pilih semua, hapus massal)
- [x] 172 unit test hijau, lint 0 error, v1.8 (versionCode 9) di A71 — cek tampilan saja (tanpa test/pasang)
- [ ] Uji di HP tim: MULAI penuh, "Pasang semua", Manual "Test app ini"
