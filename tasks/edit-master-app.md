# Spec: Edit Master App (admin-web)

## Objective
Admin bisa mengoreksi data master app langsung dari list Master Apps (`admin-web/app/page.tsx`)
tanpa Re-Publish (Re-Publish membuat task TEST_APP baru dan mereset jadwal rate/hapus).

Field yang bisa diedit: **App Name, Package Name, Client Name, Credentials**.

Jika identitas app berubah, **semua** `daily_tasks` dengan `packageName` lama ikut diupdate
supaya app Android membuka package yang benar dan "Wipe Master" (cascade by packageName) tetap
menemukan task-tasknya.

## Keputusan
- Sinkron ke task: `appName`, `packageName`, `playStoreUrl`, `acceptUrl`, `credentials`.
  Credentials ikut disinkron karena Publish juga menyalin credentials ke task (commit effd297).
- Task disinkron hanya untuk field yang benar-benar berubah; Client Name tidak ada di task.
- URL dihitung ulang dari package dengan format yang sama seperti Publish.
- Master tanpa package lama (DRAFT) → tidak ada task yang disentuh.
- Package baru sudah dipakai master lain (selain DELETED) → ditolak, agar task dua master tidak tercampur.
- Status, tanggal publish, rateDate, deleteDate **tidak** berubah.
- Credentials dikosongkan → disimpan sebagai string kosong (bisa menghapus credentials).

## Commands
- Lint: `npm run lint` (di `admin-web/`)
- Build/typecheck: `npm run build`
- Dev: `npm run dev`

## Testing Strategy
admin-web belum punya test runner; verifikasi lewat `npm run build` (typecheck) + lint,
plus cek manual di browser: edit nama → list berubah; edit package → task di /schedule ikut berubah.

## Boundaries
- Always: pakai helper di `lib/firestore.ts`, Modular SDK, gaya modal yang sama dengan modal lain.
- Ask first: menambah dependency / test framework, mengubah skema Firestore.
- Never: mengubah status/jadwal master saat edit, membuat task baru.

## Success Criteria
1. Tiap baris punya tombol "✏️ Edit" di kolom Master Actions.
2. Modal edit terisi data sekarang; App Name/Package wajib jika app sudah pernah punya package.
3. Simpan → master terupdate (`updatedAt` baru), list & search memakai data baru.
4. Package/app name/credentials berubah → semua task dengan package lama ikut terupdate.
5. Package bentrok dengan master lain → error, tidak ada yang tersimpan.
6. `npm run build` dan `npm run lint` lolos (tanpa error baru).

# Plan

- [x] Task 1: Helper `updateMasterAppIdentity` di `lib/firestore.ts`
  - Acceptance: cek bentrok package, update master, batch-update task dengan package lama (writeBatch, chunk ≤ 500).
  - Verify: `npm run build`
  - Files: `admin-web/lib/firestore.ts`
- [x] Task 2: Tombol + modal Edit di list Master Apps
  - Acceptance: Success Criteria 1–5 lewat UI.
  - Verify: `npm run build`, `npm run lint`, cek manual
  - Files: `admin-web/app/page.tsx`
