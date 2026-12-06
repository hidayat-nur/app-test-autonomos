# Spec Fase 1 — Aturan login, ketahanan, AI hemat

> 6 Des 2026 · Dasar: `tasks/analisa-2026-12.md` §1–3, §6. Keputusan owner 6 Des: (1) login Google pakai akun tester
> di HP, (2) status per task boleh ke Firestore → **Fase 3**, (3) DeepSeek lewat proxy Vercel + kuota per HP,
> (4) teks Indonesia boleh langsung (CLAUDE.md sudah diubah). Status: **DRAFT — menunggu ACC owner.**

## 1. Objective

Tim tester menekan MULAI lalu meninggalkan HP. Sekarang ada tiga masalah:
(a) app tetap **mendaftar akun baru** (email/username) padahal owner tidak mau, dan beberapa app ditandai
"Selesai" padahal tidak dicek; (b) masalah HP/akun (verifikasi usia, memori penuh, Chrome belum login) diulang
di **setiap** app dan diberi warna merah, sedangkan app yang memang tidak mungkin (tidak kompatibel) dicoba lagi tiap putaran;
(c) AI boros, tanpa batas harian, dan API key ada di dalam APK.

**Hasil yang diharapkan:**
1. **Aturan login owner** berlaku penuh:
   - ada kredensial → login (heuristik, lalu AI);
   - tanpa kredensial, app minta akun, ada tombol **"Masuk/Lanjutkan dengan Google"** → masuk pakai akun Google tester;
   - tanpa kredensial, app minta akun, tidak ada Google → **tidak mendaftar**; status `Terpasang · butuh akun` dan lanjut ke app berikutnya;
   - app tidak meminta akun → Selesai.
2. **Tiga jenis hasil gagal** dibedakan:
   - *Gagal, bisa diulang* (internet putus, AI tak terjangkau, unduhan macet) → dicoba sekali lagi di putaran ulang.
   - *Gagal permanen* (HP tidak kompatibel, app tidak ada di Play) → tidak diulang hari itu, alasannya jelas.
   - *Masalah HP/akun* (verifikasi usia, memori < 500 MB, Chrome belum login akun tester) → **run dijeda sekali**
     dengan alasan + alarm (sama seperti layar terkunci). Task-nya tetap "Belum", jadi Lanjutkan bisa meneruskannya.
3. **Tidak ada lagi "Selesai diam-diam"**: app crash/tidak terbuka → gagal (bisa diulang) dengan alasan.
4. **Ketukan acak di tahap Test** tidak pernah mengenai Beli/Bayar/Langganan/Keluar/Hapus akun/Uninstall
   (daftar yang sama dengan pagar AI).
5. **AI hemat & aman:**
   - panggilan DeepSeek lewat **proxy admin-web**; API key hanya di server Vercel;
   - kuota harian per HP (default 300 panggilan ≈ Rp 1.500) + batas total semua HP (default 3.000);
     kuota habis → task ke "Perlu manual: kuota AI hari ini habis";
   - *circuit breaker*: 3 kegagalan AI berturut-turut → AI dimatikan untuk sisa run itu;
   - AI paling banyak **sekali per task per hari** (MULAI ulang tidak memanggil AI lagi untuk task yang sudah dicoba);
   - screenshot hanya dikirim bila layar punya < 3 node interaktif;
   - nama app dikeluarkan dari system prompt agar prefix prompt bisa di-cache.

## 2. Aturan rinci

### 2.1 Login / akun (TEST_APP)
| Kondisi | Hasil | Status di kartu |
|---|---|---|
| Kredensial ada, login berhasil | Done, login DONE | Selesai |
| Kredensial ada, gagal | Perlu manual (seperti sekarang) | Perlu manual |
| Tanpa kredensial, ada login lama buatan AI (`user:pass`) | login dengan itu (seperti sekarang) | — |
| Tanpa kredensial, app tak minta akun (setelah lewati onboarding) | Done | Selesai |
| Tanpa kredensial, minta akun, ada tombol Google | AI masuk via Google → Done + "`<akun>` (Google)" | Selesai |
| Tanpa kredensial, minta akun, tanpa Google | Done + `LoginState.NEEDS_ACCOUNT`, **tanpa memanggil AI** | Terpasang · butuh akun |
| App tidak bisa dibuka / crash | Failed (bisa diulang) | Gagal |

- **Pilihan akun Google:** bila operator mengisi email akun tester di Pengaturan (`RegisterProfile.email`, sudah ada),
  pilih baris yang memuat email itu; jika tidak ada → akun pertama (perilaku sekarang). Tanpa izin baru.
- **Lewati onboarding (tanpa AI):** sebelum memeriksa "minta akun?", tekan tombol Lewati/Skip/Next/Lanjut maksimal 3 kali.
- **Login Google juga boleh untuk task berkredensial** bila layar hanya menawarkan Google (sekarang: menyerah).
- Daftar email/username **dihapus** dari prompt dan profil (nama/username/sandi buatan tidak dipakai lagi untuk daftar).
  Login lama buatan AI tetap dipakai ulang.

### 2.2 Gagal permanen / bisa diulang / masalah HP
- `StepResult.Failed` mendapat `permanent: Boolean` (default `false`). Putaran ulang (`RunSweep`) dan MULAI berikutnya
  di hari yang sama **melewati** task gagal permanen.
- `StepResult` baru: `Blocked(reason)` → `DailyRunManager` menjeda run (seperti preflight), task tetap PENDING.
- Pemetaan:
  | Situasi | Jenis |
  |---|---|
  | Play: "tidak kompatibel / isn't compatible" | permanen |
  | Play: tidak tersedia / not found (+ alasan opt-in bila ada) | permanen |
  | Verifikasi usia | Blocked |
  | Chrome belum login akun tester (opt-in) | Blocked |
  | Memori bebas < 500 MB (cek StatFs sebelum task install/update) | Blocked |
  | Sedang ada telepon (`AudioManager.mode` IN_CALL/IN_COMMUNICATION) | preflight menunggu ±2 mnt, lalu Blocked |
  | Internet putus / AI tak terjangkau saat AI jalan | bisa diulang |
  | Install tidak selesai dalam batas waktu | bisa diulang |
- Satu daftar paket dialog sistem bersama (`permissioncontroller` Google + AOSP, `packageinstaller`) dipakai LoginStep & ScreenAgent.

### 2.3 Proxy AI (admin-web)
- `POST /api/ai/chat` — body = body chat-completions yang sekarang dikirim app (server mengisi `model`, memaksa `max_tokens ≤ 300`).
- Header: `Authorization: Bearer <APP_PROXY_TOKEN>` (rahasia bersama di APK; bocor = hanya bisa memakai kuota, bukan key DeepSeek)
  dan `X-Device-Id: <uuid>` (dibuat sekali per instalasi app, disimpan lokal).
- Kuota: dokumen Firestore `ai_usage/{yyyy-MM-dd WIB}` dengan hitungan per device + total (increment atomik).
  Lewat batas → `429 {"error":"quota"}`. Env: `DEEPSEEK_API_KEY`, `APP_PROXY_TOKEN`, `AI_DAILY_PER_DEVICE=300`, `AI_DAILY_TOTAL=3000`.
- Respons diteruskan apa adanya (usage token tetap ada untuk Riwayat).
- Setelah APK baru dipasang di semua HP: owner **merotasi** key DeepSeek lama (key lama ada di APK lama).

## 3. Di luar cakupan (nanti)
- Status per task ke Firestore/admin web (keputusan 2) → Fase 3.
- AI di tahap Test (buka blokir onboarding/form), daftar "yang perlu kamu" di akhir hari → Fase 3.
- Perubahan tampilan selain label status baru → Fase 2 (dengan `house-ui`).
- Biaya jam sibuk di Riwayat, START_NOT_STICKY, pecah AccessibilityService, kode mati → Fase 4.
- Daftar via nomor HP / OTP — tidak dikerjakan (aturan owner: jangan daftar).

## 4. Tech stack, perintah, struktur
- Android: Kotlin 1.9.20, Compose M3, Hilt, Room 2.6.1. Admin-web: Next.js 15 App Router, TypeScript, Firebase client SDK.
- Perintah:
  ```
  ./gradlew testDebugUnitTest          # unit test Android (185 hijau sebelum mulai)
  ./gradlew lintDebug                  # 0 error
  ./gradlew assembleDebug
  cd admin-web && npm test && npm run lint && npm run build
  ```
- Lokasi: logika murni di `domain/` (+ test di `app/src/test/.../domain/`), langkah pipeline di `service/daily/steps/`,
  agen di `service/agent/` + `domain/agent/`, proxy di `admin-web/app/api/ai/chat/route.ts` + `admin-web/lib/ai-proxy.ts`.

## 5. Gaya kode
Ikuti gaya yang ada: keputusan sebagai fungsi murni di `domain/` yang dites, langkah tipis yang memanggilnya.
```kotlin
/** Play page text → what the install step should do. Pure, so every phrasing is unit-tested. */
object PlayPageVerdict {
    fun of(nodes: List<NodeSnapshot>): Verdict = when {
        ButtonText.anyVisible(nodes, INCOMPATIBLE, contains = true) -> Verdict.Incompatible
        ...
    }
}
```
Alasan untuk operator: bahasa Indonesia, pendek, tanpa emoji. Teks UI Indonesia boleh langsung (keputusan 4).

## 6. Strategi test
- Unit test untuk setiap aturan baru: pemetaan login/akun (tabel 2.1), `PlayPageVerdict`, `RunSweep` melewati permanen,
  `TaskStatusDerivation` untuk `NEEDS_ACCOUNT`, daftar terlarang ketukan acak, kebijakan screenshot, circuit breaker,
  "AI sekali per task per hari", hitung kuota proxy (`node --test` di admin-web).
- Build + lint hijau tiap commit.
- **Cek perangkat** (akhir fase): AVD baru tanpa PIN untuk alur dasar (1–2 app); run penuh di **HP tim**, bukan A71.
  Yang dicek: satu app tanpa akun, satu app dengan Google, satu app butuh akun tanpa Google, satu app berkredensial,
  satu jeda "memori penuh" (simulasi), proxy menolak setelah kuota uji kecil.

## 7. Batasan
- **Selalu:** pagar AI tetap aktif; sandi tidak pernah ke prompt/log; satu commit per task; test dulu untuk logika murni.
- **Tanya dulu:** izin Android baru; menambah dependency; mengubah skema Room di luar kolom/enum yang disebut di sini;
  angka kuota berbeda dari default.
- **Jangan:** mendaftar akun email/username/nomor; menjalankan "Jalankan semua"/"Test semua" penuh di A71;
  menaruh API key DeepSeek di APK baru; mengubah tampilan di luar label status.

## 8. Kriteria selesai
- [ ] Semua baris tabel 2.1 dan 2.2 punya unit test hijau.
- [ ] Prompt REGISTER tidak lagi memuat jalur email/username; profil tidak lagi menawarkan peran daftar.
- [ ] `grep DEEPSEEK_API_KEY app/` kosong; app memanggil `/api/ai/chat`; proxy membalas 401 tanpa token, 429 saat kuota habis.
- [ ] MULAI kedua di hari yang sama: 0 panggilan AI untuk task yang sudah dicoba AI (cek Riwayat).
- [ ] Ketukan acak Test memakai daftar terlarang (unit test + log di HP).
- [ ] Cek perangkat di HP tim/AVD sesuai §6, temuan dicatat.
- [ ] `testDebugUnitTest`, `lintDebug` (0 error), `npm test`, `npm run build` hijau.

## 9. Pertanyaan terbuka (default dipakai bila tidak dijawab)
1. Kuota: 300 panggilan/HP/hari (≈ Rp 1.500) & 3.000 total — **default ini**.
2. Batas memori bebas: 500 MB — **default ini**.
