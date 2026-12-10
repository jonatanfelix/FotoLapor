# Log Instalasi Toolchain Android

Tanggal: 2026-11-06. Proyek: `C:\Users\jonatan\Documents\FotoLapor`.

## Prasyarat

- Microsoft OpenJDK `17.0.20.1` LTS terpasang di `C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot\`; `JAVA_HOME` machine sudah mengarah ke sana. `java -version` dan `javac -version` keduanya melaporkan `17.0.20.1`.
- Tidak ada Android SDK/ADB/Emulator pada pemeriksaan awal. Root SDK lokal: `C:\Android\Sdk`.
- Instalasi JDK melalui winget mendaftarkan JDK `bin` pada machine PATH. Android tool paths ditambahkan hanya ke User PATH; tidak ada perubahan manual terhadap machine PATH, fitur Hyper-V, atau konfigurasi virtualisasi Windows.

## Command-line tools

1. Unduh dari URL resmi Google: `https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip`.
2. Ukuran aktual `155,655,386` byte. SHA-256 aktual `90ae805d20434428bffcb699c290860f19bb5f66a67e6b330067e3de801fb04a`, sama dengan checksum yang dipublikasikan Google.
3. Ekstrak ke `C:\Android\Sdk\cmdline-tools\latest`; verifikasi `bin\sdkmanager.bat` ada.
4. `sdkmanager.bat --version` → `22.0`.
5. CLI memberi peringatan bahwa `sdkmanager` deprecated dan menyebut Android CLI sebagai pengganti. `sdkmanager` tetap dipakai karena diminta workflow ini; CLI modern tidak dipakai untuk instalasi/AVD.

## Lisensi dan paket

`sdkmanager.bat --licenses --sdk_root=C:\Android\Sdk` selesai dengan `All SDK package licenses accepted` (8 dari 8 lisensi yang tersedia). Setelah itu:

```text
sdkmanager.bat "platform-tools" "platforms;android-36" "build-tools;35.0.0" "emulator" "system-images;android-36;google_apis;x86_64" --sdk_root=C:\Android\Sdk
```

Hasil `sdkmanager.bat --list_installed --sdk_root=C:\Android\Sdk`:

```text
build-tools;35.0.0                          35.0.0
emulator                                    37.2.12
platform-tools                              37.0.1
platforms;android-36                        2
system-images;android-36;google_apis;x86_64 7
```

Environment scope user diset: `ANDROID_HOME=C:\Android\Sdk`, `ANDROID_SDK_ROOT=C:\Android\Sdk`; user PATH ditambah `platform-tools`, `emulator`, `cmdline-tools\latest\bin`.

## Akselerasi dan AVD

`emulator -accel-check` menghasilkan:

```text
accel:
0
WHPX(10.0.26200) is installed and usable.
accel
```

AVD dibuat melalui `avdmanager`:

```text
avdmanager create avd --name FotoLapor_API36 --package "system-images;android-36;google_apis;x86_64" --device pixel_2 --sdcard 16G
```

Paket API36 tidak menyertakan `devices.xml`; `avdmanager` mencetak error lookup itu, tetapi mencatat AVD dan `avdmanager list avd` kemudian menampilkan `FotoLapor_API36`, Google APIs, Android 16, x86_64. Emulator startup mengonfirmasi hypervisor, sistem, storage, dan ADB compatibility.

Percobaan awal menetapkan **keduanya** data partition dan SD card ke 16G. Emulator menolak start: tersedia `14133.43 MB`, dibutuhkan `19660.80 MB`. Penyebab: ruang C: habis oleh SD-card image buatan yang tidak diperlukan untuk tes ini. Image SD 16G yang baru dibuat dan kosong dihapus; config AVD memakai data partition internal `16G` dan SD card `1G`. Tidak ada file pengguna yang dihapus. Setelah boot, `df -h /data` melaporkan ukuran `16G`, terpakai `752M`, tersedia `15G`.

Konfigurasi AVD: `C:\Users\jonatan\.android\avd\FotoLapor_API36.avd\config.ini`, Pixel 2 profile, 4,096 MB RAM, 720×1280, kamera depan/belakang virtual, GPS aktif. Emulator `37.2.12` berhasil boot dan restart pada serial aktual `emulator-5554`, API `36`, `sys.boot_completed=1`.

## Verifikasi transfer dan screenshot

- `adb version` → `1.0.41`, platform-tools `37.0.1-15733141`.
- `adb devices -l` menampilkan `emulator-5554` setelah boot.
- DOCX contoh BMAD 4,573 byte di-push ke `/sdcard/Download/FotoLapor-Contoh-Template.docx`; SHA-256 fixture sama dengan file sumber: `AD6C5F7A1C6A6D7D59976E1679FFE54F69DCD7B45F44FCBEE269DCA65B6774A9`.
- Screenshot awal dan setelah restart ada di `test-results/gate-0/emulator-initial.png` dan `test-results/gate-0/emulator-restarted.png`.
- Satu percobaan `adb shell screencap -p /sdcard/...` setelah restart gagal `Operation not permitted`; `adb exec-out screencap -p` berhasil menghasilkan PNG 696,259 byte. Pakai `exec-out` untuk screenshot selanjutnya.
- Emulator diset offline dengan `svc wifi disable`, `svc data disable`, dan `cmd connectivity airplane-mode enable`; `airplane_mode_on=1`, `wifi_on=0`, serta `dumpsys connectivity` melaporkan `Active default network: none`. Log ada di `test-results/gate-0/offline-state.txt`.

## Gradle

`gradlew.bat --version --no-daemon` mengunduh dan menjalankan Gradle Wrapper `8.13` dengan Launcher JVM Microsoft `17.0.20.1`, Windows 11 `10.0.26200` amd64. Gradle global tidak dipasang.
Proses OMP yang sudah berjalan mewarisi PATH sebelum instalasi. Verifikasi command path memuat registry Machine+User secara eksplisit; perintah build memakai `JAVA_HOME\bin`. Fresh terminal akan membaca PATH terbaru.

## Catatan privasi tooling

`android.exe --help` dijalankan sekali saat memeriksa CLI; output menyebut pengumpulan statistik penggunaan dan opsi `--no-metrics`. Tool itu tidak dipakai untuk instalasi paket/AVD; jangan gunakan Android CLI tanpa `--no-metrics`. APK debug final lulus build; `aapt dump permissions` tidak mencantumkan `INTERNET`, dan `aapt dump xmltree` menunjukkan `android:allowBackup=false`. Aplikasi belum memiliki data persisten; aturan Android 12+ device-to-device transfer tetap perlu diuji sebelum produk menyimpan data.

## scrcpy untuk perangkat fisik

- `winget show --id Genymobile.scrcpy --exact` mengidentifikasi publisher Genymobile, versi `5.0.1`, lisensi Apache-2.0, URL installer rilis resmi GitHub, dan SHA-256 `b12a2c4ee8be317422451fc7dcf8ee20a71b5ea7ef9ad73ddd825a25316227a5`.
- `winget install --id Genymobile.scrcpy --exact --scope user --accept-source-agreements --accept-package-agreements --silent` selesai dan melaporkan hash unduhan terverifikasi. Binari ada di `C:\Users\jonatan\AppData\Local\Microsoft\WinGet\Packages\Genymobile.scrcpy_Microsoft.Winget.Source_8wekyb3d8bbwe\scrcpy-win64-v5.0.1\scrcpy.exe`; `scrcpy --version` menghasilkan `5.0.1`.
At the earlier staged-transfer checkpoint, Wireless Debugging was not advertised and the phone had not been installed or launched. This was superseded on 2026-10-24: the user enabled Wireless Debugging, Wi-Fi pairing/connection succeeded, the APK transferred/hash-verified, and both `pm install -r` and `adb install -r --no-streaming --no-incremental` passed over Wi-Fi. Physical Compose UI instrumentation passed, and scrcpy 5.0.1 started its server and renderer over the explicit Wi-Fi serial. Detailed evidence: `test-results/physical-device/install-log.txt` and `test-results/physical-device/test-results.md`.
- Winget memperbarui User PATH; proses shell yang sedang berjalan tidak mewarisinya otomatis. Verifikasi scrcpy berhasil setelah membaca User PATH dan menambahkannya hanya ke proses PowerShell uji, tanpa perubahan PATH sistem.
