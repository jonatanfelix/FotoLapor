# HOME_C — Contextual Field Workspace (Owner Review)

Status: **REVISE COMPLETE — AWAITING_OWNER_REVIEW**. Tidak ada coding Kotlin/DB/PDF.

## File & frame

- Dokumen: `C:\Users\jonatan\Documents\FotoLapor-overnight\figcraft-mcp-test\FotoLapor-Full-App-Redesign.figcraft`
- 269 node, 51.796 byte, 5 frame 390×844; dibuka ulang `dirty:false`.
- `HOME_C_EMPTY` — frame id **321**
- `HOME_C_ACTIVE` — frame id **352**
- `HOME_C_MULTIPLE` — frame id **469**
- Konsep A/B lama tetap ada sebagai pembanding (id 2, 56).

## Keputusan arsitektur

1. **Kamera kontekstual**, bukan aksi global. Bottom nav menjadi: Beranda · Proyek · Laporan · Template · Pengaturan (tanpa FAB kamera).
2. Kamera hanya muncul di laporan aktif dengan teks tujuan eksplisit: “Tujuan: Inspeksi Gudang A” / “Kamera & lanjutan mengikuti laporan aktif ini.”
3. **Tidak ada “Lihat PDF/Pratinjau” pada Draft di Beranda.** Aksi utama hanya “Lanjutkan laporan”; ekspor/preview menjadi urusan detail laporan.
4. **Satu konteks laporan aktif** ditampilkan sekali; daftar “Laporan lain” mengecualikan laporan aktif.
5. State MULTIPLE memakai **strip konteks** + daftar pemilih laporan, bukan kartu besar berulang.
6. Empty state menampilkan satu panel aksi + shortcut Template; tidak ada angka/statistik fiktif.

## Perbedaan state

| State | Struktur | Aksi utama |
|---|---|---|
| EMPTY (321) | Panel “Belum ada laporan aktif” + langkah 1-2-3 + shortcut Template | Buat laporan |
| ACTIVE (352) | Kartu konteks laporan aktif + “Laporan lain” + Semua laporan | Lanjutkan laporan / Ambil foto |
| MULTIPLE (469) | Strip konteks aktif + daftar SEMUA LAPORAN dengan status + Aktifkan | Lanjutkan / pilih laporan aktif |

## Data contoh (konsisten)

Gudang A · Palembang; Inspeksi Gudang A; template Inspeksi Gudang; 29 Okt 2026; Budi Santoso; status DRAFT; 3 laporan · 1 aktif. Semua frame ditandai **DATA CONTOH**.

## Keterbacaan & tap target (design-level)

- Tombol utama 48 px; teks tombol dipusatkan vertikal dengan offset label eksplisit (diperbaiki setelah review owner). Kamerakontekstual 44–48 px; Ganti 48 px.
- Baris laporan 58 px; aksi “Aktifkan” berada di dalam baris yang dapat diketuk.
- Metadata dinaikkan ke 9,5–10,5; nav 9; body 10,5. Ini desain px, bukan klaim sp Android.
- `textAutoResize: height` pada text; belum ada simulasi font scaling runtime — perlu tes Compose/Android nanti.

## Bukti

- `home-c-empty.png`, `home-c-active.png`, `home-c-multiple.png`
- `home-c-all.png` (tiga state sejajar)
- `redesign-gui-window.png` (GUI + layer/property panel)
- `redesign-structure.json`, `FotoLapor-Full-App-Redesign.figcraft`

## Keputusan owner yang diminta

1. Setujui penghapusan kamera dari bottom nav dan penambahan item “Laporan”.
2. Setujui bahwa Draft tidak menampilkan ekspor/preview di Beranda.
3. Untuk MULTIPLE: apakah “Aktifkan” per baris cukup, atau perlu radio/selection mode eksplisit?
4. Apakah shortcut Template pada EMPTY dipertahankan?

STOP di sini; tidak lanjut ke Proyek/Kamera/Template/PDF tanpa persetujuan.
