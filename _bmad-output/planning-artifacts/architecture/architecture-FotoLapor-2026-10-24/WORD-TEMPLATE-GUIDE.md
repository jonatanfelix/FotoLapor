# Panduan Membuat Template Word FotoLapor

**Status:** panduan draft untuk subset DOCX yang direncanakan; belum diuji melalui import Android.  
**Contoh editable:** [`examples/FotoLapor-Contoh-Template.docx`](examples/FotoLapor-Contoh-Template.docx)  
**Spesifikasi:** [DOCX Compatibility](DOCX-COMPATIBILITY.md).

## Mulai dari Contoh

Buka file contoh di Microsoft Word atau editor DOCX yang kompatibel, lalu ubah judul, teks, tabel metadata, logo, dan placeholder. Simpan sebagai **Word Document (`.docx`)**. Jangan simpan sebagai `.doc`, `.docm`, PDF, atau format cloud/link-only.

Contoh ini adalah fixture penulisan, bukan jaminan bahwa semua fitur Word akan dipertahankan atau bahwa importer Android telah lulus.

## Placeholder yang Didukung (Rancangan)

Tulis persis, termasuk kurung kurawal ganda dan huruf kapital:

- `{{JUDUL}}` — judul pekerjaan/laporan.
- `{{TANGGAL}}` — tanggal laporan.
- `{{PETUGAS}}` — nama petugas.
- `{{LOKASI}}` — lokasi jika pengguna mengisinya dan akses tersedia.
- `{{CATATAN}}` — catatan laporan.
- `{{FOTO_LIST}}` — kumpulan foto dari kategori yang dipilih.
- `{{FOTO_GRID:2}}` — kumpulan foto grid dua kolom; rancangan v1 membatasi 1–4 kolom.
- `{{FOTO_SEBELUM}}` / `{{FOTO_SESUDAH}}` — slot yang dipetakan pengguna ke kategori before/after.

Token placeholder adalah sintaks FotoLapor, bukan fitur bawaan Word. Saat impor, pengguna memetakan token foto ke kategori. Foto yang kosong atau belum terpetakan akan menjadi peringatan preview.

## Privasi Lokasi

`{{LOKASI}}` adalah nilai lokasi laporan yang dipilih/diisi pengguna; jangan menganggapnya otomatis berasal dari GPS. Pengambilan GPS perangkat dan pembacaan GPS EXIF merupakan pilihan terpisah yang default-nya nonaktif. Watermark GPS juga pilihan terpisah dan nonaktif secara default. Foto asli tetap menyimpan byte sumbernya; turunan yang diproses menghapus EXIF GPS secara default. Tinjau pengaturan privasi laporan sebelum membuat preview.

## Aturan Tata Letak untuk Draft Subset

1. Gunakan satu section, satu orientasi halaman, ukuran A4 atau Letter. POC awal memakai A4 portrait.
2. Gunakan paragraf biasa dan tabel sederhana dengan baris/sel biasa. Hindari tabel bertingkat, merge cell, vertical text, dan elemen yang menuntut layout Word penuh.
3. Tempatkan setiap placeholder dalam paragraf atau satu sel tabel, sebaiknya dalam satu run teks dengan format konsisten. Jangan memecah satu token dengan line break, hyperlink, field, atau format berbeda.
4. Gunakan header sederhana. Logo harus gambar PNG/JPEG **inline** yang tersimpan di file; jangan gunakan gambar URL, linked image, floating anchor, SmartArt, atau text box.
5. Jangan membuat footer Word. FotoLapor akan menambahkan footer tetap **Generated with FotoLapor** pada setiap halaman hasil PDF; konten footer Word non-kosong belum termasuk subset.
6. Hindari font custom, chart, equation, OLE/embedded file, tracked changes, comments, footnotes, page-number fields, text boxes, bentuk mengambang, macro, dan external links.
7. Pakai nama kategori foto yang jelas dan siapkan preview dengan foto sebelum menyimpan template.
8. Jika importer menampilkan unknown placeholder/unsupported feature, perbaiki file Word atau gunakan template bawaan. Jangan mengandalkan konten yang ditolak untuk tetap tampil.

## Alur Impor yang Diharapkan

Pilih DOCX melalui Android SAF → validasi package dan placeholder → tinjau token/fitur yang didukung → petakan kategori foto → periksa preview → simpan sebagai template internal. Template hasil impor akan tersimpan sebagai model FotoLapor berversi dan dapat digunakan ulang; berkas DOCX asli tidak diubah.

## Batas dan Keamanan

Dokumen Word diperlakukan sebagai file ZIP/XML tidak tepercaya. File yang terlalu besar, memiliki part yang melampaui batas, relationship eksternal, ZIP path traversal, XML berbahaya, package rusak, atau objek Word di luar subset akan ditolak dengan alasan. Limitasi teknis bukan kegagalan diam-diam; aplikasi tidak boleh menghilangkan elemen yang tidak didukung tanpa pemberitahuan.

**Gate status:** panduan ini belum dibuktikan pada emulator karena JDK, Android SDK, Gradle, ADB, dan emulator belum tersedia pada workstation yang diaudit. Fixture DOCX dapat diedit, tetapi import/PDF belum PASS.