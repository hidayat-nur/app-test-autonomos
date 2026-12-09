# Plan: Langkah 0 — identitas tester + rilis v1.12.0

Spec: `tasks/spec-langkah0.md`. Arsip sebelumnya: `archive-2026-12-{spec,plan,todo}-hemat-firestore.md` (H7 dibawa ke sini).

## Komponen & dependensi
```
TesterIdentity (domain murni) ──► DailyReport.build/phoneLabel ──► DailyReporter (label ikut berubah)
        │
        └──► TesterIdentityStore (nama) + RegisterProfileStore (email, sudah ada) + nama HP (Settings.Global)
                 │
                 ├──► Hari ini: dialog wajib + "Hai, <nama>"
                 └──► Pengaturan HP: bagian "Identitas tester"
Versi 1.12.0 ──► H7 (cek runtime, push) ──► APK ke owner
```

## Urutan & checkpoint
1. **T1 domain** (label, rapikan, email) + test → dasar semua yang lain.
2. **T2 data + pelapor**: store nama, nama HP, laporan memakai label terkini (berubah saat identitas diganti).
3. **T3 Hari ini**: dialog wajib + judul sapaan.
4. **T4 Pengaturan HP**: ubah identitas.
   → **Checkpoint A**: test + lint hijau; screenshot emulator (dialog, Hai, Pengaturan) terang/gelap/font 1.3 di 360 dp.
5. **T5 versi 1.12.0** + daftar cek `uji-hp.md`.
6. **Review 5 sumbu** (agent) → perbaiki.
7. **T6 H7 + rilis**: cek data/laporan/cron hemat, buka Master sekali, laporan emulator memuat `tester`, push (deploy), APK.
   → **Checkpoint B owner**: APK + screenshot → owner bagikan ke tim.

## Risiko
- Dialog wajib memblokir HP tim yang sedang dipakai → muncul hanya sebelum MULAI; dialog tidak tampil saat run aktif.
- `Settings.Global.DEVICE_NAME` kosong/aneh di sebagian merek → cadangan "Merek Model"; dipangkas 24.
- Email lengkap bocor ke Firestore → label hanya bagian sebelum `@`; test memastikan tidak ada `@` di dokumen.
- Emulator memuat task asli ([[emulator-real-tasks]]) → jangan tekan MULAI; hanya buka layar & isi dialog.
