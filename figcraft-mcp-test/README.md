# FigCraft MCP Attached Mode — Evidence

Tanggal: 2026-11-18

## Instalasi
- App: `C:\Program Files\ArtCraft\FigCraft\figcraft.exe` — FigCraft 0.18.1
- CLI: `C:\Program Files\ArtCraft\FigCraft\figcraft-cli.exe` — figcraft-cli 0.18.1
- Host: OMP 18.20.3, config `C:\Users\jonatan\.omp\agent\mcp.json` (backup: `mcp.json.bak-figcraft`)

## Control channel
- FigCraft GUI dijalankan dengan: `figcraft --control 43123 --automation-read-root <dir> --automation-write-root <dir>`
- Hanya loopback `127.0.0.1:43123`.
- MCP: `figcraft-cli mcp --attach 43123`

## Hasil uji
- Frame id 2: `FotoLapor MCP Test` 390×844.
- Teks id 3: `FigCraft Live Connection`.
- Tombol frame id 4: fill `#0F7B5A`, radius 14; label id 5.
- Update label id 5: `Buat Laporan` → `Mulai Laporan` (node id sama).
- `inspect_document`/`get_node` membaca struktur dan id.
- Simpan: `FotoLapor-MCP-Test.figcraft` (8.914 byte); `figcraft-cli info` membaca 5 node, frame 390×844; `open_file` mengembalikan `dirty: false`.
- OMP host memanggil tool MCP `inspect_document` → `TOOL_OK`.

## Bukti
- `gui-window.png`: window screenshot via MCP (`screenshot window:true`) — frame + tombol terlihat, label "Mulai Laporan".
- `frame-render.png`: render frame id 2.
- `node-structure.json`: hasil inspect_document.
- `mcp-tools.json`: daftar tool MCP (16 tool).

## Catatan
- Sesi OMP yang sedang berjalan perlu restart agar tool `figcraft` muncul di toolset; integrasi host diverifikasi lewat proses OMP terpisah.
- Dokumen FigCraft milik pengguna (instance lain) tidak disentuh.
