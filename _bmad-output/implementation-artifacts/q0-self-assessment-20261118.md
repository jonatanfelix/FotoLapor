# Q0 Reference Self-Assessment — 4 keluarga layout (2026-11-18)

Status: **SELF-ASSESSMENT, bukan owner sign-off**. Tidak ada panel independen atau aset Canva; dokumen ini menilai PDF aktual terhadap brief struktur di paket (`11_DESIGN_SYSTEM_AND_TEMPLATE_GRAMMAR.md`) dan menandai deviasi.

## Bukti yang dinilai

| Keluarga | PDF | Raster |
|---|---|---|
| WH Inspeksi | `evidence/inspection/hero/hero.pdf` | `hero/page-1.png` |
| AC Servis | `evidence/ac/ac-service/ac-service.pdf` (dengan field) | `ac-service/page-1.png`, `page-2.png` |
| SV Sales | `evidence/sales/sales-visit/sales-visit.pdf` | `sales-visit/page-1.png` |
| CP Progres | `evidence/progress/project-progress/project-progress.pdf` | `project-progress/page-1.png` |

Tambahan: multi-pair AC (`evidence/ac-multi-pair/`), timeline kustom (`evidence/custom-timeline/`), grayscale (`evidence/print-proof/`).

## Hasil per kriteria brief

| Kriteria | WH | AC | SV | CP |
|---|---|---|---|---|
| Topologi berbeda antar keluarga | masthead+checklist+hero/pair | unit+pair+proses+tindakan/uji | ringkasan+hero/rail | periode+timeline tanggal+grid |
| Hubungan bukti | area/finding → hero+pair | pair sebelum/sesudah + proses | bukti kunjungan hero+rail | per tanggal capture |
| Empty/split policy | 0 foto tanpa heading menggantung; case 3/10/30/300 diuji | pair kosong ringkas "Belum tersedia"; 2 halaman saat field panjang | 0 foto tanpa heading bukti; baris tabel kosong dihapus | heading tanggal selalu membawa foto (uji 30 foto) |
| Footer setiap halaman | ya | ya | ya | ya |
| Data contoh vs nyata | sample hanya sampleData | sample hanya sampleData | sample hanya sampleData | angka 65%/80% hanya sampleData |
| Kontras teks | unit ≥4.5 | unit ≥4.5 | unit ≥4.5 | unit ≥4.5 |

## Deviasi terhadap brief (jujur)

1. **RF-WH** — ringkasan temuan (ID/Area/Tingkat/Tindakan) **dan tabel temuan berulang** (banyak baris) kini tampil. Gaya masih tabel, belum kartu per area seperti brief. → PARTIAL (gaya visual).
2. **RF-AC pairId** — kolom `pairId` (DB v10) + UI "Pasangkan Foto"/"Lepaskan Pasangan" + grouping planner; pasangan stabil setelah reorder/restart. → DONE.
3. **RF-SV action table + due date** — sebagian: field Tujuan/Hasil/Tindak lanjut/Tenggat kini tersedia dan tampil di tabel PDF; belum ada tabel aksi terpisah dengan PIC. → PARTIAL.
4. **RF-CP** — field Area/Capaian/Hambatan/Rencana kini tersedia dan tampil; timeline memakai capture-date foto, bukan tanggal area; persentase hanya data contoh. → PARTIAL.
5. **Blind panel & Canva blind review** tidak dijalankan; tidak ada aset referensi. → BLOCKED.
6. **Cetak fisik/grayscale densitas** hanya raster grayscale emulator. → PARTIAL.

## Penilaian

- Secara struktur, empat keluarga **berbeda secara visual dan informasional** dan dapat dibedakan tanpa membaca nama template (masthead/checklist vs pair vs hero/rail vs periode/timeline).
- Kualitas tipografi dan bukti foto sudah jauh di atas baseline (baseline: 1 kolom, halaman 2 orphan).
- Brief Q0 belum bisa ditutup sebagai "approved" karena deviasi 1–6 dan tidak ada owner/panel.

## Kondisi untuk menutup Q0

1. Owner/panel menilai PDF first/middle/last + sheet all-pages (termasuk grayscale).
2. Deviasi 1–4 diputuskan: diterima sebagai batas MVP atau diimplementasikan.
3. Blind review Canva dijalankan dengan aset referensi nyata.
