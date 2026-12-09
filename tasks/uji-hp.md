# Daftar uji di HP fisik — Rombak v2 (operator)

> Emulator tidak punya akun Play/Chrome, jadi alur Play Store & Chrome hanya bisa diuji di HP tester asli.
> Yang sudah terverifikasi di emulator: layar, status, pipeline berjalan & mencatat kegagalan dengan rapi (tanpa crash).

Siapkan: 1 HP tester dengan Chrome + Play Store login akun tester, tanggal dengan ≥1 task per tipe
(Hapus, Install baru dengan kredensial, Update, Rating). Buka app → layar Izin → aktifkan semua → Hari ini.

| # | Langkah | Hasil yang diharapkan | OK? |
|---|---|---|---|
| 1 | Hari ini → "Jalankan semua" → sheet → Mulai | Notifikasi "Hapus <app> (1/N) · …", bubble "1/N", HP mengerjakan sendiri | |
| 2 | Tahap Hapus | Dialog sistem muncul, terkonfirmasi sendiri, kartu jadi **Selesai** | |
| 3 | Tahap Install: Chrome | Halaman testing terbuka, "Become a tester" diklik sendiri (atau sudah "You are a tester") | |
| 4 | Tahap Install: Play Store | Tombol Install ditekan sendiri, menunggu sampai terpasang | |
| 5 | Install dengan kredensial | App dibuka, form diisi, login terkirim → **Selesai**; bila form tak dikenali → **Perlu manual** (kuning) + "Lihat login" | |
| 6 | Tahap Update | Update ditekan; bila sudah terbaru → Selesai | |
| 7 | Tahap Rating | 5 bintang + ulasan terkirim → Selesai | |
| 8 | Sengaja gagal: task dengan package salah | Kartu **merah** + alasan, pipeline **lanjut** ke task berikutnya | |
| 9 | Jeda dari notifikasi saat install berjalan | Langkah selesai dulu, lalu "Dijeda"; Lanjutkan meneruskan task berikutnya | |
| 10 | Hentikan di tengah | Task yang terpotong kembali ke **Belum**; yang selesai tetap Selesai | |
| 11 | Tutup app, buka lagi | Status semua task masih sama (tersimpan) | |
| 12 | Hari ini → "Coba lagi yang gagal" | Hanya task gagal/perlu manual yang dijalankan | |
| 13 | Tab Test → pilih app → Test | Masih berjalan seperti sebelumnya; tombol Jalankan semua di Hari ini berubah "Test/Rating sedang jalan" | |
| 14 | Mode gelap HP | Semua layar terbaca, chip status tetap jelas | |
| 15 | HP kecil / font besar (setelan aksesibilitas 1.3×) | Tidak ada teks terpotong di Hari ini & Progres | |

Catat yang gagal + screenshot → masuk ke sesi berikutnya sebagai temuan.

## Fase 2 — Login dengan AI (DeepSeek) · A71, 28 Nov 2026 malam

Cara uji: kartu "Perlu manual" → **Coba lagi** (tahap Install + login). Rating/Hapus tidak disentuh.

| App | Sebelum (v2) | Dengan AI | Langkah AI | Biaya |
|---|---|---|---|---|
| Liqaa Taaruf | Login heuristik OK | Tetap heuristik, 0 panggilan AI | 0 | Rp 0 |
| Platinum | "Form login tidak dikenali" (login di menu) | AI buka menu → tombol login → isi → captcha "47WZ9" dijawab benar → **Selesai** | 8 total (3 run) | ≈Rp 39 |
| OREBITRA (game landscape) | "Form login tidak dikenali" | AI isi email, game hampir tak membuka elemen layar → **Perlu manual** "Login AI: 4 langkah, berhenti: layar tidak berubah" | 14 total (4 run) | ≈Rp 52 |
| Axolotlku | "Login dikirim tapi form masih tampil" | Tidak diserahkan ke AI (form biasa user+sandi ditolak = cek kredensial) | 0 | Rp 0 |

Catatan:
- Platinum: tekan Masuk terakhir dilakukan heuristik karena jawaban captcha dari AI masih tersimpan di field; urutan "isi captcha → tekan Masuk" oleh AI diverifikasi di smoke test layar Platinum asli.
- Bug yang ditemukan & sudah diperbaiki: layar dianggap "tidak berubah" sebelum halaman selesai dimuat; AI mengetik ulang captcha terus; AI membaca tombol keyboard; AI mengetuk tombol ⏸️/⛔ bubble timer app sendiri (pipeline berhenti).
- Rata-rata 1 detik per langkah AI, screenshot jalan di Android 13.

## Fase 2 — Daftar dengan AI · A71, 28 Nov 2026 malam

| App (tanpa kredensial) | Layar pertama | Hasil | Panggilan AI |
|---|---|---|---|
| SayWhat AI | Onboarding "Get Started", tanpa form akun | **Selesai**, tidak didaftarkan | 0 |
| Jadi Bukit | "Tanpa iklan, tanpa akun" | (tidak dijalankan ulang; layar pertama tanpa akun → Selesai) | 0 |

- Daftar sungguhan belum teruji di HP: tidak ada app tanpa kredensial di A71 yang langsung meminta akun. Keputusan model
  di tiap tahap (tombol Google, pilih akun pertama di pemilih Google) terverifikasi lewat smoke test ke API DeepSeek.
- Batas yang diketahui: app yang menampilkan onboarding dulu baru minta akun **tidak** didaftarkan (pemicu daftar hanya
  melihat layar pertama, supaya app tanpa akun tidak memakan biaya AI).
- Re-run satu task di build debug: `adb shell am broadcast -a com.appautomation.DEBUG_RUN_TASK -p com.appautomation --es taskId <id>`.
- Selama uji, layanan aksesibilitas app sempat mati karena `am force-stop` dari sesi uji; sudah diaktifkan kembali lewat adb
  (hindari force-stop app ini di HP tim — Android 13 ikut mematikan aksesibilitasnya).

## Tahap Hapus di HP asli · A71, 28 Nov 2026 22.30

Task Hapus hari itu (dari Firestore): Kalkulator Pedagang & Lunaya. Keduanya dipasang dulu dari Play Store, lalu tahap Hapus
dijalankan per task lewat pemicu debug.

| Uji | Hasil |
|---|---|
| Kalkulator Pedagang sendiri | Dialog hapus muncul, "Oke" ditekan otomatis, app hilang → **Selesai** (±2,5 dtk) |
| Kalkulator Pedagang + Lunaya berturut-turut | Keduanya "Oke" otomatis → **Selesai**, total 4 detik |

Teks tombol dialog Samsung (Android 13): "Oke" — sudah ada di kamus `UNINSTALL_CONFIRM`. HP merek lain bisa berbeda;
bila tidak cocok kartu jadi merah "Tombol konfirmasi hapus tidak ditemukan" dan pipeline lanjut.

## Tahap Rating di HP asli · A71, 28 Nov 2026 22.34–22.43

- App task Rating hari itu berstatus **Akses Awal** (uji tertutup): Play hanya menyediakan **"Masukan pribadi untuk developer"**
  (bintang + teks, hanya dilihat developer), bukan ulasan publik.
- Tidak satu pun dari 9 app Rating terpasang di A71 → tanpa dipasang dulu, semua task Rating akan **merah** ("App tidak terpasang").
- Bug yang ditemukan & diperbaiki (commit di atas): bintang diketuk di luar layar; ketuk buta dekat tombol Uninstal; teks ulasan
  dianggap gagal karena penghitung terlambat; dialog "Terima kasih" dianggap gagal.

| App | Hasil | Bukti |
|---|---|---|
| LoketPro (dipasang untuk uji) | **Selesai**, 5 bintang + ulasan template | Halaman Play: "Masukan pribadi Anda · Bordertech 0019 · Nilai bintang 5.0 · 28/11/26" |
| LoketPro dijalankan ulang | **Selesai** tanpa kirim ulang ("sudah diulas") | log |
| WASIAT (dipasang untuk uji) | **Selesai** dalam ±4 detik setelah halaman terbuka | Halaman Play: "Masukan pribadi Anda · Bordertech 0019" |

LoketPro dan WASIAT dibiarkan terpasang di A71.

## Ketahanan pipeline · A71, 28 Nov 2026 23.04–23.09

| Uji | Hasil |
|---|---|
| Wi-Fi + data dimatikan, run dimulai | Menunggu internet 60 dtk → **Dijeda otomatis** "Tidak ada internet — sambungkan, lalu tekan Lanjutkan"; task tetap **Belum** |
| Internet dinyalakan, tekan Lanjutkan | Task dijalankan → Selesai (1/1) |
| Rating untuk app yang belum terpasang ("kita pakai Kloa") | Dipasang otomatis dari Play → masukan 5★ terkirim → Selesai (±25 dtk) |

Belum diuji di HP (jalurnya sama dengan jeda internet, ada unit test): Accessibility mati di tengah run, layar terkunci,
putaran sapu untuk task FAILED.

### 29 Nov 21.33 — A71, v1.8 (cek tampilan saja)
- Hari ini: tab bar "Hari ini · Manual · App gagal · Riwayat"; MULAI tampil.
- Manual: daftar hanya app web terpasang, cari, sheet LoketPro ("Test app ini · 1 mnt", "Buka di Play Store") — tidak ditekan.
- Pengaturan HP: Lama test 1 mnt (stepper), "192 app belum terpasang · Pasang semua (192)" — tidak ditekan (HP pribadi).

### 29 Nov 21.47–22.25 — A71, v1.8: MULAI penuh pertama (owner menekan sendiri)
Alur jalan sendiri sampai "Selesai": Hapus 6/6 (sudah) → Install 5 → Rating 9 (+ putaran ulang 2) → **pindah otomatis** ke Test semua 23 app (+ ulang 4) → DONE. ±38 mnt, tanpa sentuhan.
- Install: BlessingWords, Neduh, AirHour ✓. Keliling "Perlu manual" (jawaban DeepSeek tak terbaca di langkah 1 → **fix 732d950**).
  PPHTGD "Perlu manual" (app TWA: login di Chrome — dibiarkan manual).
- Rating 8/9 ✓ (Zonpay lolos di putaran ulang). Juragan Kos gagal: Play minta **verifikasi usia** akun bordertech0019 (menunggu 4 mnt ×2 → **fix 36a070a** langsung dikenali; akun perlu diverifikasi pemiliknya sekali).
- Test 19/23 ✓. Gagal: Muslim+ (crash sendiri tiap dibuka: WorkDatabase — **temuan untuk pemilik app**; alasan kini "kemungkinan crash", 359a1c2),
  AUFPOS & PPHTGD (app TWA tampil di Chrome → dianggap tidak di depan) dan Petani Cerdas (dialog izin Android di depan) → **fix c5a8516**.
- Layar akhir tidak jujur: "Test semua 23/23 ✓" padahal 4 gagal; Install 3/5 vs daftar 4/5 → **fix (passed/total, daftar-AI mentok tetap Perlu manual)**.

## Fase 1 — v1.9.0 (6 Des 2026) — daftar cek di HP tim
APK: `dist/AppAutomation-v1.9.0.apk` (database naik ke v4, data lama tetap). Isi Izin → kartu "Akun Google tester" (opsional).
- [ ] App tanpa kredensial yang tidak minta akun → Selesai.
- [ ] App tanpa kredensial, minta akun, ada tombol Google → masuk Google; "Lihat login" = `<akun> (Google)`.
- [ ] App tanpa kredensial, minta akun, tanpa Google → Selesai + "Terpasang · butuh akun …", tanpa baris AI di Riwayat.
- [ ] App berkredensial → login seperti biasa (regresi).
- [ ] App yang tidak ada di Play / HP tidak kompatibel → Gagal, tidak diulang di putaran ulang.
- [ ] MULAI kedua di hari yang sama → tidak ada baris AI baru untuk app yang tadi "Perlu manual".
- [ ] Logcat `RegisterStep` per app: label tombol yang terbaca (cek tombol login yang "tidak terlihat").
Sudah dicek di emulator: Settings → Selesai; app macet → Gagal; memori 343 MB → jeda; migrasi v3→v4; APK rilis terbuka.

## Fase 2 — v1.10.0 (7 Des 2026) — tampilan kecil
APK: `dist/AppAutomation-v1.10.0.apk` (versionCode 12, data lama tetap). Screenshot emulator: `dist/screens-v1.10.0/`.
- [ ] MULAI: di bawah strip charger ada baris "Chrome & Play Store login akun tester HP ini".
- [ ] Saat jalan: lingkaran menyebut `<tahap> · <nama app>` + `3/12`; di bawahnya "Berikutnya: <app>" (Test juga).
- [ ] Saat jalan: kartu task tanpa tombol; setelah selesai/berhenti tombol kembali.
- [ ] Dijeda otomatis (mis. internet mati): alasan penuh di strip kuning di atas Lanjutkan; jeda manual tanpa strip.
- [ ] Notifikasi: "Otomasi berjalan", tombol Jeda/Lanjut/Hentikan tanpa emoji; gelembung pakai ikon, bukan emoji.
- [ ] HP kecil / font besar: tombol kartu turun baris, judul "Kemarin" tidak terpotong.
Sudah dicek di emulator (360 dp font 1.3 gelap + 411 dp font 1.0 terang): jeda, nama panjang 2 baris, kartu 3 tombol
membungkus, kartu tanpa tombol saat jalan, judul tanggal; APK rilis terbuka. Notifikasi belum dilihat langsung (jalur uji debug
tidak menyalakan service) → cek di HP tim.

## Fase 3 — v1.11.0 (7 Des 2026) — yang perlu kamu, waktu tahap, laporan ke admin web
APK: `dist/AppAutomation-v1.11.1.apk` (versionCode 14, data lama tetap; menggantikan v1.11.0 yang tidak dibagikan —
      v1.11.1 = laporan membaca task dari cache HP, hemat kuota Firestore). Screenshot: `dist/screens-v1.11.0/`.
- [ ] Laporan tetap masuk: buka layar Hari ini (atau MULAI) sekali, lalu ±1 menit kemudian admin web Jadwal menampilkan HP ini.
- [ ] Setelah MULAI selesai dengan ada yang gagal: di bawah lingkaran ada kartu "Yang perlu kamu" — tiap app bermasalah
      sekali, alasan terbaca, "Buka" membuka app (atau Play bila belum terpasang). Task Selesai tidak muncul.
- [ ] Lingkaran Selesai: tiap baris tahap memakai durasi ("Install baru 9/12 · 18 mnt"); jeda tidak ikut dihitung.
- [ ] Test dijeda (mis. layar dikunci): lingkaran menyebut "Test · <app>".
- [ ] Admin web → Daily Schedule hari ini: "Laporan HP: n HP"; per task "HP: … selesai · … gagal", dibuka = nama HP + alasan.
- [ ] Admin web → Master List: "Dites hari ini: n/m HP" naik setelah Test tiap HP selesai.
- [ ] Nama HP di admin web bisa dikenali tim ("Merek Model · 4 huruf"); catat HP mana = siapa bila perlu.
Sudah dicek: galeri debug lingkaran Selesai + daftar (411 dp 1.0 terang, 360 dp 1.3 terang & gelap); laporan dari emulator
sampai di Firestore dalam hitungan detik; admin web lokal desktop & 390 px dengan laporan uji (lalu dihapus).
Setelah perbaikan review (status efektif, tanggal run, alasan tanpa email) laporan BELUM dicek ulang di Firestore: quota baca
project habis 7 Des ±08.05 WIB (429) → cek ulang setelah reset ±15.00 WIB. APK rilis terbuka di emulator tanpa crash.

## Langkah 0 — v1.12.0 (9 Des 2026) — daftar cek di HP tim
APK: `dist/AppAutomation-v1.12.0.apk` (versionCode 15, pasang di atas versi lama, data tetap).
- [ ] Buka app → dialog "Kenalan dulu, ya" (nama + email Google). Tidak bisa ditutup; Simpan mati sampai keduanya valid.
- [ ] Setelah Simpan: judul "Hai, <nama>"; buka ulang app → dialog tidak muncul lagi.
- [ ] Pengaturan HP → Identitas tester → ubah nama → judul ikut berubah.
- [ ] Admin web → Jadwal hari ini: HP tampil "<nama> · <nama HP> · <email sebelum @>" (mis. "Linda · Galaxy A71 · border11").
- [ ] Layar tester tidak menyebut admin/laporan.
Sudah dicek di emulator (update dari v1.11.0, 411 dp terang + 360 dp gelap font 1.3): dialog muncul & menutupi MULAI,
validasi email, "Hai, Linda", nama tetap setelah update ulang, kartu Pengaturan. Nama HP emulator = "sdk_gphone64_arm64".
