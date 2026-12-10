# PhotoRepository

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/report/data/PhotoRepository.kt:215`

## A. Identitas
Repository foto: impor, hash, metadata, watermark turunan, urutan, hapus.

## B. Awam
Menjaga setiap foto tetap milik satu laporan, membuat versi ber-watermark untuk tampilan/PDF, dan tidak mengubah file asli.

## C. Teknis
- Input: URI/bitmap dari kamera atau picker, laporan aktif.
- Proses: validasi hash (SHA-256), simpan file privat, decode sampel, render watermark (`PhotoWatermarkRenderer`), simpan path turunan.
- Output: `PhotoEntity` (Room `photos`), file turunan.
- Config: `ReportPhotoWatermarkConfigV1`, batas `THUMBNAIL_EDGE`, `MAX_WATERMARK_DERIVATIVE_EDGE`.

## D. Referensi
- `PhotoRepository.kt:215` (class), `:869` (thumbnail), `:982` (writeWatermarkDerivative)
- `watermark/PhotoWatermarkRenderer.kt:10`

## E. Error
File hilang/korup → null; hash duplikat → `isDuplicate`; hapus tertunda → `deleteState`.

## F. Terkait
Parent: d04. Sebelum: kamera. Sesudah: LayoutPlanner → PdfExportEngine.
