# TemplateDocumentStore

**Status:** CONFIRMED — `app/src/main/java/com/fotolapor/poc/template/TemplateDocumentStore.kt:140`

## A. Identitas
Penyimpanan template kustom (schema 11+) beserta revisi.

## B. Awam
Menyimpan template buatan pengguna (kanvas bebas / DOCX) agar bisa dipakai ulang di laporan lain, dengan batas 3 slot pada versi gratis.

## C. Teknis
- Input: `TemplateDocument` dari `CustomTemplateDocumentFactory` atau impor DOCX.
- Output: `StoredTemplate` (id, nama, schemaVersion, contentRevision, sha256) + file JSON.
- Config: direktori `templates`, batas slot diterapkan di UI.

## D. Referensi
- `TemplateDocumentStore.kt:140` (save), `:58` (StoredTemplate)
- `template/CustomTemplateDocumentFactory.kt:84`

## E. Error
`TemplateStoreException` untuk nama/isi tidak valid; revisi gagal → template lama dipertahankan.

## F. Terkait
Parent: d02. Child: d08 (impor DOCX).
