# Refresh Procedure

1. Ubah kode aplikasi.
2. Identifikasi diagram terdampak lewat tabel di `coverage.md` (modul → diagram).
3. Perbarui node/edge di `.archify/<nama>.json` (jangan mengarang; cek file:line).
4. Jalankan:
```bash
node ~/.agents/skills/archify/bin/archify.mjs finalize architecture .archify/master.architecture.json diagrams/00-master.html --quality showcase --json
# ulangi untuk tipe lain sesuai manifest.json
```
5. Jika gate gagal, baca diagnostics dan perbaiki; jangan menimpa HTML lama sampai PASS.
6. Buka `index.html` untuk verifikasi manual.

Catatan: live preview Archify hanya memantau JSON, bukan source code. Perubahan source wajib analisis ulang manual.