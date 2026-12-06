# TODO — Fase 1 (detail di `tasks/archive-2026-12-plan-fase1.md`, spec `tasks/archive-2026-12-spec-fase1.md`)

## 1A — aturan login
- [x] T1 domain akun: NEEDS_ACCOUNT, offersGoogle, ONBOARDING_SKIP, derivasi
- [x] T2 RegisterStep = masuk Google saja (RegisterDecision + prompt + profil)
- [x] T3 login Google untuk task berkredensial + SystemDialogs bersama
- [x] T4 label "Terpasang · butuh akun" di kartu
- [~] ✔ Checkpoint 1A: test 206 + lint 0 error + build OK; AVD: Settings→Selesai, app tak di depan→Gagal. Jalur "butuh akun" + Google belum teruji (emulator tanpa app tester) → cek di HP tim

## 1B — jenis kegagalan
- [x] T5 gagal permanen (Room v4) + planner/sweep
- [x] T6 PlayPageVerdict (tidak kompatibel / tidak ada)
- [x] T7 Blocked: verifikasi usia, Chrome belum login → jeda sekali
- [x] T8 memori bebas < 500 MB + telepon
- [x] T9 ketukan acak aman
- [x] ✔ Checkpoint 1B: 223 test, lint 0 error; AVD: memori 343 MB → jeda + task tetap Belum; migrasi v3→v4 OK. "Tidak ada di Play" belum teruji di perangkat (emulator tanpa akun) → HP tim

## 1C — AI hemat & aman
- [x] T10 proxy /api/ai/chat (OK owner sebelum deploy)
- [x] T11 app memakai proxy, key keluar dari APK
- [x] T12 circuit breaker + kuota habis
- [x] T13 AI sekali per task per hari
- [x] T14 screenshot hemat + cache prompt
- [x] ✔ Checkpoint 1C: review 5 sumbu (1 kritis + 6 penting diperbaiki), proxy live + diperkeras, APK dist/AppAutomation-v1.9.0.apk (rilis, tanpa key). Sisa: uji HP tim + owner rotasi key
