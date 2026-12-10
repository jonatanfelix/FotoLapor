# LayoutPlanner

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/layout/LayoutPlan.kt:116`

## A. Identitas
Mesin tata letak: template → halaman absolut (`LayoutPlan`).

## B. Awam
Mengubah isi template (judul, tabel, grid foto, kanvas bebas) menjadi halaman PDF yang rapi, termasuk paginasi dan footer.

## C. Teknis
- Input: `TemplateDocument` + daftar `LayoutPhoto`.
- Output: `LayoutPlan.pages` berisi `LayoutElement` (Text, Photo, Table, Image, Canvas).
- Aturan: margin, footer area, pagination, caption foto, `FitMode.COVER` untuk kanvas.
- Config: `DocumentDesignTokens`, `DocumentFooter`.

## D. Referensi
- `layout/LayoutPlan.kt:116`
- `layout/DocumentFooter.kt`, `layout/DocumentDesignTokens.kt`

## E. Error
Foto hilang → elemen dilewati/peringatan; teks melebihi halaman → peringatan QC.

## F. Terkait
Parent: d04. Sesudah: PdfExportEngine.
