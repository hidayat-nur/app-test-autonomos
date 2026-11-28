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
