# Spec: Rombak Android App v2 — "Jalankan Semua" + status task + UI operator

> Tanggal: 2026-11-28 · Scope: **hanya `app/`** (Android, Kotlin + Compose). `admin-web/` tidak disentuh
> kecuali disebut di "Fase lanjutan". Spec visual terpisah: `tasks/spec-visual.md`.
> Spec sebelumnya (7 bug + rating otomatis, Agustus 2026) sudah selesai semua → `tasks/archive-2026-08-*`.

## 1. Objective

**Masalah.** Setiap hari operator memegang beberapa HP tester dan di tiap HP harus mengerjakan daftar task
hari itu (dari Firestore `daily_tasks`): hapus app lama, install app baru (accept link → install → login
kalau ada kredensial), update app, rating app. Sekarang semuanya **satu per satu dan manual**: tombol per
item, dialog sistem per app, kredensial disalin tangan, dan **tidak ada jejak** mana yang sudah/belum/gagal.
Kalau ada yang gagal, operator tidak tahu kecuali mengecek sendiri.

**User.** Operator HP tester (tim owner, 1–3 orang), memegang banyak HP Android 8–14, kerja cepat dan
berulang. Bukan pengguna publik.

**Success looks like.**
1. Operator membuka app → layar **Hari ini** → menekan **satu tombol besar "Jalankan semua"** → app
   mengerjakan seluruh task hari itu berurutan tanpa disentuh, dengan progres jelas (tahap, app ke-N dari M,
   persen), bisa Pause/Stop, dan bila satu app gagal **lanjut ke berikutnya**.
2. Setiap task punya **status yang tersimpan** (Belum · Berjalan · Selesai · Gagal · Perlu manual · Dilewati)
   dan tetap ada setelah app ditutup. Yang gagal **menyala merah** dengan alasan + tombol "Coba lagi" dan
   "Kerjakan manual". Yang belum dikerjakan jelas terlihat.
3. App baru yang punya kredensial **dicoba login otomatis** setelah terpasang; kalau form tidak dikenali,
   status jadi "Perlu manual" dan sheet kredensial (salin user/pass) muncul sekali ketuk.
4. Cara manual lama tetap ada sebagai **pilihan kedua** (per item), bukan hilang.
5. Bug yang ditemukan saat pemetaan (§5) diperbaiki.
6. Tampilan terasa **dibuat desainer** mengikuti `house-ui` (§2c/mobile-app): token satu file, font sendiri,
   tidak pucat, 4 state per layar, sentuh ≥ 48dp.

## 2. Commands

```
Build debug      ./gradlew assembleDebug
Unit test        ./gradlew testDebugUnitTest
Lint             ./gradlew lintDebug
Install ke HP    ./gradlew installDebug        (adb: ~/Library/Android/sdk/platform-tools/adb)
Emulator         ~/Library/Android/sdk/emulator/emulator -avd moduit_pixel_6a_api_36
Screenshot       adb exec-out screencap -p > ss/<layar>.png
```

## 3. Project Structure (yang berubah / baru)

```
app/src/main/java/com/appautomation/
  data/model/TaskRunStatus.kt            BARU  entity Room: status per task per HP
  data/local/TaskRunStatusDao.kt         BARU
  data/local/AppDatabase.kt              UBAH  versi 2, entity baru
  data/repository/TaskStatusRepository.kt BARU
  domain/daily/DailyRunPlanner.kt        BARU  logika murni: susun antrian langkah dari task + status + terpasang
  domain/daily/LoginFormHeuristics.kt    BARU  logika murni: pilih field user/pass/tombol dari snapshot node
  domain/daily/ButtonText.kt             BARU  kamus teks tombol id/en (Install, Uninstall, OK, Update, Login…)
  service/daily/DailyRunManager.kt       BARU  orkestrator "Jalankan semua" (StateFlow<DailyRunState>)
  service/daily/steps/*.kt               BARU  UninstallStep, OptInStep, InstallStep, LoginStep, UpdateStep, RateStep
  service/AutomationAccessibilityService.kt UBAH  helper umum: clickButton(texts), awaitPackage, snapshot node, guard browser
  service/AutomationForegroundService.kt UBAH  observe DailyRunState juga; notifikasi tahap; POST_NOTIFICATIONS
  presentation/ui/theme/Tokens.kt        BARU  satu-satunya tempat hex (light+dark, kontras dicatat)
  presentation/ui/theme/{Theme,Type}.kt  UBAH  dynamic color OFF, font bundel res/font/
  presentation/ui/components/*.kt        BARU  StatusChip, TaskCard, StageRail, RunButton, EmptyState, ErrorState, Skeleton, CredentialSheet
  presentation/ui/screens/TodayScreen.kt BARU  ganti DailyTaskScreen (home baru)
  presentation/ui/screens/RunScreen.kt   BARU  progres pipeline (ganti Monitoring untuk daily run)
  presentation/ui/screens/TestScreen.kt  UBAH  = AppSelectionScreen dipoles (tab "Test")
  presentation/ui/screens/HistoryScreen.kt BARU  riwayat status + log gagal
  presentation/ui/MainActivity.kt        UBAH  bottom nav: Hari ini · Test · Riwayat
  presentation/viewmodel/TodayViewModel.kt, RunViewModel.kt, HistoryViewModel.kt  BARU
app/src/main/res/font/                   BARU  font identitas (lihat spec visual)
app/src/main/res/values/strings.xml      UBAH  string baru (id)
app/src/test/java/com/appautomation/domain/daily/*Test.kt  BARU
```

## 4. Fitur & Acceptance Criteria

### F1 — Tombol besar "Jalankan semua" (pipeline harian)
Urutan tahap (keputusan D1, rekomendasi): **Hapus → Install baru (accept → install → login) → Update → Rating**.
Alasan: hapus dulu membebaskan ruang; rating terakhir karena paling rapuh (UI Play Store) dan tidak
memblokir yang lain.

- Tombol hanya aktif bila Accessibility + Usage Stats aktif; kalau tidak, tombol berubah jadi
  "Aktifkan izin dulu" yang membuka layar izin.
- Menekan tombol membuka **sheet ringkas** 1 layar: jumlah per tahap ("Hapus 3 · Install 5 (2 login) ·
  Update 1 · Rating 4"), saklar per tahap (default semua ON), lalu **Mulai**. Tidak ada dialog konfirmasi
  kedua.
- Pipeline berjalan di `AutomationForegroundService` (wakelock, notifikasi tahap + progres + Pause/Stop).
- Satu task gagal → status `GAGAL` + alasan, **lanjut** ke task berikutnya. Pipeline tidak berhenti karena
  satu app.
- Pause: selesaikan langkah atomik yang sedang berjalan (mis. tunggu install) lalu tahan; Resume lanjut
  dari task berikutnya yang belum selesai. Stop: hentikan, status task yang sedang jalan → `BELUM`.
- Setelah selesai: bunyi sukses (sudah ada), layar ringkasan "N selesai · M gagal · K perlu manual" dengan
  daftar yang gagal langsung bisa "Coba lagi (semua gagal)".
- **Lanjutkan**: bila masih ada task `BELUM`/`GAGAL` untuk tanggal itu, tombol besar berbunyi
  "Lanjutkan (7 tersisa)" dan hanya mengerjakan yang belum selesai.
- Overlap dijaga: `DailyRunManager` dan `AutomationManager` tidak boleh jalan bersamaan (tombol lain
  disabled saat salah satu jalan, dengan keterangan).

### F2 — Langkah otomatis per tipe task
| Tipe | Langkah otomatis | Verifikasi selesai | Bila gagal |
|---|---|---|---|
| DELETE_APP | `ACTION_DELETE` → accessibility klik tombol konfirmasi dialog sistem (`OK`/`Uninstall`/`Copot pemasangan`/`Hapus`) | package tidak terpasang (poll ≤ 20 dtk) | `GAGAL` "dialog tidak terkonfirmasi" → manual = buka dialog sistem |
| TEST_APP | (a) buka `acceptUrl` di Chrome → klik `Become a tester`/`Menjadi penguji` (lewati bila sudah "You are a tester"); (b) buka Play Store → klik `Install`/`Instal`/`Pasang`; (c) tunggu terpasang (poll ≤ 4 mnt); (d) bila ada kredensial → LoginStep | package terpasang; login = tombol submit terklik & form hilang | per sub-langkah: `GAGAL` dengan alasan spesifik ("tombol Install tidak ditemukan", "login: form tidak dikenali" → `PERLU_MANUAL`) |
| UPDATE_APP | buka Play Store → klik `Update`/`Perbarui` → tunggu tombol `Open`/`Buka` muncul (≤ 4 mnt); bila tidak ada tombol Update → `SELESAI` (sudah terbaru) | tombol Update hilang | `GAGAL` |
| RATE_APP | alur rating yang sudah ada (`performRatingOnCurrentScreen`) | return true | `GAGAL` "rating UI tidak ditemukan" |
| NOTES | tidak dieksekusi; ditampilkan sebagai catatan | — | — |

- Semua klik berbasis teks pakai kamus `ButtonText` (id + en), cocokkan `text`/`contentDescription`
  case-insensitive, node `isVisibleToUser` & clickable (atau ancestor clickable).
- Tiap langkah punya timeout; tidak ada loop tanpa batas.
- Syarat eksternal (ditulis di layar izin/onboarding): Chrome dan Play Store di HP **login akun tester
  yang sama**. Accept otomatis hanya bekerja di Chrome (`com.android.chrome`); browser lain → `PERLU_MANUAL`.

### F3 — Login otomatis (LoginStep, best-effort)
- Buka app, tunggu ≤ 8 dtk, ambil snapshot node. Heuristik murni (`LoginFormHeuristics`):
  password = EditText `isPassword`; username = EditText non-password terdekat di atasnya; tombol = node
  clickable dengan teks dalam kamus (`Login`, `Masuk`, `Sign in`, `Log in`, `Lanjut`, `Continue`).
- Bila ada tombol "Login"/"Masuk" tapi belum ada form (landing page) → klik dulu, ulangi snapshot sekali.
- Isi via `ACTION_SET_TEXT`; fallback clipboard+paste bila gagal.
- Berhasil = tombol terklik dan field password hilang dalam 8 dtk. Selain itu → `PERLU_MANUAL` + sheet
  kredensial. Tidak pernah mengubah status jadi `GAGAL` hanya karena login (app tetap terpasang = tujuan
  utama tercapai; login dicatat sebagai sub-status `loginState`).

### F4 — Status task tersimpan & ditampilkan
- Room `task_run_status(taskId PK, date, taskType, packageName, status, loginState, errorMessage,
  attempts, updatedAt)`. Status: `PENDING, RUNNING, DONE, FAILED, NEEDS_MANUAL, SKIPPED`.
- Status **turunan** saat layar dibuka (agar kerja manual juga terhitung): DELETE_APP & package tidak
  terpasang → `DONE`; TEST_APP & terpasang (tanpa kredensial) → `DONE`; TEST_APP & terpasang + kredensial
  tanpa catatan login → `NEEDS_MANUAL` (login belum diverifikasi). Turunan tidak menimpa `FAILED` yang
  ditulis pipeline pada hari yang sama kecuali kondisi fisik sudah terpenuhi.
- Kartu task: strip status kiri 4dp + chip solid. `FAILED` = permukaan `errorContainer` + alasan +
  tombol "Coba lagi" & "Manual". `NEEDS_MANUAL` = permukaan `warningContainer`. `PENDING` = netral
  dengan ikon lingkaran kosong. `DONE` = redup + centang.
- Header tiap tahap menampilkan "3/5 selesai · 1 gagal".
- Tombol manual per item tetap ada (buka Play Store / Accept / dialog hapus / lihat kredensial).

### F5 — Layar
- **Hari ini** (home): pemilih tanggal (kemarin/besok + tanggal), ringkasan progres hari itu, tombol
  besar, daftar task per tahap (urutan = urutan pipeline), catatan di bawah. 4 state: skeleton,
  kosong ("Tidak ada task <tanggal>"), error Firestore (+ coba lagi), offline (banner, data cache Firestore
  tetap tampil).
- **Jalankan** (progres): tahap aktif (rail tahap), app yang sedang dikerjakan + langkah ("Menunggu
  install… 01:12"), progres total, daftar hasil berjalan, Pause/Stop. Juga dipakai untuk Test & Rating
  lama (state `AutomationManager`) agar hanya ada satu layar progres.
- **Test**: layar App Selection sekarang, dipoles dengan token & komponen baru; logika batch tidak diubah.
- **Riwayat**: status task 14 hari terakhir + log gagal (`AutomationLog`), filter "hanya gagal".
- **Izin**: dipoles; tambah baris "Chrome & Play Store login akun tester" sebagai checklist informatif.

### F6 — Bug yang diperbaiki (ditemukan saat pemetaan, diverifikasi di kode)
- **B1** `AutomationAccessibilityService.onAccessibilityEvent`: browser terdeteksi → `scheduleExitAndRelaunch`
  **walau tidak ada otomasi** (`currentTargetPackage == null`) → setiap kali Chrome dibuka (termasuk tombol
  Accept), service menekan BACK. Fix: guard hanya saat `gestureJob` aktif dan target ada.
- **B2** `DailyTaskScreen` Accept/App/Update: `Uri.parse("")` + `startActivity` tanpa try/catch → crash
  `ActivityNotFoundException` bila URL kosong atau tak ada handler. Fix: validasi URL + fallback + toast.
- **B3** `POST_NOTIFICATIONS` tidak dideklarasikan/diminta → Android 13+ notifikasi foreground tidak tampil;
  `lintDebug` gagal 6 error. Fix: deklarasi + minta di layar izin.
- **B4** Kunci tanggal pakai `SimpleDateFormat(..., Locale.getDefault())` → di locale berdigit non-Latin
  kunci Firestore tidak cocok. Fix: `Locale.US` untuk kunci; tampilan tetap `id-ID`.
- **B5** "Rating Semua" / "Test" bisa dimulai saat run lain berjalan (tidak cek `isRunning()`). Fix: guard + pesan.
- **B6** Antrian hapus di `DailyTaskScreen` memicu dialog berikutnya di `ON_RESUME` apa pun penyebabnya
  (termasuk user batal) dan tidak menyimpan hasil. Digantikan UninstallStep + status.
- **B7** `AppSelectionViewModel.startAutomation` menandai batch "tested today" **sebelum** run selesai →
  batch gagal tetap berlabel Completed. Fix: tandai saat `Completed` per app sukses.

## 5. Keputusan (diajukan sekaligus; rekomendasi = yang dipakai bila owner tidak menjawab)

| # | Keputusan | Rekomendasi (dipakai) | Alternatif |
|---|---|---|---|
| D1 | Urutan pipeline | Hapus → Install+login → Update → Rating | Install dulu, hapus terakhir |
| D2 | Konfirmasi dialog hapus otomatis lewat accessibility | Ya (fallback manual) | Tetap manual per dialog |
| D3 | Accept link otomatis di Chrome | Ya, best-effort; syarat Chrome login akun tester | Accept tetap manual, sisanya otomatis |
| D4 | Penyimpanan status | Lokal (Room) sekarang; tulis balik ke Firestore per HP = fase lanjutan | Langsung Firestore (butuh rules + deviceId) |
| D5 | Home & navigasi | Home = Hari ini; bottom nav Hari ini · Test · Riwayat | Tetap App Selection sebagai home |
| D6 | Identitas visual | Arah A "Papan Operator" (lihat spec visual) | Arah B / C di spec visual |
| D7 | Tahap "Test" (interaksi acak N menit) ikut pipeline | Belum; fase lanjutan (saklar opsional, set app = app yang sedang diuji 20 hari terakhir) | Masuk sekarang |

## 6. Code Style
- Ikuti gaya repo: Hilt untuk semua manager/repo, `StateFlow` + `collectAsStateWithLifecycle`, Material 3.
- **Logika yang bisa murni dipisah dari Android** (`domain/daily/*`): tanpa `android.*` import agar bisa
  unit test JVM. Accessibility node dibungkus `NodeSnapshot(text, desc, className, isPassword, clickable,
  bounds, id)`.
- Tidak ada hex di luar `Tokens.kt`; tidak ada `fontSize = N.sp` lepas di layar (pakai `MaterialTheme.typography`).
- Teks UI bahasa Indonesia, lewat `strings.xml`.
- Timeout & delay sebagai konstanta bernama di satu `object DailyRunTimings`.

## 7. Testing Strategy
- **Unit (JVM, wajib hijau):** `DailyRunPlannerTest` (urutan tahap, lewati DONE, sertakan FAILED saat
  "lanjutkan", saklar tahap), `LoginFormHeuristicsTest` (pilih user/pass/tombol dari snapshot; tanpa
  password → null), `ButtonTextTest` (kamus id/en, case), `RunProgressTest` (persen & label), `TaskStatusDerivationTest`
  (status turunan dari terpasang/kredensial).
- **Instrumented ringan:** Room DAO status (insert/upsert/query per tanggal).
- **Manual di HP fisik (owner/operator):** 1 hari task campuran (≥1 per tipe, 1 dengan kredensial), cek
  pipeline tuntas, pause/resume, satu app sengaja gagal (package salah) → merah + lanjut. Screenshot semua
  layar light+dark untuk review visual.
- Lint `lintDebug` bersih (B3 menghilangkan error lama).

## 8. Boundaries
**Selalu:** commit per task; jalankan `assembleDebug` + `testDebugUnitTest` sebelum commit; status task tidak
pernah hilang karena crash (tulis ke Room sebelum langkah dimulai); setiap langkah otomatis punya timeout;
gagal → lanjut, bukan berhenti.
**Tanya dulu:** mengubah skema Firestore / rules; menulis dari HP ke Firestore (D4); menambah dependensi
pihak ketiga selain font; mengubah logika batch Test; menghapus layar lama sebelum pengganti diverifikasi di HP.
**Jangan:** menyentuh `admin-web/`; menyimpan kredensial di log/Crashlytics; melakukan klik "beli"/izin
sistem lain lewat accessibility (kamus tombol dibatasi pada Install/Update/Open/Uninstall/OK/Become a
tester/Login); menekan BACK/HOME di luar sesi otomasi; menambah splash/animasi dekoratif.

## 9. Fase lanjutan (di luar scope v2, dicatat agar tidak hilang)
- Tulis status per HP ke Firestore (`daily_tasks/{id}/devices/{deviceId}`) → admin web lihat progres tiap HP
  (menyambung ke ekosistem: memori `project-ekosistem-jasa-tester`).
- Tahap Test ikut pipeline (D7).
- Jadwal otomatis (WorkManager jam 20.00) menjalankan pipeline tanpa ditekan.
- Deteksi opt-in sudah/belum dari halaman testing (hemat langkah).
