# Keputusan Engine PDF: LayoutPlan Native vs pdfme — 2026-11-18

Status: **PROPOSED (belum ada migrasi; butuh keputusan/approval sebelum perubahan besar).**

## Bukti native LayoutPlan (dijalankan)

| Kriteria | Bukti aktual |
|---|---|
| PDF nyata | 0/3/10/30/300 foto + caption panjang diekspor di emulator |
| Pagination | 3 foto=1 hal, 10=2, 30=5, 300 diuji; tanpa halaman orphan kata tunggal |
| Kualitas visual | Hierarki judul/section/metadata, checklist berwarna, grid 3/2 kolom, caption, footer tiap halaman |
| Paritas preview↔PDF | Ink PDF 0.231 vs Preview 0.262 (diff 0.031), raster tersimpan |
| Offline | Tidak ada jaringan; renderer Android Canvas + `PdfDocument` |
| Dependency | Tidak ada library PDF/JS baru |
| Data safety | LayoutPlan murni turunan; foto asli tidak diubah (sha256 diverifikasi) |

## pdfme (status: NOT_EXECUTED)

Belum ada POC sebanding. Fakta yang perlu diverifikasi sebelum dipakai:
- pdfme berbasis JavaScript; di Android butuh WebView/JS bundle offline (APK + RAM + startup).
- Kualitas tipografi/pagination bergantung engine JS, bukan pipeline native yang sudah teruji.
- Integrasi berarti render PDF di sisi klien via WebView; perlu uji memori 300 foto dan kegagalan proses.
- Editability: schema JSON pdfme bisa menjadi keunggulan untuk layout absolut pengguna.

## Keputusan sekarang

**Pertahankan native LayoutPlan** untuk MVP karena: bukti aktual lengkap, offline murni, nol dependency baru, dan paritas preview/PDF terukur. pdfme tetap kandidat hanya jika muncul kebutuhan yang tidak tercakup (mis. kanvas absolut bebas), dan hanya setelah POC sebanding + approval.

## Kondisi yang membalik keputusan

1. Pengguna menuntut layout absolut bebas (drag bebas) yang tidak bisa dimodelkan blok LayoutPlan.
2. POC pdfme di WebView offline menunjukkan waktu ekspor ≤ native pada 300 foto, RAM ≤ native, dan PDF lebih baik tanpa menambah crash.
3. Ada bug native yang tidak bisa diperbaiki tanpa rewrite.

## Risiko keputusan sekarang

- Skema blok terbatas dibanding kanvas bebas → dibatasi oleh requirement Free (template sederhana) dan revisi template immutable.
- Investasi lanjutan di renderer native (bukan investasi salah, tetapi mengunci arah).

## POC-B pdfme — hasil aktual (2026-11-18)

Lingkungan: Node v24.11.0, `@pdfme/generator` + `@pdfme/schemas` (42 paket, 12 s install), font Segoe UI (POC lokal; **tidak layak distribusi**).

Fixture: 3 gambar JPEG (1600×1200) sintetis, judul, metadata, tabel checklist 3 baris, footer.

Hasil: **1 halaman, 127 ms (Node desktop), 163.819 byte**, raster `evidence/pdfme-poc/poc-page-1.png`.

Temuan:
- Layout absolut mudah, tetapi **tidak ada auto-pagination/flow**: halaman dan posisi harus dihitung manual per foto.
- Watermark per foto tidak otomatis; perlu plugin/komposisi manual.
- Header tabel tampil dengan teks gelap di latar hijau gelap (kontras buruk) meski `headStyles.textColor` diberikan → perlu kalibrasi schema/versi.
- Bundling untuk Android WebView + font aset menambah ukuran APK/RAM dan surface baru; belum diuji di perangkat.
- POC Node tidak sebanding langsung dengan runtime Android WebView; klaim performa Android **tidak** dibuat.

Keputusan tetap: **native LayoutPlan** untuk MVP. pdfme layak dipertimbangkan hanya bila kebutuhan layout absolut bebas menjadi wajib dan POC WebView offline menunjukkan ≤ native (waktu/RAM) dengan watermark/footer setara.

## POC-B Android WebView — hasil aktual (2026-11-18)

Harness: bundle esbuild (3,3 MB) berisi `@pdfme/generator` + schemas (text/image/table) + `pdf-lib`, font **DroidSans.ttf** (AOSP, Apache 2.0 — hanya POC, tidak masuk repo/APK), aset di `files/pdfme-web` emulator.

| Metrik (3 foto, tabel checklist, footer) | Native LayoutPlan | pdfme WebView |
|---|---|---|
| Waktu generate | **290 ms** | 468 ms |
| Ukuran PDF | **144.806 B** | 157.563 B |
| Halaman | 1 | 1 |
| Watermark foto otomatis | Ya | Tidak (tidak diimplementasikan di POC) |
| Footer per halaman | Ya | Manual di template |
| Pagination/flow foto | Ya (hero/timeline/grid) | Tidak (posisi absolut) |
| Aset tambahan | 0 | bundle 3,3 MB + data 3,4 MB + font |
| Dependency runtime | Android PdfDocument | WebView + JS bundle + pdf-lib |

Bukti: `evidence/pdfme-poc-webview/` (PDF, raster, info). Tes harness `PdfmeWebViewPocTest` di-@Ignore agar suite tidak bergantung pada aset yang di-push manual; perintah reproduksi ada di komentar/commit doc.

Kesimpulan: WebView memang bisa offline di emulator, tetapi **lebih lambat, lebih besar, tanpa watermark/flow otomatis**, dan menambah ~6,7 MB aset serta surface WebView. Keputusan native LayoutPlan tetap; syarat pembalikan tidak terpenuhi.
