# DocxImporter + TemplateValidator

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/docx/DocxImporter.kt:13`, `TemplateValidator.kt:114`

## A. Identitas
Pipeline impor DOCX: ZIP/OOXML → token blok → validasi.

## B. Awam
Membaca file Word yang berisi placeholder (`{{JUDUL}}`, `{{FOTO_GRID:2}}`) lalu mengubahnya menjadi template internal. File rusak atau placeholder asing ditolak dengan pesan jelas.

## C. Teknis
- Input: file `.docx` dari SAF.
- Proses: ekstrak ZIP (batas ukuran), parse `document.xml`, kenali tabel/paragraf/placeholder.
- Output: `TemplateDocument` (TokenBlock[]), disimpan via TemplateDocumentStore.
- Keamanan: perlakukan DOCX sebagai input tak tepercaya; batasi ukuran/kompleksitas.

## D. Referensi
- `docx/DocxImporter.kt:13`
- `docx/TemplateValidator.kt:114` (parse), `:4` (TokenBlock)
- `report/DocxTemplateCandidatePreview.kt`

## E. Error
ZIP rusak / bukan DOCX → ditolak; placeholder tak dikenal → daftar error.

## F. Terkait
Parent: d02 → d08. Sesudah: TemplateDocumentStore → laporan.
