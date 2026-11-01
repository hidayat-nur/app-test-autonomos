# Spec: Redesign Invoice PDF (admin-web)

## Objective
Invoice bagi hasil yang dibuat dari `/earnings` (tombol "Generate Invoice PDF") diganti tampilannya
mengikuti inspirasi Pinterest pin 1109785533245521143: invoice putih bersih ala dokumen desainer.
Kalau isinya lebih dari 1 halaman, halaman berikutnya harus tetap rapi (header lanjutan, header tabel
diulang, blok penutup tidak terbelah, nomor halaman).

Data & perhitungan **tidak berubah** (gross, biaya operasional, net, share = floor(net/3)).

## Ciri referensi → terjemahan
| Referensi | Di invoice ini |
|---|---|
| Kertas putih lega, tanpa blok header gelap | Header gelap slate dihapus; kertas putih, margin 20mm |
| Logo + "Brand Name." kiri atas | Wordmark tipografis "Border Tech / Indonesia." (titik aksen); **tanpa logo karangan** |
| "INVOICE" besar kanan + tanggal | "INVOICE" 30pt bold + tanggal terbit |
| Alamat kiri, "To :" kanan | "Diterbitkan oleh" PT Border Tech Indonesia kiri, "Kepada :" nama + panggilan kanan |
| Invoice Number (warna aksen) + Total Due besar | Nomor invoice aksen + periode kiri; "Total Diterima :" besar kanan |
| Tabel diapit 2 garis aksen, header teks aksen kapital, baris tanpa garis | Sama: No · Keterangan (+ sub-teks abu) · Jumlah |
| Ringkasan rata kanan (Subtotal, Tax, Discount, Total Due) | Pendapatan Kotor · Biaya Operasional · Pendapatan Bersih · Bagi Hasil 1/3 · **TOTAL DITERIMA** |
| Pita berwarna lembut di dasar (Payment Method / Terms) | Pita mint di dasar halaman terakhir: "Dasar Perhitungan" + "Catatan" |
| — (tidak ada) | Tanda tangan 3 kolom tetap ada (fungsi nyata), gaya garis tipis tanpa kotak |

## Identitas
- **Aksen: hijau tua `#0F7A4F`** (bukan merah referensi — merah di dokumen keuangan terbaca "minus";
  hijau melanjutkan invoice lama). Kontras di putih ≈ 5.6:1.
- Tinta `#16211C` (netral ber-rona hijau), abu `#5F6B65` (≈5.5:1), garis halus `#DCE3DF`,
  pita `#EAF4EE`. Merah `#B4372B` hanya untuk angka biaya (minus).
- Font **Montserrat** 400/600/700 (OFL, statis TTF di `public/fonts/`, di-embed ke PDF);
  fallback Helvetica bila gagal dimuat.

## Pagination
- Halaman 1: header penuh. Halaman lanjutan: header ringkas (wordmark kecil + "INVOICE · nomor"),
  garis, lalu header tabel diulang.
- Baris tabel tidak pernah terbelah.
- Blok penutup (ringkasan + tanda tangan) selalu utuh; pita bawah hanya di halaman terakhir.
- Setiap halaman: kaki kecil "nomor invoice · Halaman x / n".

## Struktur kode
- `admin-web/lib/invoice-pdf.ts`: `buildInvoicePdf(jsPDF, data, fonts?)` → doc (murni, bisa dipanggil
  dari Node untuk preview), `generateInvoiceNumber`, `loadInvoiceFonts()` (fetch dari `/fonts`).
- `page.tsx` hanya memanggil + `doc.save()`.

## Di luar cakupan
Logo perusahaan baru, perubahan rumus bagi hasil, perubahan UI halaman /earnings.

## Definition of Done
- `npm run lint` + `npm run build` hijau.
- Preview PNG dirender dan dilihat sendiri: kasus 1 halaman (3 biaya) dan 2+ halaman (30 biaya),
  plus nama penerima panjang (terpotong rapi).

# Plan
1. Ekstrak generator ke `lib/invoice-pdf.ts` dengan desain baru + font (commit).
2. Sambungkan `page.tsx` ke modul baru, hapus kode lama (commit).
3. Script preview Node (scratchpad) → PNG 1 & 2 halaman → kritik → iterasi.
4. Review 5 sumbu.
