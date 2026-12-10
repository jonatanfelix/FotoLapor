# FotoLapor Full App Redesign — HOME Concepts (Owner Review)

Status: **AWAITING_OWNER_REVIEW**. Tidak ada coding Kotlin, commit, atau deploy.

## File & frame

- Dokumen: `C:\Users\jonatan\Documents\FotoLapor-overnight\figcraft-mcp-test\FotoLapor-Full-App-Redesign.figcraft` (57 KB, 118+ node, editable)
- `HOME_A — Field Operations First` — frame id **2**, 390×844
- `HOME_B — Report Workspace First` — frame id **56**, 390×844
- Dokumen uji lama `FotoLapor-MCP-Test.figcraft` tidak diubah.

## Audit Beranda aktual (read-only)

- Entry: `ReportHomeActivity` (`app/src/main/java/com/fotolapor/poc/report/ReportHomeActivity.kt`), onboarding sebelum dashboard.
- Navigasi bawah: `bottom-nav-home`, `bottom-nav-projects`, `bottom-nav-camera`, `bottom-nav-templates`, `bottom-nav-settings`.
- Beranda: proyek aktif (`active-project`), daftar proyek (`project-open-*`), kartu “Mulai laporan lapangan” + `dashboard-create-report`, tombol kamera kontekstual (`dashboard-capture`), “Lihat semua laporan”, Template, Pengaturan, catatan penyimpanan lokal.
- Proyek: `project-list-title`, kartu proyek + jumlah laporan, arsip/pulihkan.
- Laporan: daftar laporan, status DRAFT, laporan aktif, lanjutkan, detail/preview.
- Tidak ada angka/statistik dashboard pada source; konsep tidak menampilkan statistik fiktif.

## Perbedaan nyata konsep

| Aspek | HOME_A | HOME_B |
|---|---|---|
| Arsitektur informasi | Aksi lapangan dulu: hero CTA + pekerjaan terakhir + quick actions + aktivitas | Workspace dulu: proyek aktif + panel laporan aktif + daftar laporan |
| Komposisi | Satu hero emerald besar, kartu ringkas, 3 tile aksi | Tanpa hero; switcher proyek, panel laporan padat, list dominan dengan date bands |
| CTA utama | “Buat laporan” + “Ambil foto” sejajar di hero | “Lanjutkan laporan” di panel aktif; “Buat laporan baru” di bawah list |
| Kamera | Tile aksi + nav kamera | Aksi sekunder di panel aktif + nav kamera |
| Fokus pengguna | Mulai pekerjaan baru di lapangan | Melanjutkan/mengelola laporan per proyek |
| Navigasi bawah | Sama (standar app) | Sama (standar app) |

## Kelemahan / keputusan owner

1. HOME_A menduplikasi laporan yang sama di “Pekerjaan terakhir” dan “Aktivitas” — apakah perlu satu kartu resume saja?
2. HOME_B lebih padat; apakah “Lihat PDF” pantas di level Beranda atau hanya di detail laporan?
3. HOME_B menghapus hero besar; apakah identitas visual emerald tetap cukup kuat?
4. Apakah kamera harus selalu terlihat di nav, atau hanya kontekstual pada laporan aktif?
5. Nama laporan pada konsep adalah **DATA CONTOH** (ditandai di frame), bukan data nyata.

## Bukti

- `home-a.png`, `home-b.png` (render frame)
- `home-concepts-page.png` (kedua frame sejajar)
- `redesign-gui-window.png` (window GUI; layer panel + property panel membuktikan komponen editable)
- `redesign-structure.json` (node tree)
- `FotoLapor-Full-App-Redesign.figcraft` (native, tersimpan & dibuka ulang: 118 node, 2 frame 390×844)

## Catatan MCP

Attached mode aktif pada `127.0.0.1:43123`; dokumen dibuat/diedit lewat MCP (`figcraft-cli mcp --attach`) dan perubahan terlihat langsung di GUI. Sesi chat OMP ini belum memuat tool `figcraft` karena MCP dibaca saat startup; restart sesi diperlukan untuk tool native di chat. Ini bukan headless.
