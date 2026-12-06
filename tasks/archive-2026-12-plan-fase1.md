# Plan — Fase 1: aturan login, ketahanan, AI hemat

> Sumber: `tasks/archive-2026-12-spec-fase1.md` (ACC owner 6 Des 2026). Checklist: `tasks/archive-2026-12-todo-fase1.md`. Satu task = satu commit.
> Plan sebelumnya: `tasks/archive-2026-11-plan-fase2-agen.md`.

## Keputusan arsitektur
- **"Butuh akun" = `RunStatus.DONE` + `LoginState.NEEDS_ACCOUNT`** (bukan status baru): tidak dihitung masalah, tidak
  diulang, tetap terlihat lewat alasan di kartu. Enum disimpan sebagai string → tanpa migrasi.
- **Gagal permanen = kolom `failPermanent`** di `task_run_status` (Room v3 → v4, migrasi `ADD COLUMN … DEFAULT 0`)
  + `TaskProgress.permanent`. Planner & sweep melewati FAILED+permanent.
- **`StepResult.Blocked(reason)`**: manager menjeda run seperti preflight; task di-reset ke PENDING (bukan merah).
- **REGISTER menjadi "masuk dengan Google" saja.** Keputusan "ada tombol Google?" diambil **tanpa AI**
  (`AccountScreen.offersGoogle`); AI hanya dipanggil bila tombol Google ada. Profil tidak lagi menawarkan peran daftar.
- **Proxy**: `admin-web/app/api/ai/chat/route.ts` + logika kuota murni di `admin-web/lib/ai-proxy.ts` (dites `node --test`).
  Hitungan di Firestore `ai_usage/{tanggal WIB}` (`increment`), pola akses sama dengan cron (SDK klien di server).
- **Klien app**: `DeepSeekClient` dipakai ulang dengan `baseUrl` proxy + header token & device id; key tidak lagi di
  BuildConfig. 429 → `QuotaException`. Device id = UUID di SharedPreferences.
- **Circuit breaker & "AI sekali per hari"** sebagai kelas murni kecil, dipakai `DailyRunManager` saat membuat `agentFactory`.

## Urutan & dependensi
```
1A  T1 domain akun ─┬─ T2 RegisterStep Google-only ── T4 label kartu
                    └─ T3 LoginStep Google + dialog sistem bersama
1B  T5 permanen (Room v4) ── T6 PlayPageVerdict
    T7 Blocked (usia, Chrome) ── T8 memori + telepon
    T9 ketukan acak aman (mandiri)
1C  T10 proxy admin-web ── T11 klien app via proxy ── T12 breaker + kuota habis
    T13 AI sekali/hari (mandiri) · T14 screenshot hemat + cache prompt (mandiri)
```
Risiko tertinggi lebih dulu di tiap blok: T2 (perilaku daftar berubah), T5 (migrasi Room), T10–T11 (jaringan baru).

## Tasks

### Blok 1A — aturan login
**T1 · Domain akun (S)** — `LoginState.NEEDS_ACCOUNT`; `AccountScreen.offersGoogle(nodes)`; `ButtonText.ONBOARDING_SKIP`
(Lewati/Skip/Nanti/Next/Lanjut…); `TaskStatusDerivation` mempertahankan DONE+NEEDS_ACCOUNT.
- Terima: unit test untuk tombol Google (id/en, label di anak node), tombol onboarding, derivasi.
- Files: `domain/daily/RunStatus.kt`, `domain/agent/AccountScreen.kt`, `domain/daily/ButtonText.kt`, test terkait.

**T2 · RegisterStep = masuk Google saja (M)** — buka app; gagal buka → `Failed` (bisa diulang); lewati onboarding ≤3×;
tidak minta akun → Done; minta akun tanpa Google → `Done(NEEDS_ACCOUNT)` tanpa AI; ada Google → agen.
Prompt REGISTER: hanya jalur Google; pilih baris akun yang memuat email tester (bila diisi) atau akun pertama.
`RegisterProfile.roles` tidak lagi berisi nama/username/sandi.
- Terima: keputusan langkah diekstrak ke fungsi murni `RegisterDecision` + test tabel spec §2.1; test prompt tidak memuat "sign up with email".
- Files: `service/daily/steps/RegisterStep.kt`, `domain/agent/AgentPrompt.kt`, `domain/agent/RegisterProfile.kt`, `domain/agent/RegisterDecision.kt` (baru), test.

**T3 · Login Google untuk task berkredensial + dialog sistem bersama (S)** — `LoginScreen.GoogleOnly` → agen (bukan manual);
prompt LOGIN tidak lagi menyuruh give_up untuk Google; scope agen mengizinkan GMS untuk LOGIN juga.
Satu konstanta `SystemDialogs` (Google + AOSP permissioncontroller, packageinstaller) dipakai LoginStep, ScreenAgent, TestTarget.
- Terima: `LoginStepPolicyTest` menutup GoogleOnly; grep paket dialog hanya di satu tempat.
- Files: `LoginStep.kt`, `ScreenAgent.kt`, `AgentPrompt.kt`, `domain/daily/TestTarget.kt`, test.

**T4 · Label "Terpasang · butuh akun" (S)** — `markDone` menerima catatan; kartu menampilkan
"Terpasang · butuh akun (tanpa kredensial, tidak ada tombol Google)". Tidak ada perubahan gaya lain.
- Terima: kartu task NEEDS_ACCOUNT menampilkan teks itu (cek di AVD); task tidak masuk hitungan "perlu dicek".
- Files: `TaskStatusRepository.kt`, `DailyRunManager.kt`, `TodayViewModel.kt` (bila perlu), `TaskCard.kt`.

**✔ Checkpoint 1A** — test + lint + build hijau; AVD: 1 app tanpa akun → Selesai, 1 app butuh akun tanpa Google → label baru.

### Blok 1B — jenis kegagalan
**T5 · Gagal permanen (M)** — `StepResult.Failed(permanent)`, `TaskProgress.permanent`, kolom `failPermanent` + MIGRATION_3_4,
`markFailed(permanent)`, `DailyRunPlanner`/`RunSweep` melewati FAILED+permanent.
- Terima: test planner & sweep; migrasi lolos (build + jalankan app di AVD dengan DB v3 lama).
- Files: `StepResult.kt`, `RunStatus.kt`, `TaskRunStatus.kt`, `AppDatabase.kt`, `TaskStatusRepository.kt`, `DailyRunPlanner.kt`/`RunSweep.kt`.

**T6 · PlayPageVerdict (S)** — fungsi murni: install / open / missing / incompatible dari node Play;
`installFromPlay` memakainya; missing & incompatible = permanen; alasan opt-in ikut di pesan bila ada.
- Terima: test frasa id/en untuk tiap verdict.
- Files: `domain/daily/PlayPageVerdict.kt` (baru), `PlayInstall.kt`, test.

**T7 · Blocked: verifikasi usia & Chrome belum login (M)** — `StepResult.Blocked`; `DailyRunManager.runOne` → reset task ke
PENDING, jeda dengan `pauseReason` + alarm; Lanjutkan meneruskan dari task itu.
- Terima: test murni untuk pemetaan hasil → aksi run (`RunOutcome`); di AVD alasan jeda tampil.
- Files: `StepResult.kt`, `DailyRunManager.kt`, `PlayInstall.kt`, `domain/daily/RunOutcome.kt` (baru), test.

**T8 · Memori bebas & telepon (S)** — sebelum task install/update: memori bebas < 500 MB → Blocked;
`RunPreflight` dapat blocker `IN_CALL` (tunggu ≤2 mnt, lalu jeda).
- Terima: `RunPreflightTest` + test ambang memori.
- Files: `RunPreflight.kt`, `DailyRunManager.kt`, `PlayInstall.kt`/`InstallStep.kt`, test.

**T9 · Ketukan acak aman (S)** — `domain/daily/RandomTapFilter.isSafe(text, desc)` = filter back/close lama
+ `AgentGuard.FORBIDDEN_WORDS` + `ButtonText.NEVER` + "keluar/logout/sign out"; dipakai `clickRandomClickableElement`.
- Terima: test kata terlarang id/en; fallback `clickableNodes.take(10)` tidak lagi melewati filter.
- Files: `RandomTapFilter.kt` (baru), `AutomationAccessibilityService.kt`, test.

**✔ Checkpoint 1B** — test + lint + build; AVD: install app tidak ada → Gagal permanen, tidak diulang di putaran ulang.

### Blok 1C — AI hemat & aman
**T10 · Proxy `/api/ai/chat` (M)** — token Bearer, `X-Device-Id`, kuota per device & total (Firestore increment),
paksa `model`/`max_tokens`, teruskan respons. 401/400/429/502.
- Terima: `lib/ai-proxy.test.ts` (auth, kuota, validasi body); `npm test && npm run lint && npm run build` hijau.
- Files: `admin-web/app/api/ai/chat/route.ts`, `admin-web/lib/ai-proxy.ts`, `admin-web/lib/ai-proxy.test.ts`, `admin-web/lib/firestore.ts`.
- Deploy: push `main` + env Vercel (`DEEPSEEK_API_KEY`, `APP_PROXY_TOKEN`, kuota) — **minta OK owner sebelum push/set env.**

**T11 · App memakai proxy (M)** — `BuildConfig.AI_PROXY_URL`/`AI_PROXY_TOKEN` dari `local.properties`; hapus
`DEEPSEEK_API_KEY`; `DeepSeekClient` kirim header device id; 429 → `QuotaException`; `DeviceIdStore`.
- Terima: `grep DEEPSEEK_API_KEY app/` kosong; smoke test ke proxy (debug); DeepSeekSmokeTest disesuaikan.
- Files: `app/build.gradle.kts`, `DeepSeekClient.kt`, `di/AppModule.kt`, `data/repository/DeviceIdStore.kt` (baru), `AgentRequestBuilder.kt`.

**T12 · Circuit breaker + kuota habis (S)** — `AiBreaker` murni: 3 gagal jaringan/kuota beruntun → AI mati untuk run itu;
`ScreenAgent.Outcome.Failure.kind` (NETWORK/QUOTA/GAVE_UP); jaringan → Failed bisa diulang; kuota → Perlu manual "kuota AI hari ini habis".
- Terima: test breaker; test pemetaan outcome di Login/Register.
- Files: `domain/agent/AiBreaker.kt` (baru), `ScreenAgent.kt`, `LoginStep.kt`, `RegisterStep.kt`, `DailyRunManager.kt`.

**T13 · AI sekali per task per hari (S)** — bila `agent_steps` sudah punya langkah untuk task itu hari ini, agen tidak dipanggil;
hasil = Perlu manual dengan alasan "AI sudah mencoba hari ini".
- Terima: test kebijakan; MULAI kedua di AVD = 0 baris agen baru.
- Files: `AgentStepDao.kt`, `AgentStepRepository.kt`, `DailyRunManager.kt`, `StepResult.kt`.

**T14 · Screenshot hemat + cache prompt (S)** — gambar hanya bila node interaktif < 3 atau aksi sebelumnya tidak mengubah layar;
nama app pindah dari system prompt ke user prompt (system prompt sama untuk semua app).
- Terima: test `AgentPrompt.system` identik untuk dua app; test kebijakan gambar.
- Files: `AgentPrompt.kt`, `AgentLoopPolicy.kt`, `ScreenAgent.kt`, test.

**✔ Checkpoint 1C / Fase 1 selesai** — semua kriteria spec §8; cek perangkat di HP tim/AVD; `/review` 5 sumbu;
APK baru di `dist/`; owner merotasi key DeepSeek setelah semua HP memakai APK baru.

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Tombol Google berlabel ikon saja (tanpa teks) | Sedang — app dianggap "butuh akun" | `offersGoogle` cek contentDescription + viewId "google"; kasus lolos → catat, Fase 3 |
| Migrasi Room gagal di HP tim | Tinggi — app crash saat buka | migrasi `ADD COLUMN` saja + uji upgrade di AVD dari APK v1.8.1 |
| Proxy lambat (cold start Vercel) | Sedang — langkah AI > 20 dtk | timeout klien 25 dtk; route ringan; region Vercel = sin1 bila tersedia |
| Token proxy bocor dari APK | Rendah — hanya kuota | kuota per device + total; token bisa diganti lewat env |
| Tidak ada HP uji bebas | Sedang | AVD baru tanpa PIN untuk alur; HP tim untuk run penuh |

## Pertanyaan terbuka
Tidak ada — default spec §9 dipakai.
