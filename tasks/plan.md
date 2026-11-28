# Plan — Fase 2: Login & daftar otomatis berbantuan AI ("Agen Layar")

> Sumber: `tasks/spec-phase2-ai-login.md` (ACC owner 2026-11-28, D8–D13 = rekomendasi). Satu task = satu commit.
> Checklist eksekusi: `tasks/todo.md`. Plan v2 sebelumnya: `tasks/archive-2026-11-plan-rombak-v2.md`.

## Ringkasan
Heuristik login v2 tetap jalan dulu (gratis). Bila gagal, **Agen Layar** mengamati layar (ringkasan node accessibility +
screenshot bila Android ≥ 11), minta satu aksi ke DeepSeek (`deepseek-flash`, thinking disabled, jawaban JSON), menyaring
aksi lewat `AgentGuard` (murni, ber-test), menjalankannya, lalu mengulang maksimal 12 langkah. Task tanpa kredensial yang
menampilkan layar akun → agen **mendaftar** dengan profil HP, kredensial hasil daftar disimpan & tampil di "Lihat login".
Sandi tidak pernah dikirim ke model: model hanya menyebut **peran** field, app yang mengisi nilainya.

## Keputusan arsitektur
- **Tanpa dependensi baru.** HTTP via `HttpURLConnection` + Gson (sudah ada). Profil HP di DataStore Preferences (sudah ada).
- **API key** dari `local.properties` → `BuildConfig.DEEPSEEK_API_KEY` (`buildFeatures.buildConfig = true`). Key kosong →
  agen nonaktif, alasan "AI belum dikonfigurasi di build ini" (heuristik tetap jalan). Risiko key terbaca dari APK diterima
  (saldo kecil, bisa dirotasi); APK hanya disebar ke HP tim.
- **Pilih node, bukan piksel.** Observasi = daftar node ringkas `[id] kelas label flag bounds`. Model menjawab `node` id;
  `tap_xy` hanya diizinkan bila daftar node interaktif kosong (Flutter tanpa semantics) **dan** ada screenshot.
- **Screenshot**: `AccessibilityService.takeScreenshot` (API 30+, butuh `android:canTakeScreenshot="true"`), diperkecil
  ke lebar 540 px, JPEG q80 (lebih kecil dari PNG di jaringan HP; token vision ditentukan resolusi, bukan byte). Android < 11
  atau layar `FLAG_SECURE` → mode teks saja. Screenshot **tidak** disimpan ke disk.
- **Dua lapis guard**: `AgentGuard` (murni) menolak label `ButtonText.NEVER`, `type` ke node non-editable, aksi di luar
  scope package, budget langkah, layar tidak berubah 2× (hash digest); lalu `ScreenActions` (allow-list package) seperti sekarang.
  Scope agen = package app target + `com.google.android.gms` (pemilih akun Google) saja.
- **Peran field → nilai lokal**: `username|email|phone|password|otp|name|password_confirm`. LOGIN memakai kredensial task,
  REGISTER memakai `DeviceProfile`. Model tidak pernah menerima nilai; log langkah hanya menyimpan peran.
- **Penyimpanan**: Room v3 — tabel `agent_steps` (riwayat langkah + token + biaya) dan kolom
  `task_run_status.generatedCredentials` (hasil daftar, format `user:pass` seperti Firestore). Migrasi 2→3 eksplisit + schema 3.json.
- **Penyesuaian D11 (fakta Android, bukan pilihan):** app pihak ketiga **tidak bisa membaca** daftar akun Google
  (`AccountManager` sejak Android 8 hanya memperlihatkan akun yang dibuka untuk app itu) dan `getLine1Number()` hampir selalu kosong
  di SIM Indonesia. Jadi profil HP: **nama** acak Indonesia (otomatis, bisa diedit), **email** dipilih lewat pemilih akun sistem
  (`AccountManager.newChooseAccountIntent`, tanpa izin, satu klik), **nomor HP** diketik operator sekali, **sandi standar** dibuat
  otomatis sekali per HP (tampil, bisa disalin). Semua di layar Izin, bagian "Profil daftar akun".
- **OTP**: `RECEIVE_SMS` izin runtime (kartu baru di Izin, opsional). Receiver didaftarkan **dinamis hanya saat** agen
  menunggu OTP (≤ 90 dtk), ambil kode 4–6 digit pertama, lalu dilepas. Tanpa izin → jalur nomor HP dilewati (Google → email → menyerah).
- **Pemicu daftar** tanpa model (gratis): task tanpa kredensial, app sudah di depan, dan layar menampilkan form login / tombol
  Masuk / Google / kata kunci daftar ("daftar", "register", "sign up", "buat akun", "create account"). Layar lain → `Done` seperti v2.

## Dependency
```
T1 domain/agent (aksi, parser, guard, digest) ─┐
T2 DeepSeekClient + prompt + BuildConfig key  ─┼→ T3 Observation + ScreenAgent → T4 LoginStep→agen + Room v3 agent_steps + Riwayat
                                                │                                        │
T5 DeviceProfile + layar Izin (profil, SMS) ────┤                                        ↓
T6 OtpSmsReceiver + WaitOtp ────────────────────┴→ T7 RegisterStep + ChooseGoogleAccount → T8 simpan kredensial buatan + "Lihat login"
T9 uji A71 → T10 review 5 sumbu + lint + docs
```
Paralel aman: T1 ∥ T2 ∥ T5. T6 butuh T5 (izin) dan T3 (aksi `wait_otp`).

## Task

### T1 — Domain murni `domain/agent` _(M, 4 file + test)_
Membuat `AgentAction` (sealed: `Tap(node)`, `TapXy(x,y)`, `Type(node, role)`, `Scroll(dir)`, `Back`, `ChooseGoogleAccount`,
`WaitOtp`, `Done(outcome)`, `GiveUp(reason)`), `AgentResponseParser` (JSON model → aksi, toleran terhadap teks di sekitar JSON),
`AgentGuard.check(action, digest, scope, budget) : Verdict` dan `ScreenDigest` (ringkasan node untuk prompt + `hash` untuk deteksi
layar mandek). `FieldRole` enum.
- AC: parser menerima `{"action":"tap","node":12,"why":"..."}`, `{"action":"type","node":5,"role":"password"}`, `{"action":"done","outcome":"logged_in"}`;
  JSON rusak/aksi tak dikenal → `GiveUp("jawaban model tidak terbaca")`.
- AC: guard menolak tap ke node berlabel NEVER, type ke node non-editable, node id tak ada, `tap_xy` saat ada node interaktif,
  langkah > 12, digest sama 2× berturut; menolak `Done(logged_in)` bila masih ada field password terlihat.
- AC: digest memuat hanya node terlihat & (klik/edit/berlabel), maks 60 baris, tanpa nilai field password (teks field password diganti `••`).
- Verifikasi: `./gradlew :app:testDebugUnitTest --tests 'com.appautomation.domain.agent.*'` hijau (≥ 20 test).

### T2 — `DeepSeekClient` + `AgentPrompt` + key build _(M)_
`service/agent/DeepSeekClient.kt` (OpenAI-compatible, `deepseek-flash`, `thinking: {type:"disabled"}`, `response_format: json_object`,
`max_tokens 200`, timeout 20 dtk, 1 retry pada IOException/5xx, kembalikan `content` + `usage`), `AgentPrompt.kt` (prompt sistem LOGIN &
REGISTER, bahasa id/en, skema aksi, aturan: jangan beli/bayar/hapus akun, pilih Google → nomor → email, jawab 1 aksi), `AgentRequestBuilder`
murni (pesan + gambar data URL opsional). `build.gradle.kts`: baca `deepseek.apiKey` dari `local.properties` → `BuildConfig`.
- AC: `AgentRequestBuilder` unit-test: body berisi `thinking.disabled`, tidak ada substring sandi/username walau diberikan creds, gambar
  masuk sebagai `image_url` hanya bila ada.
- AC: smoke test JVM opsional (`DEEPSEEK_API_KEY` env, di-skip bila kosong) memanggil API dengan fixture digest teks → aksi valid < 5 dtk.
- Verifikasi: `assembleDebug` hijau dengan dan tanpa key di `local.properties`.

### T3 — `Observation` + `ScreenAgent` loop _(M)_
`Observation.capture(screen, service)`: digest dari `ScreenActions.Screen` + screenshot (API ≥ 30, downscale 540, JPEG q80, base64;
null bila gagal). `ScreenAgent.run(goal, filler, scope, onStep): AgentOutcome` — loop observe → decide → guard → act → delay
settle → verify (digest berubah?), maks 12 langkah, kumpulkan `AgentStep(no, action, verdict, tokens)`; `Type` memanggil
`filler(role)` lokal lalu `ScreenActions.setText`; `tap_xy` → `service.performClick`; `Scroll/Back` → `ScreenActions`.
Kompat `Build.VERSION.SDK_INT < 30` → tanpa gambar.
- AC: tidak ada `Log` yang memuat nilai field; `AgentOutcome` punya `steps`, `reason`, `tokensIn/Out`, `costIdr` (hitung dari harga di spec).
- AC: loop berhenti pada `Done`, `GiveUp`, budget, layar mandek 2×, atau package keluar scope (→ `GiveUp("keluar dari app")`).
- Verifikasi: `assembleDebug`; logika loop dipisah ke fungsi murni `AgentLoopPolicy.next(...)` yang ber-unit-test (budget, mandek).

### T4 — Integrasi login + Room v3 `agent_steps` + Riwayat _(M)_
`LoginStep`: setelah heuristik `Unknown`/entry mentok/`GoogleOnly`-dengan-kredensial → `ScreenAgent(LOGIN)`; sukses → `Done(LoginState.DONE)`;
gagal → `NeedsManual("login", "Login AI: <n> langkah, berhenti di <alasan>")`. Room v3: entity `AgentStepLog`, DAO, migrasi 2→3,
`schemas/3.json`; `AgentStepRepository`. `StepContext` dapat `agent: ScreenAgentFactory?` (null bila key kosong). Riwayat: baris
task menampilkan "AI <n> langkah · ≈Rp <x>" bila ada.
- AC: tanpa key → perilaku identik v2 (regresi: Liqaa tetap login via heuristik tanpa panggilan API).
- AC: baris `agent_steps` ditulis per langkah (bukan di akhir), jadi crash tidak menghilangkan jejak.
- Verifikasi: `testDebugUnitTest` hijau; `assembleDebug`; migrasi diuji manual: install APK v2 → upgrade → data `task_run_status` tetap.
- **CHECKPOINT 2 (A71):** OREBITRA & Platinum lewat agen LOGIN; Liqaa regresi; catat langkah & biaya di Riwayat.

### T5 — `DeviceProfile` + layar Izin _(M)_
`data/repository/DeviceProfileRepository` (DataStore: name, email, phone, password, createdAt), nama acak dari daftar 40 nama
Indonesia, sandi standar `Tester<4 digit>!` dibuat sekali. Layar Izin: bagian "Profil daftar akun" (nama editable, tombol "Pilih
akun Google" via `AccountManager.newChooseAccountIntent`, field nomor HP, sandi + Salin) dan kartu izin "SMS (OTP daftar)" opsional
untuk `RECEIVE_SMS` (manifest + runtime). `SettingsViewModel` diperluas.
- AC: profil tersimpan lintas restart; email kosong → tombol daftar via Google tidak ditawarkan ke agen (prompt menyebut jalur yang tersedia).
- AC: UI memakai token/komponen house-ui yang ada (tanpa hex/fontSize baru); tampil benar light+dark (screenshot emulator `ss/v2/izin-profil-*.png`).
- Verifikasi: `assembleDebug`, lint 0 error baru, screenshot.

### T6 — `OtpSmsReceiver` + aksi `wait_otp` _(S)_
`service/agent/OtpSmsReceiver`: `registerReceiver` dinamis saat `WaitOtp`, `SMS_RECEIVED`, regex `\b\d{4,6}\b` (abaikan nomor telepon:
≥ 7 digit), `CompletableDeferred<String>` timeout 90 dtk, unregister di `finally`. `ScreenAgent`: `WaitOtp` → tunggu → nilai jadi
`filler(OTP)` untuk `Type(role=otp)` berikutnya. Tanpa izin → `GiveUp("izin SMS belum diberikan")` hanya bila jalur lain habis.
- AC: ekstraksi kode ber-unit-test (murni) untuk 6 format SMS OTP umum (id/en, kode di depan/belakang, dengan "jangan bagikan").
- Verifikasi: `testDebugUnitTest`; uji nyata di T9.

### T7 — `RegisterStep` + pemilih akun Google _(M)_
`steps/RegisterStep`: hanya bila `!task.hasCredentials`; buka app, deteksi layar akun (heuristik v2 + kata kunci daftar, tanpa model);
→ `ScreenAgent(REGISTER, filler = profil)`. Aksi `ChooseGoogleAccount`: scope sementara `+com.google.android.gms`, tap node dengan
teks == email profil (atau "Tambahkan akun lain" **tidak** diizinkan), kembali ke app. `InstallStep` memanggil `RegisterStep` saat
tanpa kredensial. Hasil: `Done` + `RegisterOutcome(method = google|phone|email, username, password?)`.
- AC: urutan preferensi di prompt: Google (bila email profil ada) → nomor HP (bila izin SMS) → email → `GiveUp`.
- AC: app tanpa layar akun → `Done` tanpa panggilan API (biaya 0).
- Verifikasi: `assembleDebug`; policy deteksi layar akun ber-unit-test.

### T8 — Simpan kredensial buatan + "Lihat login" _(S)_
`TaskRunStatus.generatedCredentials` (kolom v3 sudah dibuat di T4), `markDone(..., generated)`, `TodayScreen` tombol "Lihat login"
muncul juga bila ada `generatedCredentials` (label "Akun dibuat otomatis · Google/nomor/email"), `CredentialSheet` menerima sumber
kredensial (task atau hasil daftar). Hari berikutnya: `TaskStatusDerivation`/`LoginStep` memakai `generatedCredentials` bila task Firestore
masih tanpa kredensial dan package sama.
- AC: kredensial buatan tidak pernah di-log; `toString` ter-redaksi.
- Verifikasi: unit test derivasi "pakai kredensial buatan bila task kosong"; screenshot sheet.

### T9 — Uji A71 _(M, tanpa kode baru kecuali perbaikan)_
Daftar uji ditambah ke `tasks/uji-hp.md` §Fase 2: Liqaa (regresi heuristik, 0 panggilan API), OREBITRA & Platinum (agen LOGIN), 2 app
tanpa kredensial (daftar via Google; satu via nomor+OTP bila tersedia), 1 app dengan `FLAG_SECURE`/Android < 11 (mode teks). Catat
langkah, biaya, alasan gagal. Perbaikan kecil langsung di-commit per temuan.
- **CHECKPOINT 3 (owner):** hasil uji + biaya per app ≤ Rp 100.

### T10 — Review 5 sumbu + lint + dokumentasi _(S)_
`/review` (fokus: kebocoran kredensial ke prompt/log, scope package, budget, migrasi), `lintDebug` bersih, `SPEC.md` §F3 diperbarui
merujuk fase 2, memori handoff diperbarui.

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| `takeScreenshot` gagal (FLAG_SECURE, OEM, < API 30) | Agen buta di app Flutter | Mode teks tetap jalan; `tap_xy` dilarang tanpa gambar; alasan jelas di kartu |
| Model memilih tombol salah (keluar app, menu lain) | Langkah terbuang | Guard scope + mandek 2× → berhenti; Back diizinkan maks 2× per run |
| Model "halu" bilang `done` padahal form masih ada | Status salah DONE | Guard: `Done(logged_in)` ditolak bila field password/entry masih terlihat; verifikasi akhir pakai heuristik v2 |
| Biaya membengkak (retry, gambar besar) | > Rp 100/app | 540 px, maks 12 langkah + 1 ulang, `max_tokens 200`, biaya dihitung & tampil |
| Key tersebar di APK | Penyalahgunaan | Saldo kecil, rotasi; APK hanya ke HP tim |
| Pemilih akun Google berbeda per OEM | Daftar via Google gagal | Scope gms + match teks email; gagal → jalur nomor/email |
| OTP tidak masuk / SIM 2 | Daftar nomor mentok | Timeout 90 dtk → jalur email → manual |
| Izin SMS ditolak Samsung "restricted setting" | Jalur nomor hilang | Opsional; Izin menjelaskan; jalur lain tetap |
| Room migrasi 2→3 salah | Data status hilang | Schema export + uji upgrade manual di T4 |

## Di luar cakupan fase ini
Tulis kredensial buatan ke Firestore (admin web lihat) · agen untuk Rating/Hapus/Update · model selain DeepSeek · penyimpanan screenshot.
