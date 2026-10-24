---
title: FotoLapor PRD
status: draft
created: 2026-10-24
updated: 2026-10-24
sources:
  - ../briefs/brief-FotoLapor-2026-10-24/brief.md
---

# PRD: FotoLapor

## 0. Tujuan Dokumen

Dokumen ini mendefinisikan perilaku produk dan acceptance criteria untuk MVP Android FotoLapor. Sumber kebutuhan adalah prompt master pemilik produk dan [Product Brief](../briefs/brief-FotoLapor-2026-10-24/brief.md); kebutuhan tidak didasarkan pada wawancara atau riset pasar. Struktur teknis, batas DOCX, dan keputusan dependency dijabarkan pada [Architecture Spine](../architecture/architecture-FotoLapor-2026-10-24/ARCHITECTURE-SPINE.md), [Template Engine Specification](../architecture/architecture-FotoLapor-2026-10-24/TEMPLATE-ENGINE.md), dan [DOCX Compatibility Specification](../architecture/architecture-FotoLapor-2026-10-24/DOCX-COMPATIBILITY.md). Semua dokumen tetap draft sampai kelayakan dibuktikan di emulator.

## 1. Visi

FotoLapor adalah kamera dokumentasi kerja yang secara otomatis menghubungkan foto, metadata, kategori, urutan, template, dan ekspor ke satu laporan. Pengguna tidak perlu menata ulang foto dari galeri atau membuat laporan dari awal setiap kali.

Seluruh jalur inti disimpan dan diproses di perangkat. Foto asli tetap utuh; kompresi dan watermark metadata memakai turunan. Preview dan PDF memakai layout plan yang sama. Footer branding **Generated with FotoLapor** dirender terpisah oleh export engine pada setiap halaman dan tidak dapat dihilangkan oleh template.

## 2. Target Pengguna

### 2.1 Pekerjaan yang Ingin Diselesaikan

- Mendokumentasikan kunjungan, instalasi, inspeksi, perbaikan, progres, atau pekerjaan layanan dengan foto yang terikat pada konteks pekerjaan.
- Menambahkan tanggal, lokasi opsional, petugas, judul, kategori, dan catatan tanpa menunda pemotretan.
- Menghasilkan PDF berurutan dan terbaca untuk dibagikan setelah pekerjaan, termasuk ketika tidak ada koneksi internet.
- Menggunakan format bawaan atau template DOCX pengguna yang dinyatakan kompatibel.

### 2.2 Batas Pengguna MVP

MVP ditujukan untuk satu pengguna pada satu perangkat. Login, multi-device, persetujuan tim, sinkronisasi, tanda tangan elektronik, dan manajemen organisasi tidak termasuk.

### 2.3 Perjalanan Pengguna

Persona bernama di bawah ini bersifat ilustratif, bukan hasil riset.

- **UJ-1. Raka, teknisi AC, menyelesaikan laporan tanpa jaringan.** Raka memilih template Teknisi AC, membuat sesi laporan untuk pekerjaan hari itu, lalu membuka kamera dari sesi tersebut. Ia mengambil foto sebelum, proses, dan sesudah; setiap foto langsung masuk ke sesi yang benar. Setelah kerja, ia memberi kategori/catatan, mengubah satu urutan, melihat preview, mengekspor PDF lewat penyimpanan Android, dan membagikannya. **Klimaks:** PDF dapat dibuka, semua foto berada pada halaman yang benar, serta setiap halaman memuat footer FotoLapor. Jika aplikasi ditutup sebelum ekspor selesai, Raka membuka kembali laporan dan melanjutkan atau mengulang ekspor tanpa kehilangan foto asli.
- **UJ-2. Maya, pengawas proyek, mengimpor template DOCX.** Maya memilih file Word, melihat hasil validasi dan daftar placeholder, mengoreksi placeholder yang tidak dikenal atau menolak impor bila struktur tidak didukung, lalu melihat preview dengan foto dummy sebelum menyimpan template lokal. Ia memilih kategori foto untuk placeholder berulang. **Klimaks:** template tersimpan sebagai model internal yang dapat dipakai ulang dan ekspornya tidak memerlukan Word atau internet.

## 3. Glosarium

- **Laporan** — Dokumen kerja lokal yang menghubungkan Template, Foto, metadata, dan ekspor.
- **Sesi Laporan** — Laporan yang sedang aktif; kamera otomatis menambahkan foto ke sesi ini.
- **Foto Asli** — File hasil capture atau impor yang tidak ditimpa atau dihapus oleh proses aplikasi.
- **Turunan Foto** — Versi sampel/kompresi/rotasi/watermark yang dibuat terpisah untuk preview atau ekspor.
- **Template** — Model internal berversi yang menentukan metadata, blok konten, kategori foto, dan layout.
- **Template Bawaan** — Template FotoLapor yang terpasang dan dapat dipakai tanpa batas.
- **Template Kustom** — Template buatan pengguna atau hasil impor DOCX; Free menyimpan maksimum tiga.
- **Placeholder** — Token FotoLapor seperti `{{PETUGAS}}` atau `{{FOTO_GRID:2}}` yang dipetakan saat validasi.
- **Layout Plan** — Susunan terukur dan berhalaman yang dipakai bersama oleh preview dan PDF.
- **Export Job** — Operasi ekspor dengan status, progres, target, dan hasil yang dapat dipulihkan.
- **Footer Branding** — Teks tetap `Generated with FotoLapor` yang selalu ditambahkan export engine ke setiap halaman PDF.

## 4. Fitur dan Functional Requirements

### 4.1 Sesi Laporan dan Offline

FotoLapor menyediakan satu alur konsisten bagi pekerja lapangan; draft disimpan lokal. Sistem tidak memerlukan akun atau jaringan untuk operasi inti.

#### FR-1: Memulai Laporan dari Template

Pengguna dapat membuat Laporan dengan memilih salah satu Template Bawaan atau Template Kustom yang tersimpan, lalu mengisi judul, tanggal, petugas, dan lokasi opsional.

**Konsekuensi yang dapat diuji:**
- Kedelapan Template Bawaan tersedia setelah instalasi tanpa unduhan.
- Laporan baru memiliki ID stabil dan referensi `templateId`, `templateSchemaVersion`, `templateContentRevision`, serta hash definisi Template yang persis dipakai.
- Menutup lalu membuka aplikasi tidak menghilangkan draft yang telah tersimpan.

#### FR-2: Kapasitas Laporan Tanpa Kuota Buatan

Pengguna dapat membuat dan menyimpan laporan tanpa batas kuota aplikasi; batas aktual hanya kapasitas perangkat.

**Konsekuensi yang dapat diuji:**
- Tidak ada counter/limit berbayar untuk jumlah laporan, foto per laporan, atau ekspor PDF.
- Saat ruang tidak cukup, aplikasi memberi error dan tidak menghapus Foto Asli atau laporan lama secara otomatis.
- Penghapusan Laporan/Foto selalu meminta konfirmasi yang menyebut jelas Foto Asli/Turunan Foto milik FotoLapor yang akan dihapus; source eksternal dan PDF yang sudah disimpan melalui SAF tetap utuh. Penghapusan diblokir sampai Export Job terkait selesai/dibatalkan; cleanup yang gagal tetap terlihat sebagai `DELETE_PENDING` dan dapat dilanjutkan.

#### FR-3: Sesi Aktif dan Penyimpanan Otomatis

Pengguna dapat mengaktifkan satu Sesi Laporan lalu membuka kamera dari sesi tersebut. Foto yang selesai diambil harus terhubung otomatis ke laporan aktif, tanpa langkah pilih-ulang galeri.

**Konsekuensi yang dapat diuji:**
- Setelah capture berhasil, baris Foto dan file Foto Asli terkait dengan `reportId` sesi aktif.
- Mematikan proses setelah capture lalu membuka ulang aplikasi mengembalikan Laporan dan Foto yang sudah commit.
- Jika file tidak berhasil disimpan, aplikasi menampilkan kegagalan capture; tidak menampilkan foto seolah sudah tercatat.

### 4.2 Kamera dan Pengelolaan Foto

#### FR-4: Capture dan Impor Foto

Pengguna dapat mengambil satu atau banyak foto menggunakan kamera dalam sesi aktif, serta mengimpor foto pilihan melalui Android Photo Picker/SAF.

**Konsekuensi yang dapat diuji:**
- Izin kamera diminta saat kamera digunakan, bukan saat app launch.
- Import hanya membaca item yang dipilih pengguna; file lokal disalin ke penyimpanan privat sebelum dipakai sebagai bahan kerja tahan lama.
- Jika provider sumber tidak menyediakan file saat offline, aplikasi memberi pesan jelas dan tidak menggantung atau membuat Foto palsu.

#### FR-5: Metadata dan Orientasi

Setiap Foto menyimpan ID, ID Laporan, timestamp capture, urutan, orientasi, kategori, catatan, lokasi opsional, sumber, dan status pemrosesan. Orientasi EXIF ditampilkan secara tegak tanpa memutar Foto Asli. GPS perangkat dan pembacaan GPS EXIF memiliki opt-in per laporan yang terpisah; keduanya nonaktif secara default.

**Konsekuensi yang dapat diuji:**
- Timestamp memakai waktu capture dan zona waktu ditampilkan secara konsisten.
- Jika EXIF/lokasi tidak tersedia, metadata terkait kosong; aplikasi tidak mengarang nilai.
- GPS perangkat hanya dibaca setelah opt-in laporan dan izin Android; GPS EXIF tidak diekstrak kecuali pengguna mengaktifkan opt-in terpisah. Data yang tidak tersedia atau izin yang ditolak tetap kosong.

#### FR-6: Edit Urutan, Kategori, Catatan, dan Posisi

Pengguna dapat mengubah urutan, kategori, deskripsi, dan posisi tampilan Foto secara manual sebelum ekspor; pada frame foto, pengguna dapat memilih `CONTAIN` atau `COVER` lalu mengatur crop/focal point.

**Konsekuensi yang dapat diuji:**
- AUTO order memakai `(captureTimeUtc ?? importedAt, photoId)`; setelah pengguna mengurutkan manual, laporan menyimpan urutan lengkap yang stabil dan foto baru ditambahkan menurut urutan commit.
- Posisi/crop tiap Foto disimpan sebagai `PhotoPlacementV1` dengan koordinat ternormalisasi terhadap gambar berorientasi EXIF; default adalah CONTAIN/tengah, edit menghasilkan revisi Laporan baru dan menjadi input yang sama untuk preview, export snapshot, restart, serta retry.
- Pengguna dapat memilih untuk mempertahankan dua Foto yang identik; deteksi duplikat tidak boleh menghapus atau menggabungkan foto secara otomatis.

#### FR-7: Watermark Metadata Foto

Pengguna mengatur konfigurasi watermark metadata per laporan, terpisah dari Footer Branding, menggunakan timestamp dan, jika sumbernya diizinkan, lokasi, petugas, pekerjaan, atau catatan kustom. Default dari Template disalin saat laporan dibuat; perubahan laporan menjadi konfigurasi otoritatif untuk preview dan ekspor.

**Konsekuensi yang dapat diuji:**
- Watermark hanya dirender pada Turunan Foto/hasil ekspor, tidak menimpa Foto Asli; encoding turunan menghapus metadata EXIF GPS.
- Watermark GPS default nonaktif dan memerlukan opt-in sumber lokasi terpisah; memilih watermark tidak memberikan izin membaca GPS.
- Preview dan PDF memakai konfigurasi watermark laporan yang sama; perubahan atau penonaktifan tidak mengubah Footer Branding.

### 4.3 Template dan DOCX

#### FR-8: Delapan Template Bawaan

FotoLapor menyediakan template Kunjungan Sales, Teknisi AC, Progres Proyek, Inspeksi Lokasi, Cleaning Service, Maintenance, Instalasi Perangkat, dan Dokumentasi Umum.

**Konsekuensi yang dapat diuji:**
- Semua template dapat dipakai berulang tanpa batas.
- Setiap template memetakan field dan kategori yang dibutuhkan konteksnya ke schema internal.

#### FR-9: Template Kustom dan Batas Free

Pengguna dapat membuat template sederhana atau mengimpor template DOCX yang lolos validasi. Free menyimpan maksimum tiga Template Kustom; template bawaan tidak dihitung. Pembayaran dan entitlement Pro tidak dibuat sebelum core produk stabil.

**Konsekuensi yang dapat diuji:**
- Pengguna dapat menyimpan template pertama sampai ketiga.
- Penyimpanan keempat ditolak dengan pesan yang menjelaskan batas dan pilihan mengganti/menghapus template lama; tidak menghapus otomatis.
- Template yang sudah tersimpan dapat dipilih ulang pada Laporan baru.

#### FR-10: Validasi dan Preview DOCX

Pengguna dapat memilih `.docx`; FotoLapor memvalidasi package, membaca placeholder yang dikenal dan tidak dikenal, menampilkan hasil serta preview, lalu meminta konfirmasi sebelum menyimpan Template Kustom.

**Konsekuensi yang dapat diuji:**
- Placeholder seperti `{{PETUGAS}}`, `{{TANGGAL}}`, `{{LOKASI}}`, `{{JUDUL}}`, `{{CATATAN}}`, `{{FOTO_LIST}}`, `{{FOTO_GRID:2}}`, `{{FOTO_SEBELUM}}`, dan `{{FOTO_SESUDAH}}` terdeteksi deterministik.
- Token yang tidak dikenal ditampilkan secara eksplisit dan tidak dibuang diam-diam.
- DOCX rusak, package mencurigakan, atau fitur Word di luar subset menghasilkan penolakan/peringatan yang menjelaskan penyebab; template tidak tersimpan setengah jadi.
- Preview disediakan sebelum commit template.

#### FR-11: Pemetaan Kategori dan Foto Berulang

Pengguna dapat memilih kategori foto untuk setiap placeholder foto; `FOTO_LIST`, `FOTO_GRID:n`, `FOTO_SEBELUM`, dan `FOTO_SESUDAH` menggunakan aturan deterministik dan urutan yang bisa dikoreksi.

**Konsekuensi yang dapat diuji:**
- Setiap Foto yang dipetakan tampil tepat sekali kecuali template secara eksplisit merujuk kategori yang sama di beberapa tempat.
- Placeholder kategori kosong dan foto yang tidak terpetakan terlihat pada preview sebagai peringatan sebelum ekspor.
- Daftar dan grid yang melampaui satu halaman mengalir ke halaman berikutnya tanpa menimpa blok lain.

#### FR-12: Schema Template Internal

Format setiap Template tersimpan dengan `schemaVersion`; makna Template memiliki revisi konten dan hash kanonis terpisah. Migrasi mengubah versi format secara eksplisit tanpa membuat Laporan lama mengikuti definisi terbaru.

**Konsekuensi yang dapat diuji:**
- Template/revisi schema yang tidak didukung gagal secara jelas; aplikasi tidak memakai asumsi default.
- Mengedit Template membuat revisi konten immutable baru; Laporan dan Export Job yang sudah ada tetap mengacu pada snapshot/hash definisi lama yang persis.
- Template impor disimpan sebagai model internal, bukan membutuhkan reparsing DOCX pada setiap preview/ekspor.

### 4.4 Preview, Layout, dan Ekspor

#### FR-13: Layout Plan Bersama

Preview dan PDF dibentuk dari Layout Plan yang sama, sehingga pagination, urutan, ukuran, dan ruang footer konsisten.

**Konsekuensi yang dapat diuji:**
- Untuk fixture yang sama, urutan halaman preview sama dengan urutan halaman PDF.
- Tidak ada foto, teks, logo, atau tabel yang saling menimpa pada fixture POC.

#### FR-14: Pagination dan Elemen Template

Layout Engine mengalirkan teks/tabel/foto berulang ke halaman yang diperlukan. Elemen header/logo/template yang didukung tidak menutupi isi; export engine menyediakan area footer terpisah.

**Konsekuensi yang dapat diuji:**
- 20 foto campuran portrait/landscape, metadata dummy, tabel, logo, header, dan placeholder menampilkan seluruh konten dalam urutan yang diharapkan.
- Perpindahan halaman tidak memotong foto atau menghilangkan blok; PDF hasil dapat dibuka.

#### FR-15: Footer Branding Wajib

PdfExportEngine menambahkan teks `Generated with FotoLapor` di posisi tetap bawah pada setiap halaman PDF final.

**Konsekuensi yang dapat diuji:**
- Semua halaman, termasuk halaman kosong-konten yang valid, memiliki satu footer kecil di dalam margin bawah.
- Footer tidak menutupi foto/teks dan tidak dapat dinonaktifkan oleh pengaturan, Template Kustom, atau DOCX.
- Watermark metadata foto dan Footer Branding merupakan elemen yang berbeda.

#### FR-16: Ekspor, Progres, dan Pemulihan

Pengguna dapat mengekspor tanpa kuota, melihat progres, membatalkan pekerjaan, menyimpan hasil melalui Android SAF, dan membagikan PDF yang selesai. Export yang dimulai di foreground tetap berjalan ketika aplikasi ditaruh di background melalui WorkManager foreground worker dengan notifikasi progres dan aksi cancel; interupsi sistem dipulihkan dari snapshot. Ekspor tidak boleh menandai file parsial sebagai berhasil.

**Konsekuensi yang dapat diuji:**
- UI tetap dapat digunakan; decode/render tidak berjalan pada main thread.
- Status Export Job mencakup PDF siap menunggu tujuan dan izin SAF yang perlu dipilih ulang; picker ditutup tidak memicu render ulang. Snapshot/retry memuat revisi Laporan, revisi konten Template, urutan foto, `PhotoPlacementV1`, dan konfigurasi watermark yang sama, tanpa mengubah Foto Asli.
- Saat app masuk background, notifikasi foreground worker menampilkan progres dan aksi cancel; setelah user/system menghentikan proses atau app dibuka ulang, state konsisten dan hanya retry snapshot yang sama dapat melanjutkan. Jika notifikasi runtime ditolak, state dan kontrol tetap tersedia di app.
- Kegagalan ruang penyimpanan/IO menghasilkan status dan pesan yang dapat ditindaklanjuti; hanya temporary output yang boleh dibersihkan otomatis.
- Pengguna memilih target PDF melalui SAF; aplikasi tidak meminta akses storage luas.
- Izin tujuan SAF adalah kapabilitas yang dapat dicabut: ekspor deferred hanya boleh mengantre setelah flag baca/tulis yang diberikan provider berhasil dipertahankan dengan `takePersistableUriPermission`; jika tidak tersedia, salin segera selama grant sementara berlaku atau minta tujuan dipilih ulang. Jika akses hilang, pertahankan PDF privat terverifikasi dan minta tujuan baru.

### 4.5 Privasi dan Batas Produk

#### FR-17: Operasi Lokal dan Tanpa AI

Fungsi inti tidak membutuhkan jaringan, akun, API, backend, cloud, model AI/ML, iklan, telemetry, atau analytics; larangan ini juga mencakup implementasi lokal/offline dan SDK pihak ketiga.

**Konsekuensi yang dapat diuji:**
- Capture, laporan, template bawaan, edit, preview, compression, dan PDF dari file lokal berhasil pada airplane mode.
- App tidak mengirim foto atau metadata ke jaringan dan tidak memerlukan permission `INTERNET`.
- Tidak ada login atau layanan berbayar sebagai prasyarat MVP.

#### FR-18: Permission dan Backup

Foto dan metadata kerja disimpan lokal dengan akses aplikasi yang sesuai. Izin lokasi opsional dan perilaku backup Android harus eksplisit.

**Konsekuensi yang dapat diuji:**
- Kamera dan lokasi diminta saat fitur terkait dipakai; penolakan izin menghasilkan jalur yang jelas tanpa crash.
- Foto/Laporan tidak masuk Android cloud backup atau device-to-device transfer secara default; konfigurasi konkret untuk Room/files diverifikasi sebelum rilis dan perubahan memerlukan keputusan eksplisit.
- SAF dipakai untuk input/ekspor yang dipilih pengguna; tidak diminta `MANAGE_EXTERNAL_STORAGE`.

## 5. Non-Goals MVP

- Sinkronisasi perangkat, login, backend, team sharing, cloud backup, atau cloud media milik FotoLapor.
- AI/ML/LLM untuk klasifikasi, penulisan, atau penyusunan laporan.
- Pembayaran, entitlement Pro, advanced layout builder, dan fitur tim.
- Rendering identik terhadap semua versi/fitur Microsoft Word.
- Mengubah atau menghapus Foto Asli sebagai optimasi ruang.
- Menjanjikan batas waktu/RAM/ukuran PDF sebelum perangkat target dan baseline pengukuran tersedia.

## 6. Cakupan MVP

### 6.1 Masuk

- Native Android Kotlin, Jetpack Compose/Material 3, CameraX, penyimpanan lokal, template bawaan dan sederhana, DOCX import subset yang tervalidasi, foto offline, preview/layout/pagination, watermark, PDF, Footer Branding, dan alur export/recovery.
- Penggunaan Photo Picker/SAF untuk item yang dipilih, tanpa akses media luas.
- Delapan template bawaan dan maksimum tiga Template Kustom Free.

### 6.2 Ditunda

- Pro, pembayaran, tim, backend, sinkronisasi, advanced layout builder, dan dukungan DOCX di luar subset teruji.
- Target minSdk/targetSdk final, target device fleet, ambang waktu/RAM/file size, dan metrik adopsi hingga riset atau baseline emulator tersedia.

## 7. Cross-Cutting NFRs

- **Offline:** automated test memutus jaringan; operasi inti yang memakai data lokal tetap selesai. Kegagalan pada provider file eksternal harus terlihat dan bukan ketergantungan tersembunyi.
- **Performa/RAM:** jangan decode seluruh bitmap resolusi penuh sekaligus. Proses per foto/per halaman dengan sampled derivatives; ukur PSS/heap, waktu, dan ukuran PDF pada 10/50/100/300 foto di emulator yang dicatat. Ambang angka belum tersedia; tetapkan setelah baseline, sebelum Gate 5.
- **Responsivitas:** pekerjaan baca/decode/kompresi/layout/PDF berjalan di worker; UI menampilkan progres dan menerima cancel.
- **Reliabilitas:** commit metadata dan file dengan status yang konsisten; pulihkan laporan setelah proses mati; temporary output tidak pernah diperlakukan sebagai PDF final.
- **Integritas/penghapusan:** Foto Asli tidak ditimpa atau dihapus otomatis. Delete yang disetujui pengguna menyebutkan app-owned original/derivative; tunggu Export Job nonterminal; jadikan cleanup idempotent/durable dan pertahankan `DELETE_PENDING` sampai berhasil. External source dan PDF yang telah disalin melalui SAF tidak diubah.
- **Keamanan DOCX:** input diperlakukan sebagai ZIP/XML tak tepercaya; batasi byte aktual, entry, total expanded bytes, rasio/depth/node/part, dan dimensi/pixel decode gambar. Gunakan satu resolver canonical OPC untuk validasi dan ZIP lookup; cegah path/URI alias, traversal, entity/DTD eksternal, relasi eksternal, dan alokasi tak terbatas. Angka cap awal dikalibrasi pada fixture/perangkat, bukan klaim kompatibilitas final.
- **Privasi/scope:** tidak ada AI/ML/LLM, telemetri/analytics (lokal maupun jaringan), iklan, atau SDK cloud/network; GPS perangkat, pembacaan GPS EXIF, dan watermark GPS memiliki opt-in terpisah; turunan tidak menyimpan EXIF GPS. Foto/Laporan dikecualikan dari cloud backup dan device transfer sampai keputusan eksplisit; error/log memakai redaksi terpusat dan tidak menyimpan PII.
- **Aksesibilitas:** label TalkBack pada kontrol, target sentuh minimal 48dp, state tidak hanya dibedakan dengan warna, font sistem dapat diperbesar tanpa kehilangan aksi inti, serta alur fokus/urutan dan aksi alternatif drag-only tetap teruji.
- **Lisensi dan ukuran:** audit lisensi serta dependency tree/APK delta untuk setiap library baru; tidak memilih DOCX/PDF library hanya dari popularitas.

## 8. Success Metrics dan Gate Checks

- **SM-1 — Core offline path:** pada emulator, airplane mode aktif; buat laporan, capture foto, edit, preview, ekspor dan buka PDF seluruhnya berhasil tanpa jaringan. Memvalidasi FR-1–FR-7, FR-13–FR-17.
- **SM-2 — DOCX/PDF feasibility:** fixture DOCX kompatibel + 20 foto campuran menghasilkan PDF yang dapat dibuka; placeholder terpetakan, semua foto terlihat sekali sesuai aturan, pagination tanpa overlap, footer muncul pada setiap halaman. File DOCX tidak kompatibel ditolak dengan alasan terbaca. Memvalidasi FR-10–FR-16.
- **SM-3 — Reliability matrix:** jalankan 10/50/100/300 foto dan catat peak memory, waktu, bytes PDF, urutan, progress, crash, restart recovery, dan storage hampir penuh. Gate 5 tidak PASS sebelum target numerik diset dan hasilnya lolos.
- **SM-C1 — Keterbacaan melawan kompresi:** jangan mengejar ukuran PDF sekecil mungkin bila foto/catatan menjadi tidak terbaca.
- **SM-C2 — Keamanan foto melawan ruang:** jangan menghapus atau menimpa Foto Asli untuk menurunkan pemakaian storage.
- **Metrik bisnis:** tidak ditetapkan; tidak ada data penggunaan/riset pasar dalam input.

## 9. Open Questions

1. Perangkat target dan minimum Android API yang dibutuhkan oleh pengguna lapangan.
2. Anggaran numerik p95 waktu ekspor, peak memory, dan ukuran PDF setelah pengukuran baseline.
3. Apakah batas kompatibilitas DOCX yang diusulkan pada spesifikasi teknis memenuhi kebutuhan pengguna, setelah contoh nyata dievaluasi.
4. Kebijakan final Android cloud backup dan device-to-device transfer; default rancangan mengecualikan seluruh data kerja dari keduanya sampai pemilik menyetujui perubahan.
5. Timestamp watermark menjadi default awal; default-off GPS source/watermark dan salinan consent tetap perlu validasi UX.
6. Aset logo/palette dan preferensi tema belum disediakan.
7. Metrik adopsi/kepuasan dan pricing Pro baru ditentukan setelah validasi pengguna; billing tetap di luar MVP.

## 10. Assumptions Index

- [ASSUMPTION] Nama persona UJ-1/UJ-2 bersifat ilustratif dan bukan hasil wawancara.
- [ASSUMPTION] MinSdk API 24 adalah kandidat jika WorkManager 2.12.0 dipakai; cakupan device belum dikonfirmasi.
- [ASSUMPTION] Timestamp menjadi watermark metadata default; opt-in GPS perangkat, pembacaan GPS EXIF, dan watermark GPS terpisah serta nonaktif secara default.
- [ASSUMPTION] A4 portrait menjadi ukuran halaman awal POC, dengan satu section sederhana; template DOCX yang lebih kompleks dapat ditolak.
- [ASSUMPTION] Data kerja dikecualikan dari Android cloud backup dan device-to-device transfer untuk menjaga privasi/local-only; device transfer perlu keputusan terpisah sebelum diaktifkan.
- [ASSUMPTION] Acceptance POC di emulator resmi adalah bukti awal, bukan pengganti pengujian device fisik sebelum rilis.