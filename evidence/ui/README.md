# Bukti UI Builder Template (emulator API 36, aplikasi nyata)

Semua berkas adalah `adb exec-out screencap` dari `com.fotolapor.poc` (bukan mockup), diambil 2026-11-18.

| Berkas | Layar | Fakta yang dibuktikan |
|---|---|---|
| `template-start.png` | Pilih cara membuat template | Dua jalur: "Mulai dengan cara mudah" dan "Mulai dari kosong" |
| `quick-builder-step1.png` | Langkah 1/4 Identitas | Nama + judul dokumen + info perusahaan opsional |
| `quick-builder-step2.png` | Langkah 2/4 Informasi | Toggle Tanggal/Petugas/Lokasi + field tambahan, tombol Sebelumnya/Lanjut |
| `quick-builder-step3.png` | Langkah 3/4 Foto | Kelompok foto + checklist pemeriksaan dapat ditambah |
| `quick-builder-step4.png` | Langkah 4/4 Preview | Pratinjau langsung data contoh, A4 potret, tombol Simpan |
| `quick-builder-saved.png` | Template kustom | Tersimpan 1/3, "Inspeksi Gudang" schema 10 revisi 1, aksi Preview/Gunakan/Edit/Hapus |
| `template-preview.png` | Preview template impor | 20 foto contoh portrait/landscape ditempatkan |
| `template-saved.png` | Impor DOCX | Placeholder terdeteksi + pemetaan kategori; simpan dinonaktifkan sampai semua placeholder berkategori (defect UX ditemukan, lihat bawah) |
| `advanced-builder.png` | Edit Template | Preview halaman + daftar blok + Tambah Blok/Coba isi/Simpan revisi |
| `block-palette.png` | Palet blok | Judul, Info Petugas, Tanggal, Lokasi, Photo Grid, Before/After, Catatan, Checklist, Tanda Tangan, Logo, Teks |
| `block-added.png` | Edit setelah tambah blok | Preview menampilkan grid foto + footer |
| `template-library-top-create.png` | Daftar template terisi | Tombol "Buat template baru" tampil di atas daftar tanpa menggulir |

## Alur yang dijalankan

1. Lewati onboarding → Template → Template Saya.
2. Impor `FotoLapor-Contoh-Template.docx` lewat SAF, placeholder terdeteksi, simpan sampai muncul daftar 1/3.
3. Hapus template uji (data emulator, bukan data pengguna) → "Buat template" → quick builder 4 langkah → simpan "Inspeksi Gudang".
4. Edit → Tambah Blok → palet blok → kembali dengan preview berisi grid foto.

## Defect UX ditemukan dan diperbaiki

- **Tombol Simpan impor DOCX nonaktif tanpa penjelasan ringkas di dekat tombol**: pesan error kategori muncul jauh di atas tombol; pengguna harus menggulir balik. Status: **VERIFIED_IN_SCOPE** — ringkasan `saveBlocker` kini tampil tepat di atas tombol (`docx-save-blocker.png`), dengan teks penyebab: kategori placeholder belum dipilih. Tes `DocxTemplateMappingScreenInstrumentedTest` OK (1 test).
- **Tombol "Buat template" pada daftar yang sudah berisi tidak terlihat tanpa menggulir.** Status: **VERIFIED_IN_SCOPE** — CTA dipindah ke atas daftar (`template-library-top-create.png`), testTag tetap `create-custom-template`, tombol duplikat di bawah dihapus. `CanvasTemplateUiTest` OK (1 test).

## Bukti field AC (2026-11-18)

| Berkas | Layar | Fakta |
|---|---|---|
| `ac-create-form.png` | Form pembuatan laporan AC | Judul/Tanggal/Petugas + pesan proyek diperlukan |
| `ac-report-detail.png` | Detail laporan AC | "Informasi tambahan" tampil |
| `ac-field-editor.png` | Editor field | Tiga field required: Keluhan & diagnosis, Tindakan teknisi, Uji fungsi & hasil |
| `ac-fields-saved.png` | Setelah input adb | Teks teracak akibat IME/adb — bukan bukti persistensi |
