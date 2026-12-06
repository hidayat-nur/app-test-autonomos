# TODO — Fase 1 (detail di `tasks/plan.md`, spec `tasks/spec-fase1.md`)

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
- [ ] T9 ketukan acak aman
- [ ] ✔ Checkpoint 1B

## 1C — AI hemat & aman
- [ ] T10 proxy /api/ai/chat (OK owner sebelum deploy)
- [ ] T11 app memakai proxy, key keluar dari APK
- [ ] T12 circuit breaker + kuota habis
- [ ] T13 AI sekali per task per hari
- [ ] T14 screenshot hemat + cache prompt
- [ ] ✔ Checkpoint 1C: cek perangkat, /review, APK dist/, owner rotasi key
