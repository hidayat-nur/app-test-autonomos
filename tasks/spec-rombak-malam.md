# Spec — Rombak UI "Mode Malam" (B + tombol MULAI bulat dari C)

> Standar: `house-ui` §2c + `references/mobile-app.md` + `references/anti-generik.md`. Papan pilihan:
> https://claude.ai/artifact/JPDFPm1ixu2Ww4YfUpQ1yP (owner 9 Des 2026: pilih **B Mode Malam + tombol MULAI bulat dari C**).
> Spec visual lama (`tasks/spec-visual.md`, "Papan Operator" v2) tetap berlaku untuk hal yang tidak diubah di sini.
> Ini **hipotesis**. Diuji di CHECKPOINT 1 (layar Hari ini jalan di HP) sebelum layar lain ikut dirombak.

## 1. Tujuan
Tim tester menjalankan HP mulai pukul 20.00, malam hari, sering di ruangan redup, dan HP ditinggal berjam-jam.
Layar harus: (1) terbaca dari jauh sekilas ("4/12 Install"), (2) cukup satu tekan untuk mulai, (3) terasa halus dan
premium ("smooth, wash wush", kata owner). Owner menilai dari rasa pakai di HP tim, bukan dari jumlah fitur.

**Sukses =** owner mencoba Hari ini di HP dan bilang "enak", lalu tim memakai v1.13.0 tanpa bertanya "tombolnya mana".

## 2. Asumsi (koreksi bila salah)
1. **Hanya tampilan.** Logika kerja (DayRunCoordinator, pipeline, Firestore, laporan) tidak disentuh. ViewModel boleh
   ditambah field turunan untuk tampilan saja.
2. **Gelap saja.** App selalu gelap, tidak mengikuti setelan sistem (keputusan D1).
3. **Identitas tetap "Papan Operator"**: marine + amber sinyal + IBM Plex. Mode Malam = versi malamnya, bukan identitas
   baru. Registri identitas cukup diperbarui, tanpa entri baru.
4. Error 429 opt-in, jatah HP, dan isi Tab Manual **di luar cakupan** (owner 9 Des). Tab Manual hanya ikut berganti kulit.
5. Uji tidak menyentuh A71. Emulator `appautomation_uji` memuat task asli tim, jadi **tanpa key event/tap buta**
   (memori emulator-real-tasks). Uji rasa dilakukan owner sendiri di HP tim.

## 3. Dunia nyata → wujud (anti-generik A, satu metafora: **panel mesin shift malam**)
| Benda nyata | Yang diambil | Wujud di app |
|---|---|---|
| Tombol start mesin (push-button jamur kuning dengan bezel) | Bulat, besar, satu warna sinyal, cincin bezel | **Tombol MULAI bulat** amber Ø ±200dp dengan cincin bezel gelap; ditekan → tenggelam sedikit (scale 0.96) + getar |
| Penghitung produksi di dinding pabrik | Satu angka raksasa, terbaca dari jauh | **Angka besar** `4/12` IBM Plex Sans Condensed Bold ±88sp, penyebut redup |
| Bar LED level di panel | Segmen menyala satu per satu | **Bar segmen per tahap** (Hapus·Install·Update·Rating·Test), segmen aktif amber terisi sesuai persen |
| Papan shift (label ↔ angka berbaris) | Baris tanpa kotak, angka rata kanan | **Baris ringkasan** label kiri, angka tabular kanan, garis tipis pemisah, tanpa kartu |

Referensi app (Ultrahuman, Nothing X, Equinox, Cloudflare 1.1.1.1, Nike Run) hanya untuk struktur dan rasa.

## 4. Token Mode Malam (hex hanya di `Tokens.kt`, kontras dihitung saat T1 dan ditulis di komentar)
| Peran | Nilai awal | Arti tunggal (peta makna warna) |
|---|---|---|
| background | `#0A0F17` | latar malam |
| surface / surfaceAlt | `#121925` / `#1A2230` | sheet, bidang tombol sekunder |
| line | `#1F2938` | garis pemisah baris, segmen kosong |
| ink | `#EEF2F8` | teks utama, segmen tahap **selesai** |
| muted | `#8A96A8` | teks kedua, penyebut angka (`/12`), tahap belum |
| brand (marine malam) | `#9DB8EA` | ikon nav aktif, tautan |
| **cta / sinyal amber** | `#F5C400`, on `#1A1500` | **"sekarang / tekan ini"**: tombol MULAI, tahap yang sedang jalan, segmen aktif. Tidak untuk hal lain |
| ok | `#8BD48F` | hari selesai tanpa masalah |
| warn | `#F2C14E` → **diganti oranye `#FF9F43`** | perlu manual / dijeda (dibedakan dari amber "sekarang") |
| danger | `#FF8A80` | gagal |
Status tetap solid. Tidak ada gradient atau glow (§4 terlarang), kecuali cahaya lembut amber di bawah tombol MULAI saat idle, bila lolos uji mata.

## 5. Tipografi
IBM Plex Sans (yang sudah dibundel) + **IBM Plex Sans Condensed Bold** (OFL, dibundel) **hanya untuk angka besar dan
kata status besar** (MULAI, BERJALAN, SELESAI). Satu keluarga, jadi satu suara. Angka selalu `tnum`. Skala baru:
`displayLarge` 88/88 condensed (angka), `displayMedium` 32 condensed (kata status), sisanya tetap.

## 6. Layar Hari ini (CHECKPOINT 1) — 4 keadaan
```
 IDLE (belum mulai)            BERJALAN                         SELESAI
 Hai, Linda                    Hai, Linda · sisa ±38 mnt        Hai, Linda
 Rabu, 9 Des                   INSTALL          (amber)         SELESAI        (ok)
                               4/12             (88sp)          11/12 beres · 1 perlu kamu
 Install 12 · Rating 11        Kas Warung                       ▮▮▮▮▮ (semua putih)
 Hapus 3 · Test semua          Berikutnya: Resep Nusantara      Hapus    3/3
                               ▮▮[▮▯▯]▯▯  bar segmen            Install 11/12  ← oranye
     ╭───────────╮             Hapus     3/3 · 2 mnt            ...
     │   MULAI   │ amber Ø200  Install   4/12      ← amber      Yang perlu kamu (daftar)
     ╰───────────╯             Update    —
 Colok charger · HP jangan     Rating    —                      [ Coba lagi yang gagal (1) ]
 dipakai selama berjalan       [ Jeda ]  (surfaceAlt, 48dp)
```
- **Transisi IDLE → BERJALAN:** tombol bulat mengecil dan memudar, lalu angka besar naik dari bawah (±350ms, spring,
  tanpa pantul berlebihan). Angka berganti dengan *roll* vertikal per digit. Segmen terisi halus. Tahap selesai →
  baris dicentang dengan pop kecil. Selesai hari → getar 1× + angka berubah jadi SELESAI. Semua animasi mati bila
  "kurangi animasi" aktif.
- **DIJEDA:** label tahap oranye + alasan satu kalimat + tombol **Lanjutkan** amber (hanya di sini amber muncul selain MULAI).
- **Tanggal lain** (kemarin/besok): tanpa tombol MULAI, tampilkan baris ringkasan + daftar task seperti sekarang (dikulit ulang).
- 4 state: loading = kerangka angka + baris redup; kosong = "Tidak ada task <tgl>"; error = kalimat + Coba lagi; offline = baris oranye "Offline — data terakhir".
- Sapaan tanpa avatar dan tanpa emoji (anti-generik C).

## 7. Layar lain (setelah CP1 di-ACC) — inventaris komponen (anti-generik B)
| Komponen | Layar | Jenis | Wujud baru |
|---|---|---|---|
| Tombol MULAI bulat | Hari ini | **Khas** | §3 |
| Angka besar + kata status | Hari ini, Progres | **Khas** | Plex Condensed |
| Bar segmen tahap | Hari ini, Progres | **Khas** | §3 |
| Baris ringkasan label↔angka | Hari ini, Progres, Riwayat | **Khas** | §3, ganti kartu statistik lama |
| Baris task (StageRail + strip status) | Hari ini tgl lain, App gagal, Manual | **Khas** | baris tanpa kartu, strip status 3dp kiri |
| Nav bawah 4 tab | semua | Konvensi | latar `background`, garis atas `line`, item aktif = garis amber 2dp di atas ikon + label ink (bukan pil Material) |
| Tombol sekunder | semua | Konvensi | bidang `surfaceAlt`, sudut 12dp, 48dp; aksi kedua = tautan teks |
| Sheet (kredensial, mulai) | Hari ini | Konvensi | `surface`, sudut atas 24dp |
| Dialog identitas | pertama buka | Konvensi | dikulit ulang, isi tetap |
| Pengaturan HP (izin) | Pengaturan | Netral | baris izin + status solid |
Layar: Hari ini · Progres (RunScreen) · Manual · App gagal · Riwayat · Pengaturan HP · dialog identitas.

## 8. Keputusan owner (D1–D3) — DIKUNCI 9 Des 2026: semua sesuai rekomendasi
- **D1 Gelap saja?** Rekomendasi: **ya**. Satu wajah di semua HP, cocok kerja malam, lebih sedikit yang diuji.
- **D2 Upgrade Kotlin 2 / Compose baru dulu?** Rekomendasi: **tunda**. Semua gerak di §6 bisa dibuat dengan Compose
  sekarang (BOM 2023.10). Upgrade tidak terlihat oleh tim, tetapi berisiko membuat build/Hilt/Room rusak dan butuh ±½–1 hari. Ditaruh di daftar "nanti".
- **D3 Rilis:** rombak keluar sebagai **v1.13.0**. v1.12.0 tidak perlu dibagikan terpisah bila v1.13.0 siap ≤ 2 hari
  (identitas tester sudah termasuk di 1.13.0).

## 9. Perintah
- Build: `./gradlew assembleDebug` · Test: `./gradlew testDebugUnitTest` · Lint: `./gradlew lintDebug`
- Pasang ke emulator: `adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk` (tanpa key event)
- Screenshot: `adb -s emulator-5554 exec-out screencap -p > <scratchpad>/shot.png`
- Kontras: `node ~/.claude/skills/house-ui/scripts/contrast.mjs "#EEF2F8:#0A0F17" ...`

## 10. Struktur & gaya kode
- Token: `presentation/ui/theme/Tokens.kt` (satu-satunya hex). Font: `res/font/`.
- Komponen khas baru: `presentation/ui/components/night/` (`StartOrb`, `BigCount`, `StageSegments`, `SummaryRows`).
- Ikuti gaya yang ada: `val t = AppTheme.tokens`, `MaterialTheme.typography.*`, komentar singkat "kenapa".
- State: `StateFlow` + `collectAsStateWithLifecycle()`. Teks Indonesia inline.

## 11. Pengujian
- Unit test untuk logika tampilan baru (mis. pembentuk baris ringkasan, fraksi segmen) di `app/src/test`.
- Screenshot emulator 360dp & 411dp, skala font 1.0 dan 1.3, **dilihat sendiri**. Keadaan BERJALAN/DIJEDA dibuat dengan
  wifi mati (jeda otomatis) atau `DEBUG_RUN_TASK`, bukan dengan menekan MULAI.
- Uji tukar buta (§2e D) dijalankan pada screenshot semua layar **sebelum CHECKPOINT 2**. CP1 hanya satu layar,
  jadi dinilai lewat rasa di HP sesuai janji di papan.

## 12. Batas
- **Selalu:** commit per task, build + test hijau sebelum commit, hex hanya di Tokens, sentuh ≥ 48dp, teks ≥ 12sp.
- **Tanya dulu:** menambah dependensi selain font, menyentuh logika service/pipeline, mengubah skema Firestore.
- **Jangan:** memakai A71, mengirim key event ke emulator, menekan MULAI di emulator dengan internet menyala, menambah izin/layar baru.

## 13. Selesai bila
- [ ] Hari ini 4 keadaan sesuai §6, berjalan di emulator 360/411dp, font 1.0/1.3, tanpa teks terpotong.
- [ ] CP1: owner mencoba di HP tim dan ACC (atau memberi koreksi yang sudah diterapkan).
- [ ] Layar lain dikulit ulang sesuai §7; `grep "Color(0x"` di luar Tokens = 0; `fontSize =` di `screens/` = 0.
- [ ] Uji tukar buta + tabel hasil; CP2 owner ACC.
- [ ] Review 5 sumbu; v1.13.0 APK di `dist/`; registri identitas diperbarui (Mode Malam).

## Di luar cakupan / nanti
Opt-in 429 · jatah HP · isi baru Tab Manual · upgrade Kotlin 2/Compose · Lottie · mode terang.
