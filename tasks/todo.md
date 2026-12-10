# Todo: v1.14.0 — Firestore hemat + aman — lihat `tasks/spec-v1.14.md`

Perintah: `./gradlew testDebugUnitTest` · `./gradlew assembleDebug` · `./gradlew lintDebug` · admin-web `npm run build`,
`npm run lint`. Commit per task. Emulator tanpa key event/tap buta (task asli tim).

- [x] **T1 Sidik daftar app aktif** — `ServerMemo` + `ActiveList` (sidik `count|sum`), `MasterAppRepository` agregasi
  `count + sum(updatedAt)` dari server. Terima: `ActiveListTest` (sama → tanpa fetch penuh; beda → fetch; sidik gagal →
  aturan lama), build hijau.
- [x] **T2 Tab Manual pakai `fresh()`** — `ManualViewModel.subscribeWeb()` → `fresh(retry)`. Terima: build hijau, tidak
  ada lagi pemakai `observeActivePackages()` di luar repository.
- [ ] **T3 Login anonim + `authUid`** — firebase-auth, sign-in di `AppAutomationApp`, laporan `authUid`; aktifkan
  provider Anonymous di project. Terima: test laporan, emulator log uid.
- [ ] **T4 Admin: password + AI proxy hemat + Master hemat** — `middleware.ts` Basic Auth, `reserveAiCall` cache total,
  kurangi `loadCounts` setelah aksi. Env `ADMIN_PASSWORD` di Vercel. Terima: build/lint, curl 401/200.
- [ ] **T5 Rilis** — v1.14.0 (versionCode 19), APK rilis ke `dist/`, emulator smoke, review 5 sumbu, push, draf
  `firestore.rules` tahap 3.
