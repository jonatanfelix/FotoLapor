# HOME_C — Node Changelog

Dokumen sumber: `figcraft-mcp-test/FotoLapor-Full-App-Redesign.figcraft`
Backup: `home-c-revision/backup/source-before-home-c-revision.figcraft`
Dokumen revisi: `home-c-revision/FotoLapor-Full-App-Redesign-HOME-C-Revision.figcraft`
All changes via attached MCP (`figcraft-cli mcp --attach 43123`), readback with `get_node`/`inspect_document`.

## EMPTY (frame 321)

| Node | Perubahan | Alasan | Readback |
|---|---|---|---|
| 327 | `project meta` → `Palembang · Belum ada laporan` | fixture 0 laporan | OK |
| 334 | title → `Buat laporan pertama` | fokus state kosong | OK |
| 335 | body → `Pilih template dan isi detail pekerjaan sebelum mengambil foto.` | teks wajib | OK |
| 331/332 | height 224 → 288 | ruang CTA sekunder | OK |
| 338 | y 206→260; teks kamera lebih pendek | hindari redundansi | OK |
| new 529/531 | tombol `Lihat template` | secondary action wajib | created |
| deleted 339,468,526 | hint, 3 langkah, kartu shortcut | duplikasi instruksi | deleted |

## ACTIVE_SINGLE (frame 352, renamed)

| Node | Perubahan | Alasan | Readback |
|---|---|---|---|
| 352 | name `HOME_C_ACTIVE` → `HOME_C_ACTIVE_SINGLE` | penamaan state | OK |
| 358 | meta → `1 laporan` | fixture 1 laporan | OK |
| 362/363 | height 256→274 | baris Petugas terpisah | OK |
| 371 | value → `29 Okt 2026` | pisahkan tanggal | OK |
| new 532/533 | label `Petugas`, value `Budi Santoso` | metadata terpisah | created |
| 372/373/375/377 | rule/CTA/camera/target digeser; target → `Foto akan ditambahkan ke Inspeksi Gudang A` | kamera jelas | OK |
| deleted 378,379,385,467 | section Laporan lain, 2 baris, link Semua laporan | tidak ada laporan lain | deleted |
| new 534 | catatan satu laporan | menjelaskan whitespace | created |

## MULTIPLE (frame 469)

| Node | Perubahan | Alasan | Readback |
|---|---|---|---|
| 475 | meta → `3 laporan · 1 konteks aktif` | semantik konteks | OK |
| 490 | section → `LAPORAN LAIN · 2` | Opsi A, hindari duplikasi | OK |
| 491 | deleted ringkasan `1 aktif · 2 draft` | ambigu | deleted |
| 492 | deleted baris aktif duplikat | aktif sudah di strip | deleted |
| 497/503 | y → 266/330 | reflow list | OK |
| 509 | hint → konteks kamera & lanjutan | kejelasan | OK |

## NO_PROJECT (new frame 535)

| Node | Isi |
|---|---|
| 535 | frame `HOME_C_NO_PROJECT` 390×844 |
| 545/546 | primary `Buat proyek` |
| 547/549 | secondary `Jelajahi template` |
| header | brand + tagline, tanpa project/report/camera |

## STRESS (new frame 564)

`HOME_C_STRESS_LONG_TEXT` — judul proyek dan laporan panjang, kartu lebih tinggi, nav ditambahkan. Baseline wrapping saja; font scaling 200% NOT_EXECUTED.

## VISUAL_SYSTEM_V2 (same revision)

| Node / area | Perubahan | Alasan | Readback |
|---|---|---|---|
| styles | 7 paint + 10 text native styles created | design system, not one-off fills | 17 styles |
| 357/367/335/368/377/374/366/398 + roles | text styles applied; type scale raised | no 7–9 px body; consistent hierarchy | applied 125 text nodes |
| all visible paint nodes | paint styles applied by token color | repeatable palette | 237 fill slots |
| chip frames | `DATA CONTOH` width 74 → 90 (x 276) | 10.5 px status no longer wraps | render |
| 529/331/332 | secondary `Lihat template` height 44 → 48; panel 292 | touch target | 48 high |
| 547/549 | secondary `Jelajahi template` height → 48 | touch target | 48 high |
| 469 Ganti | height 44 → 48 | touch target | 48 high |
| 500/501, 506/507 | `Aktifkan` 64×26 → 72×48 | touch target; row still 58 | 72×48 |
| new 606 | `HOME_C_ACTIVE_360` 360×800 | phone-width baseline | render |
| annotations | scroll/sticky/nav policy + style note | prevent ambiguity | FigCraft text |

Font scaling 200% remains NOT_EXECUTED.
