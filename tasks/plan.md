# Plan — Fase 2: UI/UX kecil (v1.10.0)

> Sumber: `tasks/spec-fase2.md` (ACC owner 6 Des 2026). Checklist: `tasks/todo.md`. Satu task = satu commit.
> Plan sebelumnya: `tasks/archive-2026-12-plan-fase1.md`.

## Keputusan arsitektur
- **Teks lingkaran dihitung di `DayRingModel` (murni, dites)**; `DayRing.kt` hanya menampilkan. Field baru di
  `DayRingUi`: `now`, `next`, `pauseReason`. Sumber data sudah ada: run harian `DailyRunState.current` /
  `items[index + 1]`; Test `AutomationState.Running.currentApp` / `queue` (antrean penuh termasuk app sekarang).
- **Tidak menyentuh mesin run** (DailyRunManager, DayRunCoordinator, AutomationManager) — hanya membaca state-nya.
- **Notifikasi**: teks di `AutomationForegroundService` + `strings.xml`; gelembung `FloatingTimerService` ganti emoji
  ke teks. Channel id tetap (mengganti nama channel tidak membuat channel baru).
- Identitas, token, font tidak diubah.

## Urutan & dependensi
```
T1 DayRingModel: now/next/pauseReason + test ── T2 DayRing tampilkan (U2, U4)
T3 TaskCard FlowRow (U1)            (mandiri)
T4 TaskRow tanpa tombol saat jalan (U5)   (mandiri)
T5 RunScreen ikon Error (U3)        (mandiri)
T6 cek sebelum MULAI (U6a)          (setelah T2 — file sama)
T7 copy notifikasi & gelembung (U6b)  (mandiri)
T8 versi 1.10.0 + APK + screenshot → CHECKPOINT owner
```
Risiko tertinggi dulu: T1–T2 (lingkaran = layar utama; teks panjang + font 1.3 di 360 dp).

## Task

### T1 — DayRingModel: app sekarang, berikutnya, alasan jeda (S)
Tambah `now`, `next`, `pauseReason` ke `DayRingUi`. RUNNING harian: `now = "<Tahap> · <app>"`, subtitle `"3/12"`,
`next = "Berikutnya: <app>"` (null di item terakhir). RUNNING Test: `now = "Test · <app>"`, next dari `queue[1]`.
PAUSED: title "Dijeda", alasan → `pauseReason`, subtitle = progres.
- Terima: test baru untuk harian, Test, item terakhir, jeda (alasan tidak di subtitle).
- Verifikasi: `./gradlew testDebugUnitTest --tests '*DayRingModelTest*'`, lalu `./gradlew test`.
- File: `presentation/viewmodel/DayRingModel.kt`, `DayRingModelTest.kt`.

### T2 — DayRing menampilkan now/next + strip jeda (S)
Dalam lingkaran: persen, `now` (1 baris, elipsis), subtitle progres, sisa waktu. Di bawah lingkaran: baris
"Berikutnya: …" (muted). PAUSED: strip warnSoft (ikon jeda + alasan penuh, tanpa maxLines) di atas tombol Lanjutkan.
`semantics` ikut menyebut now/next/alasan.
- Terima: alasan jeda panjang terbaca penuh di 360 dp + font 1.3; nama app panjang tidak memecah lingkaran.
- Verifikasi: build + screenshot emulator RUNNING & PAUSED (debug run) 360/411, terang/gelap, font 1.0/1.3.
- File: `presentation/ui/components/DayRing.kt`.

### T3 — Tombol kartu membungkus (S)
`TaskCard` actions: `Row` → `FlowRow` (`horizontalArrangement` + `verticalArrangement` spacedBy sm). Signature
`actions: @Composable FlowRowScope.() -> Unit` (pemanggil hanya memakai Button/OutlinedButton/TextButton).
- Terima: kartu Install belum terpasang dengan "Gabung tes · Play Store · Lihat login" tidak meluber di 360 dp + font 1.3.
- Verifikasi: build + screenshot; `./gradlew lint`.
- File: `presentation/ui/components/TaskCard.kt` (+ pemanggil bila tipe scope berubah).

### T4 — Kartu tanpa tombol saat run aktif (XS)
`TaskRow`: bila `state.runActive || state.otherRunActive` → `actions = null`. Chip status tetap.
- Terima: saat debug run berjalan, tidak ada tombol di kartu; setelah selesai tombol kembali.
- Verifikasi: build + screenshot saat jalan.
- File: `presentation/ui/screens/TodayScreen.kt`.

### T5 — Layar Error memakai ikon danger (XS)
`Finished(…, icon, tint)`: Error → `Icons.Default.ErrorOutline` + `t.danger`; Idle → ikon netral muted; selesai tetap centang ok.
- Terima: tidak ada centang hijau pada Error.
- Verifikasi: build; baca kode (state Error sulit dipicu di emulator).
- File: `presentation/ui/screens/RunScreen.kt`.

### T6 — Cek sebelum MULAI (XS)
Mode IDLE: di bawah strip charger, satu baris cek "Chrome & Play Store login akun tester HP ini" (ikon akun, muted,
netral — bukan warn). Strip charger tetap seperti sekarang.
- Terima: tampil hanya di IDLE; tidak ada teks < 12 sp; sentuh tidak terpengaruh.
- Verifikasi: screenshot IDLE.
- File: `presentation/ui/components/DayRing.kt`.

### T7 — Notifikasi & gelembung berbahasa Indonesia, tanpa emoji (S)
`notification_title` "Otomasi berjalan", channel desc Indonesia, "Initializing..." → "Menyiapkan…",
`"<app> - 03:12 remaining"` → `"<app> · sisa 03:12"`, `notification_elapsed_time` "Berjalan %s", aksi "Jeda"/"Hentikan";
gelembung `⏸️/▶️` → "Jeda"/"Lanjut".
- Terima: kriteria selesai #6 (grep = 0).
- Verifikasi: grep + build + notifikasi dilihat di emulator saat debug run.
- File: `service/AutomationForegroundService.kt`, `service/FloatingTimerService.kt`, `res/values/strings.xml`.

### T8 — Rilis v1.10.0 + CHECKPOINT owner (S)
versionCode 12 / 1.10.0; `./gradlew test lint assembleRelease`; salin ke `dist/AppAutomation-v1.10.0.apk`;
daftar cek HP di `tasks/uji-hp.md` §Fase 2; screenshot emulator (Hari ini IDLE/RUNNING/PAUSED, kartu jalan, notifikasi)
360/411 terang/gelap/font 1.3 dikirim ke owner. Review 5 sumbu sebelum lapor.
- File: `app/build.gradle.kts`, `tasks/uji-hp.md`.

## Checkpoint
- Setelah T2: test hijau, screenshot lingkaran RUNNING & PAUSED dilihat sendiri.
- Setelah T7: test + lint hijau, semua screenshot.
- T8: **CHECKPOINT owner** sebelum APK dibagikan ke tim.

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Isi lingkaran 236 dp tidak muat di font 1.3 | Sedang | now 1 baris elipsis; "Berikutnya" di luar lingkaran; screenshot font 1.3 |
| `FlowRowScope` mengubah tipe parameter TaskCard | Rendah | cek semua pemanggil saat build |
| State jeda sulit dipicu di emulator | Rendah | jeda manual dari layar progres; alasan otomatis = memori rendah (sudah teruji Fase 1) |
| Nama channel notifikasi lama tersimpan di HP | Rendah | Android memperbarui nama channel saat `createNotificationChannel` dipanggil ulang |
