# Plan: Rombak UI "Mode Malam" → v1.13.0

Spec: `tasks/spec-rombak-malam.md` (D1 gelap saja · D2 tanpa upgrade Kotlin/Compose · D3 rilis langsung v1.13.0).
Arsip sebelumnya: `archive-2026-12-{spec,plan,todo}-langkah0.md`.

## Keputusan arsitektur
- **Satu set token** (`NightTokens`). Light dihapus dari jalur pakai, `AppAutomationTheme` selalu gelap. Struktur
  `AppTokens` tetap supaya semua layar lama langsung ikut gelap tanpa diubah satu per satu.
- **Data tampilan dari `DayRingModel`** (sudah murni dan teruji). Hanya ditambah field yang dibutuhkan angka besar
  (nama tahap, pembilang/penyebut, nama app, sisa waktu, fraksi per tahap). Service/pipeline tidak disentuh.
- **Komponen khas di `components/night/`**: `StartOrb`, `BigCount`, `StageSegments`, `SummaryRows`. Animasi hanya
  memakai API Compose BOM 2023.10 (`animateFloatAsState`, `AnimatedContent`, `spring`). Semua animasi dimatikan
  bila "kurangi animasi" aktif.
- `DayRing.kt` lama diganti `NightDay.kt`, lalu dihapus setelah tidak dipakai.

## Urutan & dependensi
```
T1 fondasi (token+tema+font) ──┬─ T3 komponen khas ─┐
T2 DayRingModel field+test  ───┴────────────────────┴─ T4 Hari ini ─ T5 verifikasi ─▶ CHECKPOINT 1 (owner, HP)
   ─ T6 nav+chrome ─ T7 Progres ─ T8 Manual+App gagal ─ T9 Riwayat+Pengaturan+dialog/sheet
   ─ T10 uji tukar buta ─▶ CHECKPOINT 2 (owner) ─ T11 review + v1.13.0 + registri
```

## Risiko
| Risiko | Dampak | Mitigasi |
|---|---|---|
| Menekan MULAI di emulator (task asli tim) | Sedang | Tanpa key event/tap buta; keadaan BERJALAN dibuat lewat wifi mati / `DEBUG_RUN_TASK` |
| Angka 88sp + font 1.3 meluber di 360dp | Sedang | `BigCount` mengecil otomatis bila lebar tak cukup; screenshot 360dp × 1.3 wajib |
| Kuning "sekarang" tertukar dengan kuning "perlu manual" | Sedang | warn → oranye `#FF9F43`; peta makna warna di spec §4 |
| Layar lain jadi aneh setelah dipaksa gelap | Rendah | semua layar sudah punya token gelap; dicek di screenshot T1 |
| Animasi patah-patah di HP murah | Sedang | animasi hanya `graphicsLayer`/alpha/offset, tanpa blur; owner menilai di HP tim saat CP1 |
