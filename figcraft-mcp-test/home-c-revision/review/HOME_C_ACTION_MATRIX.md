# HOME_C — Action-to-Destination Matrix

| Aksi | Kondisi awal | Tujuan | Perubahan state | Sumber |
|---|---|---|---|---|
| Buat proyek | 0 proyek | Create Project | Proyek baru setelah simpan; lalu aktif | CONFIRMED_IN_SOURCE (`createProject`) |
| Ganti | Ada proyek aktif | Project Picker | Mengganti `selectedProject` secara eksplisit | CONFIRMED_IN_SOURCE (project selection) |
| Buat laporan | Proyek aktif, 0+ laporan | Create Report Flow | Laporan baru terikat ke proyek aktif; tidak mengubah laporan lama | CONFIRMED_IN_SOURCE |
| Lihat template | Semua state | Template Library | Tidak membuat laporan | CONFIRMED_IN_SOURCE (`templatePicker`) |
| Lanjutkan laporan | `activeReportId` valid | Report Detail/Editor | Mempertahankan identitas report | CONFIRMED_IN_SOURCE |
| Ambil foto | `activeReportId` valid | Camera | Foto masuk ke report aktif | CONFIRMED_IN_SOURCE (`cameraReportId = activeReport.id`) |
| Ambil foto tanpa report | Tidak ada report aktif | No camera; arahkan buat/pilih laporan | `cameraNeedsReport = true` (bukan auto-pilih report lain) | CONFIRMED_IN_SOURCE |
| Aktifkan | Laporan tidak aktif | Perubahan konteks laporan | `activeReportId` berubah setelah operasi sukses | CONFIRMED_IN_SOURCE (`select-active-*`), efek UI detailed = UNVERIFIED |
| Ketuk laporan | Laporan ada | Report Detail | Tidak otomatis mengganti konteks aktif kecuali aturan eksplisit | UNVERIFIED (detail vs select-active behavior) |
| Buat laporan baru | Proyek aktif | Create Report Flow | Menambah report; report existing utuh | CONFIRMED_IN_SOURCE |
| Kembali | Detail/Create | Parent screen | State sebelumnya dipertahankan | HISTORICAL/PROPOSED |
