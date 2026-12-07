# Spec Fase 2 — UI/UX kecil (v1.10.0)

Asal: `tasks/analisa-2026-12.md` §5 + §6 Fase 2. Standar: `house-ui` §3/§4 (edit kecil, **identitas "Papan Operator"
tetap** — token, font, bentuk di `tasks/spec-visual.md` tidak diubah). Lanjut setelah Fase 1 (v1.9.0).

## Objective
Tester di HP tim harus bisa menjawab tiga pertanyaan dalam satu lirikan: **sedang apa, app mana, apa yang harus saya
lakukan**. Sekarang lingkaran hanya menampilkan "Install 3/12", alasan jeda terpotong, kartu masih penuh tombol
saat "HP jangan dipakai", tombol kartu meluber di HP 360 dp, layar Error memakai centang hijau, dan notifikasi
berbahasa Inggris. Fase ini hanya memperbaiki tampilan dan teks: tidak ada mesin, izin, atau layar baru.

## Cakupan (6 perubahan)
| # | Perubahan | Sekarang | Sesudah |
|---|---|---|---|
| U1 | Tombol kartu membungkus | `Row` di `TaskCard.kt` → tombol ke-3 meluber di 360 dp / font 1.3 | `FlowRow`, tombol turun baris; sentuh ≥ 48 dp |
| U2 | Alasan jeda di luar lingkaran | alasan di dalam lingkaran, `maxLines = 3`, terpotong | lingkaran: "Dijeda"; di bawahnya strip alasan penuh (warnSoft, ikon jeda) di atas tombol Lanjutkan |
| U3 | Ikon layar Error | `RunScreen` `Finished("Error", …)` pakai centang hijau | ikon silang/peringatan warna danger; Test/Rating selesai tetap centang hijau |
| U4 | "Sekarang & berikutnya" di lingkaran | subjudul "Install 3/12" | subjudul `Install · <nama app>` + `3/12`; baris kecil "Berikutnya: <app>" (Test: dari antrean) |
| U5 | Kartu tenang saat jalan | kartu tetap penuh tombol saat run aktif | saat run aktif, tombol manual kartu disembunyikan; kartu yang sedang dikerjakan tetap ber-chip "Berjalan" |
| U6 | Cek sebelum MULAI + copy & notifikasi | hanya hint charger; notifikasi "Automation Running", "Initializing...", "- 03:12 remaining", emoji ⏸️/▶️ di gelembung | di bawah MULAI: dua baris cek (charger · "Chrome & Play Store login akun tester") ; notifikasi & gelembung berbahasa Indonesia tanpa emoji ("Otomasi berjalan", "Menyiapkan…", "<app> · sisa 03:12", "Jeda"/"Lanjut") |

## Di luar cakupan / nanti
- **Waktu per tahap** (analisa §6): butuh catat waktu mulai/selesai tiap tahap di mesin run → bukan "UI kecil". Usul: Fase 3.
- Daftar "yang perlu kamu" di akhir hari, Riwayat 17 kartu identik, badge "App gagal" permanen → Fase 3.
- Peta makna kuning (warn dipakai 4 arti) → dicatat; hanya dibereskan bila U2/U6 menyentuhnya (strip charger tetap).
- Notifikasi bersegmen Android 16 ProgressStyle → nanti (butuh API 36).
- Mengganti token, font, ikon app, atau tata letak layar lain.

## Tech stack & perintah
Kotlin 1.9.20 · Compose Material 3 · Hilt · Room. Dari root `app/`-proyek:
```
./gradlew test                 # unit test (245 saat ini)
./gradlew lint                 # 0 error
./gradlew assembleDebug        # build uji emulator
./gradlew assembleRelease      # APK rilis → dist/AppAutomation-v1.10.0.apk
```
Emulator `appautomation_uji`; debug run: `adb shell am broadcast -a com.appautomation.DEBUG_RUN_TASK -p com.appautomation --es taskId uji-x --es pkg <pkg> --es appName X`.

## Struktur yang disentuh
- `presentation/viewmodel/DayRingModel.kt` (+ test `DayRingModelTest.kt`) — U2, U4 (logika teks murni, diuji).
- `presentation/ui/components/DayRing.kt` — U2, U4, U6.
- `presentation/ui/components/TaskCard.kt` — U1.
- `presentation/ui/screens/TodayScreen.kt` (`TaskRow`) — U5.
- `presentation/ui/screens/RunScreen.kt` (`Finished`) — U3.
- `service/AutomationForegroundService.kt`, `service/FloatingTimerService.kt`, `res/values/strings.xml` — U6.

## Gaya kode
Ikuti yang ada: warna hanya lewat `AppTheme.tokens`, jarak lewat `AppSpace`, teks Indonesia boleh inline. Logika teks
dihitung di `DayRingModel` (murni), Compose hanya menampilkan:
```kotlin
data class DayRingUi(
    val mode: Mode = Mode.LOADING,
    val title: String = "", val subtitle: String = "",
    val now: String? = null,      // "Install · Platinum"   (U4)
    val next: String? = null,     // "Berikutnya: OREBITRA" (U4)
    val pauseReason: String? = null, // tampil di strip, bukan di lingkaran (U2)
    ...
)
```

## Strategi uji
- Unit test `DayRingModelTest`: U2 (PAUSED → title "Dijeda", alasan di `pauseReason`, bukan subtitle), U4 (nama app
  sekarang + berikutnya untuk run harian dan Test; app terakhir → tanpa "Berikutnya").
- Tanpa test Compose baru (proyek belum punya); verifikasi visual lewat screenshot emulator.
- Regresi: `./gradlew test` + `lint` hijau.

## Batasan
- **Selalu:** commit per task; screenshot emulator 360 dp & 411 dp, terang & gelap, font 1.0 & 1.3, dilihat sendiri.
- **Tanya dulu:** mengubah token/warna/font; menambah dependensi; menyentuh logika run (DailyRunManager, coordinator).
- **Jangan:** run penuh di A71 (HP pribadi owner); izin/layar baru; dialog konfirmasi tambahan.

## Kriteria selesai
1. Di 360 dp + font 1.3: tidak ada tombol kartu terpotong/meluber; alasan jeda terbaca penuh.
2. Saat jalan, lingkaran menyebut nama app yang dikerjakan dan app berikutnya (run harian dan Test).
3. Saat jalan, kartu task tidak menampilkan tombol manual.
4. Layar Error memakai ikon & warna danger.
5. Di bawah MULAI ada cek charger + login Chrome/Play.
6. `grep -rn "Initializing\|remaining\|Automation Running\|⏸️\|▶️" app/src/main` = 0.
7. Test + lint hijau; APK `dist/AppAutomation-v1.10.0.apk` (versionCode 12).
8. **CHECKPOINT owner**: screenshot emulator (dan HP tim bila tersedia) sebelum dibagikan ke tim.

## Keputusan owner (6 Des 2026)
- Cakupan U1–U6 disetujui; identitas tetap; versi v1.10.0.
- "Waktu per tahap" pindah ke Fase 3.
- Saat run aktif, kartu task tanpa tombol sama sekali.
