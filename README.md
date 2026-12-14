# FotoLapor

<img src="docs/readme/fotolapor-banner.svg" alt="FotoLapor: dokumentasi pekerjaan lapangan dari foto ke PDF" width="860">

**Foto pekerjaan, langsung jadi laporan PDF.** Buat dokumentasi servis, instalasi, atau inspeksi di Android tanpa memindahkan foto satu-satu ke Word.

[**Lihat contoh PDF**](docs/readme/contoh-laporan.pdf) · [Coba di Android](#coba-di-android) · [Kontribusi](CONTRIBUTING.md)

## Dari lapangan ke laporan

Misalnya, untuk **servis AC**, pilih preset **Servis AC**. Masukkan foto ke tahap **Kondisi unit → Perawatan → Pemeriksaan akhir**. Tambahkan keterangan seperlunya, pilih grid, lalu lihat dan bagikan PDF.

<p>
  <img src="docs/readme/atur-foto.png" alt="Layar FotoLapor untuk mengurutkan foto, memilih tahap pekerjaan, dan menulis keterangan" width="240">
  <img src="docs/readme/hasil-pdf.png" alt="Halaman PDF FotoLapor berisi dua foto uji, watermark, dan keterangan Filter unit" width="300">
</p>

*Layar aplikasi dan hasil PDF asli dari uji emulator, memakai foto sintetis.*

- **Mulai dari mana saja.** Kamera, Foto, dan Laporan masuk ke alur pembuatan yang sama.
- **Atur sebelum ekspor.** Ubah tahap, urutan foto, keterangan, dan tata letak di Android. Lihat hasilnya sebelum dibagikan.
- **Beri konteks pada foto.** Watermark bisa menampilkan waktu, identitas profil, dan lokasi saat tersedia. SHA-256 membantu memeriksa perubahan pada file, bukan membuktikan identitas atau lokasi.

Laporan diproses di perangkat. Cek isi PDF sebelum memilih tujuan berbagi. Lihat [catatan privasi](PRIVACY.md).

## Coba di Android

**Beta pengembangan · Android 7+ · Belum dirilis di Play Store**

Buka proyek di Android Studio dengan **JDK 17** dan **Android SDK Platform 36**, lalu jalankan di emulator atau perangkat Android. Untuk build dan unit test lewat terminal di Windows:

```powershell
# Windows
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`. Build pertama perlu akses ke repositori dependency Gradle. Atur lokasi SDK lewat Android Studio atau `ANDROID_HOME`.

## Ikut mengembangkan

Mulai dari [panduan kontribusi](CONTRIBUTING.md) atau [panduan QA](docs/ui-audit/REFINEMENT-III-QC.md). Untuk temuan sensitif, ikuti [panduan pelaporan keamanan](SECURITY.md).

Apache 2.0 dipilih untuk paket source rilis yang sedang disiapkan. Branch ini adalah snapshot QA, bukan rilis open source final. Lihat [catatan lisensi dan aset](THIRD_PARTY.md).
