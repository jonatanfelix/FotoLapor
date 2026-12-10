# Keputusan Tertunda: pairId untuk RF-AC (perlu approval)

Status: **RESOLVED — owner memilih opsi B (explicit persistent pairId).** Implementasi dan bukti ada di milestone 32–33.

## Mengapa perlu keputusan

Brief RF-AC meminta pasangan sebelum/sesudah dikelompokkan per unit/`pairId`. Implementasi saat ini memasangkan foto berdasarkan **urutan kategori** (BEFORE ke-n ↔ AFTER ke-n). Tanpa `pairId`, menyisipkan/menghapus foto dapat menggeser pasangan.

## Opsi

| Opsi | Perubahan | Risiko | Manfaat |
|---|---|---|---|
| A. Terima urutan (status quo) | 0 | Pasangan bergeser saat urutan berubah | Nol risiko data, sudah terverifikasi PDF |
| B. `pairId` di foto + editor | Migrasi Room aditif (kolom nullable), UI penugasan di detail foto, planner grouping | Migrasi menyentuh DB pengguna; UI baru; butuh backup/rollback + tes migrasi | Pasangan stabil per unit |
| C. `pairId` lewat kategori kustom | Tanpa kolom baru, tapi butuh UI kategori bebas + konvensi penamaan | Semantik kategori tercampur; rawan salah pakai | Tanpa migrasi |

## Syarat jika opsi B disetujui

1. Backup DB + verifikasi restore sebelum perubahan (aturan produksi).
2. Migrasi aditif nullable (tanpa destruksi), diuji pada DB versi lama.
3. UI penugasan pasangan + validasi (satu BEFORE & satu AFTER per pairId).
4. Tes: laporan lama tetap terbuka; pasangan multi-unit; pagination.
5. Rollback plan: migrasi tidak menghapus kolom/data.

## Bukti saat ini

- Multi-pair berbasis urutan: unit test + PDF (`evidence/ac-multi-pair/`).
- Tanpa pairId, pengelompokan tetap deterministik selama urutan tidak berubah.

Rekomendasi engineer: **A untuk MVP**, B hanya jika pengguna melaporkan pasangan bergeser pada alur nyata.
