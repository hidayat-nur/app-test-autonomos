# Spec visual — BorderTech Automation v2 (Android, Kotlin/Compose)

> Pasangan `SPEC.md` §F5. Standar: `house-ui` §2c + `references/mobile-app.md`. Ini **hipotesis**: dicek di
> CHECKPOINT 1 (token + font + 1 layar) dan CHECKPOINT 2 (alur utama di HP) bersama owner.

## 1. Subjek & dunia produk
App ini **alat kerja operator**, dipakai di banyak HP tester, cepat, berulang, sering di ruangan redup
(dark). Dunianya: **papan kerja operator / jalur stasiun** — task bergerak melewati stasiun (Hapus →
Install → Update → Rating), tiap item punya lampu status. Yang penting: status terbaca dari jauh, satu
tombol besar, angka jelas.

Tidak ada referensi Pinterest (alat internal; owner tidak memberi referensi). Ciri yang diadopsi dari
dunia subjek:
| Ciri dunia | Terjemahan di app |
|---|---|
| Rel stasiun (jalur produksi) | `StageRail`: rail vertikal 3dp di kiri daftar, titik stasiun per tahap, titik aktif berdenyut halus (dimatikan bila animasi dikurangi) |
| Lampu status (merah/kuning/hijau) | Strip 4dp di tepi kiri kartu + chip solid; merah = gagal, kuning = perlu manual, hijau = selesai, netral = belum |
| Tombol tekan besar (push button mesin) | `RunButton`: tinggi 64dp, lebar penuh, warna aksen, teks + angka tersisa, bayangan ber-rona |
| Papan angka operator | Ringkasan hari: tiga angka tabular besar (Selesai · Gagal · Tersisa) |

## 2. Identitas (D6) — 3 arah, rekomendasi A

| | A — "Papan Operator" (rekomendasi) | B — "Lampu Gudang" | C — "Kertas Checklist" |
|---|---|---|---|
| Brand | Marine `#17386B` (biru laut gelap) | Grafit hangat `#2B2A26` | Hijau zaitun `#3F5A36` |
| Aksen CTA | Amber `#F5C400` (kuning sinyal, fg gelap) | Oranye hazard `#FF7A1A` | Hitam tinta (CTA = brand) |
| Netral | Rona biru dingin (chroma ~0.015) | Rona hangat kuning | Rona hijau |
| Status | Merah `#C62828`, Kuning `#B7791F`, Hijau `#2E7D32` + versi lembut | sama | sama |
| Font | **IBM Plex Sans** (teknis, tabular, legible kecil) | Space Grotesk | Fraunces + Plex |
| Signature | Rail stasiun + strip status | Lampu bulat besar per kartu | Kotak centang besar |
| Beda dari registri | BorderPay = tinta malam + teal; GoPlayTester = teal + oranye. Marine biru (hue ~215) + amber kuning ≠ keduanya; Plex belum dipakai project lain | Oranye hazard terlalu dekat CTA GoPlayTester | Fraunces serif terasa bukan alat kerja |

Dipakai: **A**. Light **dan** dark, ikut sistem (tester sering mode gelap). **Dynamic color (Material You)
dimatikan** — wajah brand harus konsisten di semua HP (house-ui melarang `fromSeed`/dynamic sebagai wajah).

### Token (hex hanya di `Tokens.kt`, kontras dicatat di komentar)
Light: background `#F4F6FA` · surface `#FFFFFF` · surfaceAlt `#E9EDF4` · ink `#0F1B2D` (on-surface) ·
muted `#5B6778` · border `#C9D2E0` · brand `#17386B` / on `#FFFFFF` · brandSoft `#DCE6F7` ·
cta `#F5C400` / on `#1A1500` · ctaHover `#E0B300` · danger `#C62828` / soft `#FBE3E1` / onSoft `#5F1212` ·
warn `#B7791F` / soft `#FFF1D6` / onSoft `#4A2E00` · ok `#2E7D32` / soft `#DFF2E1` / onSoft `#0E3B12`.
Dark: background `#0C1320` · surface `#131C2B` · surfaceAlt `#1A2535` · ink `#E8EDF5` · muted `#9AA7B8` ·
border `#2A3749` · brand `#9DB8EA` / on `#0B1A33` · brandSoft `#1F3557` · cta `#F5C400` / on `#1A1500` ·
danger `#FF8A80` / soft `#4A1F1C` · warn `#F2C14E` / soft `#4A3610` · ok `#8BD48F` / soft `#1E3B22`.
Semua pasangan teks/latar ≥ 4.5:1 (dihitung dengan `scripts/contrast.mjs` saat T-UI1, hasil ditulis di komentar).

### Tipografi
IBM Plex Sans (Regular/Medium/SemiBold) dibundel di `res/font/`. Judul tracking −0.02em, leading rapat.
Angka selalu `FontFeature tnum`. Skala: display 36 · headline 28 · title 20/16 · body 16/14 · label 12.
Tidak ada teks < 12sp.

### Bentuk
Radius: kontrol 10dp, kartu 16dp, sheet 24dp atas. Tombol: tinggi 48dp (RunButton 64dp), sudut 12dp,
bukan pil (membedakan dari GoPlayTester/BorderPay). Bayangan ber-rona marine, lembut.

## 3. Layar & 4 state
| Layar | Loading | Kosong | Error | Offline |
|---|---|---|---|---|
| Hari ini | skeleton 3 kartu + tombol redup | ilustrasi rail kosong + "Tidak ada task <tgl>" + tombol ganti tanggal | "Gagal memuat task" + Coba lagi | banner kuning "Offline — data terakhir", tombol jalankan tetap aktif (task cache) |
| Jalankan | — (langsung state) | "Tidak ada yang berjalan" + kembali | kartu error merah + alasan | — |
| Test | spinner → skeleton daftar app | "Tidak ada app" | — | — |
| Riwayat | skeleton | "Belum ada riwayat" | — | — |

## 4. Aturan anti-AI-look (dari house-ui)
Tanpa gradient, tanpa blob, tanpa emoji di heading, tidak semua rata tengah, tidak pucat (border tegas,
chip solid), satu font, hex hanya di tokens, komponen satu bingkai + satu permukaan + satu ikon utama,
konfirmasi hanya untuk Stop saat pipeline berjalan.

## 5. Definition of Done (visual)
- `grep "Color(0x"` di luar `theme/Tokens.kt` = 0; `grep "fontSize ="` di `screens/` = 0.
- Screenshot HP/emulator (360dp kecil + 411dp) light & dark semua layar, **dilihat sendiri**, dilampirkan ke owner.
- Sentuh ≥ 48dp (cek Compose `minimumInteractiveComponentSize`), teks ≥ 12sp, textScale 1.3 tanpa terpotong.
- Checkpoint 1 (token+font+Hari ini) dan 2 (alur jalankan) di-ACC owner; lalu entri ditambahkan ke
  `house-ui/references/identity-registry.md`.
