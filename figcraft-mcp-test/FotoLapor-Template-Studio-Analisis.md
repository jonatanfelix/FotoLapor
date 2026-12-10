# FotoLapor Template Studio — keputusan desain dan skenario uji

**Status:** usulan UX untuk review, bukan kemampuan Android baru. Riset 9Router MCP (search + fetch, Exa), 18 November 2026. Sumber lokal: [Archify Kanvas](../system-explorer/.archify/canvas.workflow.json), [bukti kanvas](../docs/v3/CANVAS_EVIDENCE.md), [kontrak builder](../docs/v3/BUILDER_INTERACTION_SPEC.md), [arsitektur hybrid](../docs/v3/FREEFORM_TEMPLATE_ARCHITECTURE.md), [kontrak visual](../docs/UI_DESIGN_CONTRACT.md).

## Keputusan yang diuji

Bisakah pembuat template pemula memulai dari desain siap pakai, mengganti ciri visual dan menentukan foto yang masuk otomatis, tanpa mempelajari editor kanvas? Bisakah pengguna yang butuh layout unik keluar dari preset tanpa kehilangan draft? Baseline: Archify menunjukkan `Galeri → Edit → Sheet blok → Tambah Kanvas → Editor`; bukti lokal menunjukkan drag, resize, nudge, kelompok foto, urutan lapisan, QC, penyimpanan, dan contoh PDF. Yang belum diketahui: waktu penyelesaian task, tingkat salah paham, dan preferensi desain pengguna. Screenshot dan tes kanvas membuktikan fungsi sistem pada fixture, bukan kemudahan pemakaian.

## Riset dan penerapan

| Sumber primer (fetch 9Router) | Yang terbukti dari sumber | Keputusan FotoLapor |
|---|---|---|
| [Canva — Design Photo Grids](https://www.canva.com/features/design-grid/) | Foto masuk grid, dapat dicrop dan digeser; bingkai juga bisa diisi warna; elemen bisa dilapis. Ini dokumentasi vendor, bukan hasil uji pengguna FotoLapor. | Mulai dari tiga desain yang benar-benar berbeda strukturnya. Properti foto berbahasa pekerjaan: “Ambil foto dari kelompok Sebelum”, bukan nama teknis binding. |
| [Figma — Auto Layout](https://help.figma.com/hc/en-us/articles/360040451373-Guide-to-auto-layout-in-Figma) | Spasi, padding, arah dan grid dapat merespons perubahan isi tanpa menggeser semuanya manual. | Pisahkan area bebas (judul/sampul/frame yang DIATUR manual) dari grid dokumentasi berulang yang PAKAI alur otomatis. Pembagian ini usulan; bukan klaim flow anchor umum sudah didukung. |
| [Google — Touch target size](https://support.google.com/accessibility/android/answer/7101858?hl=en) | Target dapat lebih besar dari ikon; rekomendasi 48×48 dp dan jarak antartarget. | Mode Tata menggunakan dock dan sheet dengan target penuh; handle kecil punya alternatif pilih dari daftar, nudge, dan ukuran di panel. Uji TalkBack & font scale tetap wajib. |
| [Mitti / SafetyCulture — Report layouts](https://help.safetyculture.com/en-US/003189/) | Empat struktur laporan dengan tingkat detail berbeda; pengaturan gaya dan isi dipisah; pengeditan tersedia di ponsel. | Jangan mencampur gaya dokumen dengan data pekerjaan. Tampilkan akibat pemilihan layout dari thumbnail nyata, bukan daftar nama tema. |

9Router juga menemukan referensi InDesign Data Merge dan Preflight, tetapi ekstraksinya berisi navigasi dalam batas yang diambil. Jangan gunakan hasil itu sebagai bukti. Preflight desain ini berasal dari QC lokal FotoLapor dan masalah dokumen yang ditunjukkan dalam arsitektur internal.

## Rekomendasi: satu draft, dua tingkat kontrol

- **Atur cepat**: pilih desain → nama, palet, dan susunan foto → preview langsung. Pilihan awal sudah rapi; pengguna tidak harus menyusun halaman kosong. Desain Awal: **Editorial** (foto utama + dua kolom), **Grid** (empat frame), **Ringkas** (header gelap + daftar berbaris). Variasinya bukan sekadar warna. `Mulai kosong` tetap bisa langsung ke editor.
- **Tata bebas**: pilih elemen, geser dan ubah ukuran, dengan panel kontekstual. Saat frame dipilih, tunjukkan sumber isinya; detail posisi/lapisan bukan toolbar permanen. Relasi satu frame = satu foto kategori; foto berulang = blok/grid yang otomatis berlanjut, bukan menduplikasi frame manual.
- **Coba isi** bukan membuat laporan: gunakan data contoh yang jelas, jalankan validasi yang sama, dan uji label panjang/jumlah foto. Tampilan yang diedit ialah definisi template; petugas, tanggal dan foto nyata milik laporan pada revisi yang dipilih.
- **Periksa sebelum simpan**: blokir bila konten terpotong/keluar area aman; peringatan kosmetik tidak memblokir. Tampilkan nama elemen dan arahkan ke elemen tersebut. Simpan revisi baru hanya setelah persistensi; contoh screen keberhasilan di prototipe adalah simulasi. Footer selalu dimiliki mesin ekspor.
- **Batas cakupan**: jangan menampilkan QR, pin denah, text threading, atau rotasi sebagai siap pakai. Palet menyeluruh, snap, pergantian cepat ↔ bebas tanpa kehilangan struktur, preset baru dan flow anchor bebas adalah usulan. Mekanisme editor/API berbagi `LayoutPlan` tetap dipertahankan; bukan mesin PDF kedua. Batas Free tiga template tersimpan tidak berubah.

### Aturan edit agar pengguna tidak kehilangan kontrol

| Saat pengguna… | Perilaku yang harus dijaga |
|---|---|
| Mengganti gaya setelah menggeser elemen manual | Jangan terapkan perubahan diam-diam. Pertahankan versi manual, atau minta konfirmasi dengan pilihan buat salinan dan batal. |
| Mengikat bingkai ke “Sebelum”, tapi belum ada foto | Tampilkan placeholder pada tahap desain. Pada laporan, jelaskan bahwa kategori kosong sebelum ekspor; jangan mengganti diam-diam dengan foto “Sesudah”. |
| Menambah dokumentasi rutin dalam jumlah banyak | Pilih struktur berulang yang sudah didukung (blok daftar/grid); kontrol kanvas manual hanya untuk foto unggulan. Jangan menjanjikan pengulangan otomatis pada bingkai absolut. |
| Memindah atau membesarkan elemen dengan jari | Seleksi terlihat dan panel tetap membuka pengaturan yang relevan. Alternatif non-gesture: pilih melalui daftar lalu atur posisi/ukuran numerik. |
| Menekan Simpan saat ada teks terpotong | Temuan menunjuk elemen dan halaman; kembali ke masalah dari panel. Error penyimpanan mempertahankan draft, bukan status berhasil. |

## Alternatif, risiko, falsifier

| Alternatif | Manfaat | Risiko |
|---|---|---|
| Tidak mengubah editor | Tidak menambah permukaan UI | Jalur kanvas terselip dalam Tambah Blok; kemudahan belum diuji |
| Preset saja | Cepat untuk pemula | Tidak menyelesaikan permintaan layout bebas |
| Kanvas saja | Semua posisi dapat ditata | Mahal untuk laporan berisi banyak foto, frustrasi ponsel dan konten panjang |
| Dua tingkat, satu draft | Preset rapi tanpa mengunci pengguna | Bisa membingungkan bila perpindahan membuang perubahan atau menyamarkan apa yang otomatis |

Review risiko: jangan mengembalikan layout manual ke preset diam-diam; simpan perubahan yang bisa direpresentasikan atau beri pilihan eksplisit dan undo. Jangan membolehkan frame bebas memotong footer. PIC validasi berikutnya: owner produk bersama pengguna lapangan; PIC paritas: pengembang Android. Rollback saat ini: abaikan file FigCraft terpisah, aplikasi dan desain sebelumnya tetap utuh.

**Aturan keputusan sebelum uji:** 8 pengguna target yang belum memakai builder (campuran teknisi/pengawas); bandingkan baseline dan prototipe berkedalaman interaksi setara pada tugas ganti gaya + kaitkan kelompok foto + simpan. Ganti urutan antar peserta. Metrik utama: penyelesaian tanpa bantuan ≤4 menit, target ≥6/8 dan minimal +2 peserta dibanding baseline; hitung sekali setelah 8 sesi. Jika tidak memenuhi, jangan memilih struktur dua tingkat sebelum meninjau rekaman kesalahan. Tidak ada sesi pengguna yang dijalankan di sini.

**Gate engineering sebelum Android:** contoh 0/2/30/300 foto, caption panjang, kategori kosong, jumlah foto/urutan persis, tanpa duplikasi atau halaman kosong, footer di setiap halaman; asli tetap utuh. Preview dan PDF asli diuji dengan fixture dan toleransi paritas proyek, termasuk 0 overflow. Uji ponsel kecil, font 100/130/200%, TalkBack, IME, konflik revisi dan storage gagal; status simpan tidak boleh muncul saat persistensi gagal.
