# IA: Proyek → Laporan → Template (diskusi + bukti kode)

Tanggal: 2026-11-02 · Bukti: `docs/v3/evidence/report-try-*.png`, `flow-*.png` · Kode: `report/ReportHomeActivity.kt`, `report/data/ReportRepository.kt`

## 1. Usulan owner vs kenyataan kode

Usulan owner: **default buat Proyek → di dalam proyek ada banyak Laporan → di dalam laporan baru pilih Template** (custom template di area terpisah).

Fakta dari kode:

| Klaim | Bukti |
|---|---|
| Laporan **wajib** punya proyek | `ReportEntity.projectId: String` (NOT NULL, default `legacy-previous-reports`) — `ReportRepository.kt:94` |
| Simpan laporan **menolak** tanpa proyek terpilih | `ReportHomeActivity.kt:1858-1862`: `if (projectId == null) { actionError = "Pilih proyek di beranda sebelum menyimpan laporan." }` |
| Template dipilih **per laporan** | `selectedTemplateId` + `pendingReportId` di alur pembuatan laporan; laporan menyimpan `templateDefinitionSha256` (revisi terpilih) |
| Custom template sudah punya **area sendiri** | tab `Template` + `TemplateDocumentStore` untuk template kustom |

Kesimpulan: **usulan owner sudah menjadi model data aplikasi.** Yang salah adalah UI-nya: dasbor menulis "PROYEK · OPSIONAL" (sudah kuperbaiki menjadi "PROYEK") dan membiarkan pengguna masuk ke pemilih template tanpa proyek, lalu **gagal di langkah terakhir** dengan pesan "Pilih proyek di beranda".

## 2. Hasil percobaan nyata (bukan teori)

Percobaan di API36, aplikasi bersih:

1. Dasbor tanpa proyek: kartu "PROYEK", tombol "Buat proyek", judul "Laporan terbaru" — **tidak ada tombol "Buat laporan"** (`report-try-1.png`).
2. Daftar tidak bisa digulir (`input swipe` diulang, teks identik), dan uiautomator **tidak menemukan** node teks "Buat laporan" sama sekali.
3. Setelah proyek dibuat: muncul "Proyek aktif", "Inspeksi gudang · dipilih", "Buka Inspeksi gudang" — **"Laporan terbaru" dan daftar laporan tetap tidak muncul** (`report-try-3.png`, `report-try-7.png`).
4. Detail proyek: hanya "Detail proyek / Inspeksi gudang / 0 laporan / Kembali ke proyek" — tombol `project-detail-create-report` juga tidak tampil.
5. Satu-satunya jalur yang berhasil: FAB kamera → dialog "Foto harus masuk ke satu laporan" → **Buat laporan baru** → pilih template → layar **Preview Template** → **Gunakan Template** → isi Judul → **Simpan laporan** gagal (`Nama petugas wajib diisi.`) → isi nama petugas → **Simpan laporan** berhasil ("Kunjungan toko A · DRAFT", "Laporan aktif").

Artinya: membuat laporan **bisa**, tetapi lewat 6–7 langkah dengan dua belokan tak terduga (kamera → dialog; template → halaman preview), sementara tombol yang seharusnya menjadi jalur utama tidak pernah dirender.

Indikasi teknis: blok dasbor yang merender "Laporan terbaru", kartu "Mulai laporan lapangan", tombol kamera, dan daftar laporan berada setelah satu kurung kurawal berlebih (analisis kedalaman menunjukkan `depth -1` pada `ReportHomeActivity.kt:1549`). Menghapus kurung itu membuat file tidak compile, jadi sarangnya bukan sekadar salah satu kurung: blok itu harus **ditulis ulang sekali jadi**, bukan ditambal.

## 3. Council Review (tiga model)

| Model | Alur | Kognitif | Integritas data | Migrasi |
|---|---|---|---|---|
| **A. Proyek wajib (usulan owner)** | Proyek → Laporan → Template | Jelas: satu tempat penyimpanan | Kuat: laporan selalu punya konteks | Tidak perlu: DB sudah NOT NULL |
| **B. Laporan-first (UI sekarang)** | Laporan (proyek opsional) | Janji opsional tapi gagal di akhir | Lemah: janji UI ≠ aturan DB | — |
| **C. Hibrida** | Proyek wajib, tapi ada "Laporan cepat" yang otomatis membuat proyek bernama tanggal | Paling ramah untuk sekali kerja | Butuh aturan penamaan agar proyek tidak menumpuk | Tidak perlu |

| Perspektif | Putusan |
|---|---|
| First Principles | Model A sesuai dengan apa yang sudah dipaksakan database; UI harus mengikuti, bukan sebaliknya |
| Contrarian | A menambah friksi untuk pekerjaan sekali jalan → mitigasi C ("proyek cepat" satu field, nama disarankan otomatis) |
| Risk Officer | Memaksa proyek **tidak** merusak data (kolom sudah NOT NULL); yang berisiko adalah migrasi UI dan tes yang mengasumsikan proyek opsional |
| Operator | Tukang di lapangan butuh dua ketukan; "proyek cepat" menjaga itu tetap dua-tiga ketukan |
| Evidence Keeper | Klaim "UI opsional" dan "DB wajib" tidak bisa hidup bersama; salah satunya harus dibuang — dan itu UI-nya |

## 4. Devil's Advocate

- **D1 "Proyek wajib bikin ribet."** Benar bila proyek harus diberi nama panjang. Mitigasi: saat belum ada proyek, tawarkan **"Pakai proyek baru: <tanggal>"** satu ketukan, dan proyek bisa diganti nama nanti.
- **D2 "Laporan cepat akan membuat proyek sampah."** Risiko nyata. Mitigasi: proyek otomatis diberi nama yang bisa dikenali (`Laporan 2 Nov 2026`), ditandai "dibuat otomatis", dan muncul di daftar untuk digabung/diarsipkan.
- **D3 "Memindahkan template ke dalam laporan membuat template tab tak berguna."** Tidak: tab Template tetap perpustakaan desain (termasuk custom), sedangkan laporan memilih **revisi** template yang dipakai. Keduanya perlu; yang harus berubah hanya copy: "Template = bentuk laporan".
- **D4 "Menulis ulang dasbor berisiko merusak 3000 baris file ini."** Inilah risiko terbesar. Mitigasi: ekstrak dasbor ke composable baru dengan parameter eksplisit, tambahkan tes per bagian **sebelum** menghapus blok lama, dan jangan sentuh bagian kamera/detail dalam satu commit.
- **D5 "Bisa saja cukup perbaiki satu kurung."** Sudah dicoba: menghapus kurung di 1549 membuat file tidak compile, artinya nesting di blok itu salah secara total. Menambal = menipu diri.

## 5. Rencana perbaikan (jika disetujui)

**Langkah 1 — perbaiki kebenaran (kecil).**
- Copy dasbor sudah diperbaiki: "PROYEK" + "Satu proyek bisa berisi banyak laporan. Laporan selalu disimpan di dalam proyek."
- Cegah jalan buntu: `templatePicker` hanya bisa dibuka bila ada proyek terpilih; kalau tidak, arahkan ke dialog proyek lebih dulu.

**Langkah 2 — tulis ulang seksi Beranda.**
- `DashboardHomeSection(...)` baru: kartu "Mulai laporan" (utama), kartu Proyek (+ "Buat proyek"), "Laporan terbaru" beserta daftar laporan, pintasan kamera dengan tujuan, penyimpanan, pengaturan.
- Pastikan `dashboard-create-report`, `dashboard-capture`, `dashboard-all-reports`, `project-*`, `report-row-*` tetap ada tag-nya agar tes lama tidak buta.

**Langkah 3 — alur pembuatan laporan 3 langkah.**
1. Proyek (pilih / buat cepat),
2. Template (grid preset + "Template Saya"),
3. Detail (judul, tanggal, petugas, lokasi) → **Simpan**.
- Hapus belokan "Preview Template → Gunakan Template"; preview jadi aksi sekunder ("Lihat contoh").
- Nama petugas terisi otomatis dari Pengaturan agar tidak gagal di akhir.

**Langkah 4 — tes.**
- Baru: "tanpa proyek → diminta proyek dulu, bukan template"; "setelah proyek dibuat, Buat laporan terlihat"; "laporan tersimpan muncul di Laporan terbaru"; "template preview tidak lagi wajib".
- Regresi: seluruh tes `dashboard*`, `project*`, `camera*`.

## 6. Keputusan yang kubutuhkan

1. Model **A (proyek wajib)** atau **C (proyek wajib + proyek cepat otomatis)**?
2. Setuju **menulis ulang seksi Beranda** (bukan menambal), dengan risiko regresi yang dikunci tes per bagian?
3. Apakah "Preview Template → Gunakan Template" boleh dijadikan aksi sekunder (langsung masuk formulir saat memilih template)?

Tanpa jawaban itu, langkah 2–3 berisiko mengubah kontrak yang owner sendiri belum putuskan.
