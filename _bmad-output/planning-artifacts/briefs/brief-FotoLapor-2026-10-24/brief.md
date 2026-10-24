---
title: FotoLapor Product Brief
status: draft
created: 2026-10-24
updated: 2026-10-24
---

# Product Brief: FotoLapor

## Ringkasan Eksekutif

FotoLapor adalah aplikasi Android offline-first untuk mengubah dokumentasi foto kerja lapangan menjadi laporan PDF yang rapi, memakai template pengguna. Foto yang diambil dalam sesi laporan aktif langsung tercatat pada laporan itu; pengguna tidak perlu mengunggah atau memilih ulang seluruh foto. Preview, pengurutan, catatan, kategori, kompresi, dan ekspor berjalan di perangkat.

Visi produk dari pemilik: “Kamera dokumentasi kerja yang otomatis membuat laporan profesional sesuai template pengguna.” FotoLapor tidak membutuhkan akun, backend, cloud, internet, atau AI untuk fungsi inti. Setiap halaman PDF final selalu menampilkan footer kecil **Generated with FotoLapor**, terpisah dari watermark metadata foto.

## Masalah yang Ingin Diselesaikan

[ASSUMPTION] Alur dokumentasi lapangan berpotensi terpecah antara pemotretan, penataan foto, pemberian keterangan, dan penyusunan dokumen. Ini adalah hipotesis produk yang berasal dari brief, bukan temuan wawancara atau riset pasar. Belum ada bukti tentang frekuensi masalah, solusi yang digunakan saat ini, willingness-to-pay, atau ukuran pasar.

## Solusi

Pengguna memilih template, membuka kamera dalam sesi laporan, mengambil satu atau banyak foto, melengkapi metadata/catatan, mengubah urutan atau kategori, melihat preview, lalu menyimpan dan membagikan PDF. Template bawaan mencakup delapan konteks kerja. Template sederhana dapat dibuat di aplikasi; template DOCX dapat diimpor melalui subset OOXML yang dinyatakan dan divalidasi, bukan dengan janji kompatibilitas semua dokumen Word. Foto asli tidak diubah; hasil kompresi dan watermark foto memakai turunan terpisah.

## Pembeda yang Dituju

- Foto langsung terikat ke laporan aktif dan template, bukan alur unggah lalu pilih ulang.
- Data kerja dan ekspor tersedia lokal; tidak ada ketergantungan akun atau koneksi internet.
- Template DOCX yang kompatibel menjadi sumber format pengguna, dengan preview serta penolakan yang jelas untuk struktur yang tidak didukung.
- Branding footer PDF dijamin oleh Export Engine, tidak dikendalikan template.

Ini adalah hipotesis pengalaman dan batas produk, bukan moat yang telah divalidasi.

## Pengguna Sasaran

Segmen yang diberikan pemilik produk: sales lapangan; teknisi AC, CCTV, dan listrik; kontraktor; pengawas proyek; surveyor; cleaning service; maintenance gedung; tim instalasi; dan pekerja lapangan lain. Kebutuhan yang hendak diuji: menyimpan bukti foto sesuai pekerjaan, menambahkan konteks, dan menghasilkan laporan yang siap dibagikan tanpa internet.

## Kriteria Keberhasilan Produk

- Alur template → sesi → kamera → foto otomatis tercatat → edit/preview → PDF bekerja pada emulator dalam airplane mode.
- POC DOCX menggunakan 20 foto portrait/landscape, tabel, logo, header, placeholder, dan pagination; semua output halaman terbuka dan memuat footer wajib.
- Uji kapasitas mengevaluasi set 10/50/100/300 foto dan mencatat RAM, waktu ekspor, ukuran PDF, urutan, kegagalan, dan recovery. Ambang performa numerik belum diberikan dan tidak diklaim.
- Metrik adopsi, kepuasan, retensi, dan monetisasi ditetapkan setelah validasi pengguna; belum ada data pasar.

## Cakupan MVP

**Masuk:** aplikasi native Kotlin/Compose; CameraX; sesi laporan lokal; delapan template bawaan; maksimal tiga custom template tersimpan pada tier gratis; impor DOCX terbatas dengan validasi dan preview; edit urutan/catatan/kategori; template schema versioned; layout dan pagination bersama untuk preview/PDF; kompresi turunan; watermark foto terpisah; footer PDF wajib; SAF untuk impor/ekspor; operasi inti offline.

**Tidak masuk:** akun/backend/sinkronisasi/cloud; AI/ML; iklan/analytics; pembayaran sampai core stabil; kolaborasi/tim; advanced layout builder; klaim bahwa seluruh fitur Word dipertahankan; penghapusan foto asli otomatis.

## Visi Jangka Panjang

Jika alur inti terbukti berguna pada perangkat nyata, FotoLapor dapat berkembang ke template builder yang lebih fleksibel dan fitur Pro/tim yang disebut dalam brief. Prioritasnya tetap dokumentasi lokal yang dapat dipercaya; fitur lanjutan tidak menjadi prasyarat untuk capture, preview, atau PDF.

## Status Validasi

Draft per 2026-10-24. Sumber produk adalah spesifikasi pemilik pada prompt awal; riset pasar, wawancara pengguna, aset brand, target perangkat, dan target metrik belum tersedia. Keputusan teknis DOCX→PDF tetap provisional sampai POC emulator.