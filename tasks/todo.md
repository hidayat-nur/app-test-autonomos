# Todo: v1.14.0 — Firestore hemat + aman — lihat `tasks/spec-v1.14.md`

Perintah: `./gradlew testDebugUnitTest` · `./gradlew assembleDebug` · `./gradlew lintDebug` · admin-web `npm run build`,
`npm run lint`. Commit per task. Emulator tanpa key event/tap buta (task asli tim).

- [x] **T1 Sidik daftar app aktif** — `ServerMemo` + `ActiveList` (sidik `count|sum`), `MasterAppRepository` agregasi
  `count + sum(updatedAt)` dari server. Terima: `ActiveListTest` (sama → tanpa fetch penuh; beda → fetch; sidik gagal →
  aturan lama), build hijau.
- [x] **T2 Tab Manual pakai `fresh()`** — `ManualViewModel.subscribeWeb()` → `fresh(retry)`. Terima: build hijau, tidak
  ada lagi pemakai `observeActivePackages()` di luar repository.
- [x] **T3 Login anonim + `authUid`** — firebase-auth, sign-in di `AppAutomationApp`, laporan `authUid`; aktifkan
  provider Anonymous di project. Terima: test laporan, emulator log uid.
- [x] **T4 Admin: password + AI proxy hemat + Master hemat** — `middleware.ts` Basic Auth, `reserveAiCall` cache total,
  kurangi `loadCounts` setelah aksi. Env `ADMIN_PASSWORD` di Vercel. Terima: build/lint, curl 401/200.
- [x] **T5 Rilis** — v1.14.0 (versionCode 19), APK rilis ke `dist/`, emulator smoke, review 5 sumbu, push, draf
  `firestore.rules` tahap 3.

Selesai 10 Des ±16.25: APK `dist/AppAutomation-v1.14.0.apk` (vc 19). Review APPROVE, temuan diperbaiki (1d12600). Emulator
`appautomation_uji`: pasang di atas v1.13.1 tanpa hapus data, Hari ini + Manual tampil, tanpa crash. Pemilik project harus:
buat index master_apps (status, updatedAt) + aktifkan Firebase Auth Anonymous (lihat spec). Halaman Master lokal-patch
setelah aksi = BELUM (hemat kecil, risiko besar di page.tsx 1.2 rb baris).

10 Des ±16.45 (owner OK di Chrome): index master_apps (status↑, updatedAt↑) DIBUAT + Firebase Auth Anonymous AKTIF lewat akun
pemilik **kepeer.groove** (Chrome profil dayatznur, /u/2/); sidik server = baca penuh (221|…), emulator login anonim OK.
Fix tambahan 3bf6193: task kemarin dijalankan pagi → `tested` masuk laporan tanggal run (`DailyReport.testedFor`). APK v1.14.0
di dist/ dibangun ulang (vc 19 tetap, belum dibagikan).
