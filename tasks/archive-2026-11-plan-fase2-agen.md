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

## Penyederhanaan (arahan owner 28 Nov malam)
> "Pakai AI untuk login kalau ada kredensial; kalau tidak ada, coba daftar dengan AI; kalau mentok, manual. AI juga boleh
> dipakai untuk hal lain yang memang butuh." → Sisa plan dipangkas. **Dibuang:** izin SMS/OTP, layar profil HP, aksi khusus
> pemilih akun Google & tunggu OTP. App minta OTP/KTP/bayar → agen menyerah → **Perlu manual**.

## Status
- [x] T1 domain agen (aksi, parser, digest, guard) · [x] T2 klien DeepSeek + prompt · [x] T3 loop agen + screenshot ·
  [x] T4 LoginStep → agen + Room v3 + Riwayat · [x] fix A71: tunggu layar berubah, captcha `type_text`

## Sisa task
### S1 — Uji login AI di A71 _(tanpa kode baru kecuali perbaikan)_
Platinum (login di menu + captcha), OREBITRA (pohon minim → screenshot + tap_xy), Liqaa regresi (0 panggilan AI).
AC: hasil + langkah + biaya per app tercatat di `tasks/uji-hp.md` §Fase 2.

### S2 — Daftar dengan AI _(M)_
Task tanpa kredensial: setelah install, buka app. Ada layar akun (form login / tombol Masuk / Daftar / Google) → agen
`REGISTER`; tidak ada → selesai seperti v2 (0 panggilan AI). Data daftar dibuat otomatis sekali per HP dan disimpan lokal:
nama acak Indonesia + sandi acak. Email opsional: satu field "Email untuk daftar" di layar Izin; kosong = hanya jalur
"Lanjutkan dengan Google". Pemilih akun Google (`com.google.android.gms`) masuk scope saat daftar; agen mengetuk akun
pertama seperti tombol biasa. Aksi `choose_google_account` dan `wait_otp` dihapus.
- AC: urutan di prompt: Google → email → menyerah. OTP/nomor HP/KTP/bayar → `give_up` → Perlu manual + alasan.
- AC: app tanpa layar akun → biaya 0. Unit test: deteksi layar akun, roles per profil.

### S3 — Akun hasil daftar tampil & dipakai ulang _(S)_
Sukses daftar → `task_run_status.generatedCredentials` (`email:sandi` atau `Google: <akun>`); "Lihat login" muncul juga
untuk akun buatan; hari berikutnya task yang sama tanpa kredensial memakai akun ini untuk login AI.

### S4 — AI untuk langkah lain yang mentok _(nanti, berbasis bukti)_
Kandidat: tombol Install/opt-in/Update tidak ketemu. Dikerjakan hanya bila uji HP menunjukkan langkah itu sering gagal
(sekarang Install 8/8 jalan tanpa AI).

### S5 — Review 5 sumbu + lint + memori handoff _(S)_

## Risiko (yang tersisa)
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Screenshot gagal (FLAG_SECURE, Android < 11) | Agen buta di app Flutter | Mode teks; tap_xy dilarang tanpa gambar; alasan jelas di kartu |
| Model bilang selesai padahal belum | Status salah | Guard menolak `done` saat field sandi masih terlihat |
| Biaya | > Rp 100/app | Maks 12 langkah, gambar 540 px, biaya tampil di Riwayat |
| Key tertanam di APK | Penyalahgunaan | Saldo kecil, rotasi; APK hanya untuk HP tim |

## Fitur kecil: penanda "pernah gagal" dari Warning admin web (owner 28 Nov, opsi "Strip + kartu")
- Sumber: `master_apps` dengan `warning == true` (status ≠ DELETED), dicocokkan ke task lewat `packageName`; catatan = `warningNote`
  ("gagal", "gagal1", …). App hanya membaca, tidak menulis.
- Hari ini: strip kuning di bawah tombol besar ("⚠ N app pernah gagal di test · Kerjakan lebih teliti", ketuk = loncat ke kartu
  pertama) + kartu bingkai kuning 2 dp dan baris "⚠ Pernah gagal: \"gagal1\"". Kartu tetap di tahapnya. Task NOTES tidak ditandai.
- AC: unit test pemetaan (paket cocok, NOTES dilewati, catatan kosong → "gagal", DELETED diabaikan); Firestore gagal dibaca → tanpa
  penanda, layar tetap jalan; screenshot A71 light.

## Audit ketahanan "jangan ada app terlewat" (owner 28 Nov malam)
Celah yang ditemukan (kode dibaca + uji A71) dan perbaikannya:
- **R1 Prasyarat tiap task.** Wake lock sekarang PARTIAL (layar boleh mati) → saat layar mati/terkunci, Accessibility mati atau
  internet putus, semua sisa task merah. Perbaikan: layar dijaga menyala selama run (screen wake lock); sebelum tiap task
  `RunPreflight` (murni, ber-test) memeriksa Accessibility, layar menyala & tak terkunci, internet (tunggu ≤ 60 dtk) → bila
  gagal, run **dijeda** dengan alasan ("Layar terkunci — buka kunci lalu Lanjutkan"), task belum disentuh tetap Belum.
- **R2 Batas waktu per task** 12 menit (install/update besar 4 menit + login AI) → FAILED "macet", run lanjut.
- **R3 Putaran sapu** sekali di akhir: muat ulang task + status, jalankan yang FAILED (bukan Perlu manual) dan task baru yang
  ditambah di web selama run; progres dihitung per task unik.
- **R4 Rating/Update pasang dulu** bila app belum terpasang (opt-in + Install, sama seperti tahap Install), baru rating/update.
- **Di luar cakupan:** AI untuk tombol Play/opt-in (Install 8/8 jalan tanpa AI; dipakai bila uji menunjukkan perlu); lanjut
  otomatis setelah HP restart.

### Revisi owner 29 Nov: penanda pindah ke tab "App gagal"
Owner: "tim saya pengen tau aja mana aja app yang warning" → penanda di Hari ini (strip + kartu) dihapus; tab ke-4 **"App gagal"**
berisi semua app ber-Warning yang masih aktif (status bukan ARCHIVED/DELETED; 30 app per 29 Nov), terbaru dulu, catatan web,
"Terpasang/Belum terpasang", ketuk = Play Store, badge jumlah di tab.

## "Test semua hari ini" — tidak ada app terlewat (owner 29 Nov, opsi rekomendasi)
Celah sekarang: batch tidak maju sendiri (`moveToNextBatch` tak pernah dipanggil → Test lagi = batch 1 lagi); hanya app dicentang;
app gagal dibuka tak diulang; layar boleh mati dan app tetap dicatat "sudah dites"; app web belum terpasang tak terlihat.
- **T-A domain murni:** `ForegroundCheck` (lulus bila app di depan ≥ 50% detik test), `DailyTestPlan` (sisa hari ini, estimasi,
  app web belum terpasang) + test.
- **T-B AutomationManager:** sampel app depan tiap detik → gagal bila < 50% (tidak dicatat "sudah dites"); gagal buka/gagal depan
  diulang sekali di akhir; layar dijaga menyala; sebelum tiap app cek Accessibility + layar tak terkunci → **jeda otomatis dengan
  alasan** (sisa antrian + yang gagal tersimpan, Lanjutkan meneruskan).
- **T-C tab Test:** kartu "123/200 sudah dites hari ini · 77 belum · ±waktu", tombol **"Test semua yang belum (77)"** (tanpa batch,
  tanpa centang), app belum dites di atas; batch manual tetap ada dan kini maju sendiri setelah selesai.
- **T-D app web belum terpasang:** kartu "N app web belum terpasang di HP ini" + **"Pasang semua"** (konfirmasi; opt-in + Play
  Install per app lewat mesin "Jalankan semua", tercatat di Riwayat). **Jangan dijalankan di A71** (HP pribadi owner).

## "MULAI kerja hari ini" — satu tombol untuk semua (owner 29 Nov: lingkaran + cincin, efek ringan, 2 suara)
Urutan: **Hapus → Install baru (+login/daftar AI) → Update → Rating → Test semua yang belum**. Satu tekan, HP jalan sendiri.
- **D1 domain murni `DayProgress`:** bobot waktu (task harian ±90 dtk, test = durasi + 6 dtk), persen total, sisa waktu, status
  tiap tahap (belum/jalan/selesai/ada gagal) + test.
- **D2 mesin:** `TestAllPlanner` (app web terpasang yang belum dites hari ini, dipakai Test tab & orkestrator) +
  `DayRunCoordinator` (jalankan DailyRunManager → setelah COMPLETED/tak ada task, AutomationManager "Test semua"; ikut jeda/stop;
  notifikasi tetap hidup lintas tahap). Suara: **"selesai"** (bunyi + getar) dan **"butuh kamu"** (nada beda + getar, diulang tiap
  2 mnt maks 30 mnt selama dijeda otomatis); jalan normal hening.
- **D3 UI Hari ini:** lingkaran besar "MULAI · kerja hari ini · ± X jam" → cincin progres (persen, tahap + hitungan, sisa waktu;
  ketuk = layar Progres) → kuning saat dijeda otomatis (alasan + Lanjutkan) → hijau "Selesai" + ringkasan. Di bawahnya 5 tahap
  dengan centang. Pita "Colok charger · HP jangan dipakai". Efek ringan: cincin mengisi halus, centang pop, angka berjalan,
  getar + denyut saat selesai.
- **D4 uji:** unit test; alur lengkap di **emulator** (bukan A71 — HP pribadi owner); A71 hanya tampilan diam; rilis v1.7.
- **Di luar:** "Pasang semua" app web yang belum terpasang tidak ikut otomatis (HP tim sudah terpasang; tetap tombol di tab Test).

### Revisi owner 29 Nov malam: tab "Manual" + Pengaturan HP
Kerja harian hanya lewat MULAI. Tab Test → **"Manual"**: cari app → ketuk → sheet "Test app ini · N mnt" / "Buka di Play Store";
baris bertanda ✓ bila sudah dites hari ini. Batch, centang massal, pilih semua, hapus-massal **dihapus** (AppSelectionScreen/VM).
⚙ jadi **"Pengaturan HP"**: izin, durasi test per app (dipakai MULAI & Manual), "Pasang app web yang belum ada (N)", profil daftar.
