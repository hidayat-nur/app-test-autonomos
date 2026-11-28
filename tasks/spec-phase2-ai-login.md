# Spec Fase 2 — Login & daftar otomatis berbantuan AI ("Agen Layar")

> Tanggal: 2026-11-28 · Lanjutan `SPEC.md` v2 (F3). Status: **ACC owner 2026-11-28 ("oke semua") — D8–D13 = rekomendasi.** Plan: `tasks/plan.md`. Penyesuaian D11 (email/nomor tidak bisa dibaca otomatis oleh app) dijelaskan di plan.
> Permintaan owner: "kalau ada login, langsung diloginkan otomatis (bantuan AI); kalau tidak ada kredensial, dibantu daftar; mentok banget baru manual."

## 1. Objective

**Masalah.** Heuristik v2 sudah memasang 8/8 app dan menyelesaikan login 1 dari 4 di A71. Yang gagal bukan karena
"tidak tahu cara login", tapi karena: pohon accessibility kosong (OREBITRA, 9 node tanpa tombol), tombol login
tersembunyi di menu (Platinum), dan form alur tak lazim. Untuk app **tanpa kredensial** sekarang tidak ada upaya sama
sekali.

**Success looks like.**
1. Task TEST_APP dengan kredensial: heuristik dulu (gratis, 2 dtk); gagal → **Agen Layar AI** mencoba maksimal 12
   langkah; gagal → `PERLU_MANUAL` dengan alasan + langkah terakhir yang dicoba.
2. Task TEST_APP tanpa kredensial dan app meminta akun: agen **mendaftar** dengan identitas HP ini (urutan:
   tombol "Lanjutkan dengan Google" → daftar nomor HP + OTP SMS → daftar email → menyerah). Kredensial yang
   dibuat tersimpan, terlihat di kartu ("Lihat login"), dan bisa dipakai ulang hari berikutnya.
3. Model **tidak pernah melihat kata sandi**: ia hanya menyebut peran field (`username/phone/email/password/otp/name`),
   app yang mengisi nilainya secara lokal.
4. Biaya ≤ Rp 100 per app, latensi ≤ 3 dtk per langkah (terukur: deepseek-flash non-thinking 1,2 dtk/langkah).
5. Tidak pernah menekan beli/bayar/langganan/hapus akun; tidak keluar dari app target kecuali ke dialog akun Google
   atau SMS; berhenti sendiri bila 2 langkah berturut-turut tidak mengubah layar.

## 2. Fakta yang sudah diverifikasi (28 Nov malam)
- DeepSeek API menerima gambar (`deepseek-flash`, `image_url` data URL — pola sama dengan Hermes `src/brain/deepseek.ts`).
  **Wajib `thinking: {type: "disabled"}`**: dengan thinking, 2.000–3.000 token habis untuk nalar dan jawaban kosong/15 dtk.
- Akurasi koordinat: tombol tepat; field meleset ±25 px (di luar kotak). → koordinat model hanya dipakai bila tidak ada
  node accessibility; bila ada, model memilih **id node**, bukan piksel.
- Harga deepseek-flash: $0,15/1M input (cache miss), $0,60/1M output; satu langkah ≈ 1.100 token input + 100 output
  ≈ $0,0003. 12 langkah ≈ Rp 60/app.
- A71: Android 13 (`AccessibilityService.takeScreenshot` tersedia, API 30+), 2 SIM aktif, 5 akun Google terpasang.
  OPPO F7 (Android 8/10): tanpa screenshot → agen berjalan **mode teks saja** (pohon node), tanpa vision.

## 3. Arsitektur

```
service/agent/
  ScreenAgent.kt         loop: observe → decide → act → verify, maks 12 langkah, berhenti bila layar tak berubah 2×
  Observation.kt         ringkasan pohon node (id, label, kelas, bounds, editable/password/clickable) + PNG 540×1200 (opsional)
  AgentAction.kt         sealed: Tap(nodeId|x,y) · Type(nodeId, role) · Scroll · Back · ChooseGoogleAccount · WaitOtp · Done(outcome) · GiveUp(reason)
  AgentGuard.kt          logika murni: tolak aksi terlarang (label NEVER, package di luar scope, Type ke field non-editable), budget langkah
  DeepSeekClient.kt      OpenAI-compatible, deepseek-flash, thinking disabled, response_format json, timeout 20 dtk, 1 retry
  AgentPrompt.kt         sistem prompt + skema JSON jawaban; bahasa id/en
  OtpSmsReceiver.kt      RECEIVE_SMS → ambil kode 4–6 digit dalam 90 dtk (hanya saat agen menunggu OTP)
  DeviceProfile.kt       identitas HP ini: nama, email (akun Google #1 di HP), nomor SIM, sandi standar; Room `device_profile`
domain/daily/LoginFormHeuristics  tetap jalan dulu (gratis); agen hanya bila Unknown/gagal
```
- `LoginStep` menjadi: heuristik → (gagal) `ScreenAgent(goal = LOGIN, creds)` → (gagal) `PERLU_MANUAL`.
- `RegisterStep` baru (hanya bila task tanpa kredensial **dan** app memperlihatkan layar login/daftar saat dibuka):
  `ScreenAgent(goal = REGISTER, profile)`; sukses → simpan `credentials` buatan ke Room (`task_run_status.generatedCredentials`)
  → tampil di "Lihat login"; fase lanjutan: tulis ke Firestore `daily_tasks/{id}.credentials` agar admin lihat.
- Guardrail di dua lapis: `AgentGuard` (murni, ber-unit-test) sebelum aksi, dan `ScreenActions` (allow-list package).
- Logging: setiap langkah dicatat (aksi, hasil) ke `agent_steps` Room untuk Riwayat & debugging; screenshot **tidak** disimpan.

## 4. Keputusan yang dibutuhkan (rekomendasi = yang kupakai bila tidak dijawab)

| # | Keputusan | Rekomendasi | Alternatif |
|---|---|---|---|
| D8 | Model | `deepseek-flash` non-thinking (terbukti, murah) | Gemini Flash bila akurasi koordinat kurang di app tanpa node |
| D9 | Jalur daftar pertama | **"Lanjutkan dengan Google"** memakai akun Google **pertama** yang terdaftar di HP (akun tester) | Tentukan akun per HP di layar Izin |
| D10 | OTP SMS | Minta izin `RECEIVE_SMS` di layar Izin (app sideload, bukan dari Play) → daftar via nomor HP bisa otomatis | Tanpa SMS: daftar nomor HP → manual |
| D11 | Identitas untuk daftar | Profil per HP dibuat sekali (nama Indonesia acak, email = akun Google #1, nomor = SIM 1, sandi standar tim), bisa diedit di layar Izin | Admin isi profil per HP di web |
| D12 | Privasi | Screenshot layar app (tanpa sandi) dikirim ke DeepSeek (server di Tiongkok) hanya saat heuristik gagal | Mode teks saja (tanpa gambar) — lebih sering gagal di app Flutter |
| D13 | Batas | 12 langkah/app, 1 kali ulang, ~Rp 100/app; agen tidak dipakai untuk Rating/Hapus/Update | — |

## 5. Plan (setelah ACC)
- P1 `DeepSeekClient` + `AgentPrompt` + `AgentAction` parsing + `AgentGuard` (unit test: parsing, aksi terlarang, budget). _(M)_
- P2 `Observation` (ringkasan node + screenshot via `takeScreenshot`, fallback teks) + `ScreenAgent` loop. _(L)_
- P3 Integrasi `LoginStep` (heuristik → agen) + status/alasan di kartu ("Login AI: langkah 7, berhenti di …"). _(M)_
- P4 `DeviceProfile` + layar Izin (profil, izin SMS) + `OtpSmsReceiver`. _(M)_
- P5 `RegisterStep` (Google → nomor+OTP → email) + simpan kredensial buatan + "Lihat login". _(L)_
- P6 Uji A71: Liqaa (regresi), OREBITRA & Platinum (agen login), 2 app tanpa kredensial (daftar). _(M)_
- Review 5 sumbu + lint.

## 6. Boundaries
**Selalu:** heuristik dulu; sandi tidak pernah masuk prompt/log/screenshot yang terkirim; setiap langkah lewat `AgentGuard`;
biaya & langkah dihitung dan tampil di Riwayat.
**Tanya dulu:** D8–D13; menambah izin baru selain `RECEIVE_SMS`; mendaftar dengan data selain profil HP.
**Jangan:** beli/bayar/langganan/hapus akun; menekan tombol di luar app target kecuali pemilih akun Google & dialog SMS;
menyimpan screenshot; memakai agen untuk tahap selain Install/Login/Daftar.
