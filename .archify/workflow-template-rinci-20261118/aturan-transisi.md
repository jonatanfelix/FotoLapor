# Kontrak transisi Template FotoLapor — usulan sebelum UI

Diagram 00–14 membagi alur. Dokumen ini menetapkan apa yang dibawa antarlayar. Tidak ada perubahan FigCraft atau Android. Istilah “boleh”, “wajib”, dan fallback berikut adalah rancangan untuk review.

## 00–01 · Sebelum draft dibuat

- **Siap pakai** → pilih A–E → buka **contoh** → jika cocok, pakai sebagai salinan draft dan konfigurasi di jalur 02–06; jika ragu, kembali membandingkan; jika tidak ada yang cocok, masuk 07. Kembali dari contoh tidak mengubah apa pun. **Mulai kosong** → 07 tanpa data/elemen bawaan; batal sebelum mengubah apa pun → galeri.
- Tidak ada pemilihan proyek di pembuat template. Kuota template baru tidak menghalangi melihat contoh; keputusan kuota ada di 13.

## 02–06 · Checklist pilihan pada setiap preset

| Jalur | Urutan keputusan | Hasil yang dibawa ke editor (08) |
|---|---|---|
| 02 Foto Saja | 1 kolom untuk detail **atau** 2–3 untuk kepadatan → Muat utuh **atau** Isi bingkai. Batal konfigurasi → contoh desain. | Daftar foto berulang. Tidak ada judul, metadata, atau caption cetak. 0 foto pada laporan aktual → kembali tambah foto (14). |
| 03 Sebelum–Sesudah | Sepasang foto **atau** dua daftar → pilih sumber Sebelum dan Sesudah → kalau wajib, tahan ekspor saat salah satu hilang; kalau opsional, tampilkan “Belum ada foto”. | Dua kelompok terpisah. Data tambahan tidak dipasangkan berdasarkan indeks. Jika lebih dari satu calon pada mode sepasang, pilih pasangan di laporan. |
| 04 Editorial | Foto pertama **atau** foto pertama dari kategori tertentu → galeri tambahan **atau** foto utama saja → tampilkan/sembunyikan catatan lewat 09. | Satu slot utama dan galeri opsional. Galeri tidak mengulang foto utama. Jika sumber kosong: slot wajib → perbaiki data, opsional → placeholder; tidak menukar kategori. |
| 05 Grid | Semua foto **atau** kelompok tertentu → 2–3 kolom → Muat utuh **atau** Isi bingkai → caption aktif **atau** mati. | Grid berulang dengan urutan laporan. Jika caption aktif tetapi kosong, jangan membuat baris caption kosong. Foto lanjut halaman, bukan dipotong atau dibuang. |
| 06 Ringkas | Pilih kolom/catatan → foto pendukung ya/tidak → jika ya, pilih sumber → jika tidak ada isi yang bisa dicetak, kembali atur isi. | Ringkasan data dan foto pendukung opsional. Bagian foto kosong tidak menambah halaman. |

Keluar dari konfigurasi tanpa menerapkan perubahan kembali ke pemilih preset, bukan ke draft terisi sebagian. Pilihan foto dan caption di atas tidak mengubah file foto, urutan sumber, atau nilai laporan.

## 07–12 · Kontrak editor

| Jika pengguna… | Maka… | Lanjut / kembali |
|---|---|---|
| Tambah isi dinamis | Pilih kolom yang sudah ada atau buat kolom baru. Saat membuat: pilih label, tipe, wajib/opsional. Validasi pada kolom; gunakan ID stabil. | Terapkan → draft yang sama. Batal → field baru tidak dibuat. |
| Hilangkan judul, petugas, lokasi | Sembunyikan cetaknya atau hapus elemen dari susunan. Jangan hapus metadata dari laporan. | Draft yang sama; boleh tampilkan lagi. |
| Tambah/ketuk teks | Atur konten tetap atau hubungkan kolom; font, ukuran, B/I/U, rata, warna dan spasi. | Terapkan → kanvas dengan elemen terpilih; batal → sebelum perubahan. |
| Tambah/ketuk bentuk | Atur isi, garis, sudut, ukuran, posisi dan lapisan. | Sama, tanpa membuat field laporan. |
| Tambah/ketuk foto | Foto tunggal: sumber, crop/utuh, caption dan slot kosong. Foto berulang: kelompok, jumlah kolom, jarak, urutan dan caption. | Draft yang sama. Mengubah susunan tidak mengubah koleksi foto asli. |
| Ubah palet atau nama | Ubah masing-masing di panel sendiri. Nama tidak otomatis menjadi judul PDF. | Terapkan → draft sama; batal → nilai lama. |
| Ganti preset setelah edit manual | Tawarkan salinan, atau batal. Jangan timpa draft. | Salinan → draft baru; batal → draft awal. |
| Coba Isi, lalu kembali | Simulasikan data panjang, kategori kosong atau banyak foto. Pisahkan hasil simulasi dari draft. | Kembali mempertahankan draft, membuang nilai simulasi; tidak menyimpan laporan. |
| Keluar dari draft berubah | Pilihan: lanjut edit, buang eksplisit, atau simpan. | Jika simpan gagal, jangan keluar. Buang draft tidak menghapus revisi lama. |

## 13–14 · Sebelum dan sesudah simpan

1. **Cek desain:** kosong, teks terpotong, binding invalid, atau footer ketimpa → buka elemen/halaman yang bermasalah; setelah dibenahi, cek lagi. Peringatan nonblokir → lanjut hanya setelah ditinjau.
2. **Cek kuota:** identitas baru dan Free penuh → pertahankan draft, arahkan kelola kuota, lalu cek lagi. Identitas yang sama → buat revisi baru; jangan mengganti laporan lama. Konflik revisi → kembali dengan draft tetap utuh; pilih muat terakhir atau salinan secara sadar.
3. **Simpan lokal:** gagal → pesan dan opsi coba lagi/kembali, tanpa status sukses. Berhasil dan dapat dibaca kembali → Template Saya.
4. **Pakai:** pilih proyek dan revisi → isi dan simpan laporan → aktifkan sebelum kamera → tambah foto → validasi isian wajib/kategori → preview → ekspor. Kalau isian belum lengkap, kembali ke bagian terkait; jika ekspor gagal atau dibatalkan, kembali ke laporan yang sama. Ekspor tidak mengubah foto asli. Footer milik mesin ekspor.
