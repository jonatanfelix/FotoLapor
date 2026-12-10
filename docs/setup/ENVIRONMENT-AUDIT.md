# Audit Lingkungan Pengembangan FotoLapor

Tanggal audit awal yang dipertahankan: 2026-11-06. Checkpoint bukti terbaru berasal dari run berlabel `template-review-20261106`; host/device timestamps pada setiap hasil tidak dinormalisasi. Root proyek terverifikasi: `C:\Users\jonatan\Documents\FotoLapor`.

Status toolchain: JDK/SDK/Gradle/ADB/AVD tersedia. Gate 0 PASS pada API36 AVD dan POC APK terkini terpasang/berjalan pada Infinix API33. App APK unchanged: 11.585.900 byte, SHA-256 `879a8e6cf2e97b66141af0f9ec48093029ff348930b60112f64e7e6995834b12`. Latest AndroidTest APK 1.235.647 byte, SHA-256 `E2DB397F1815BC61F52103C34A2558AF1D317E6577C8BF854875F829055D9295`. Latest AndroidTest build successful; JVM XML reports 43/43; latest offline API36 full instrumentation 35/35 in 104.393 s, including aggregate rejection and exact-boundary acceptance. Focused exact-boundary reruns explicitly targeted API33/API36 and passed 1/1 in 75.614/40.360 s; evidence: `test-results/gate-2/template-review-20261106/android-aggregate-exact-boundary-evidence.md`. Physical offline and product report/camera UI remain NOT TESTED/NOT IMPLEMENTED.

## Sistem

| Komponen | Hasil aktual | Status |
|---|---|---|
| Windows | Windows 11 Pro, versi/build `10.0.26200` / `26200` | PASS |
| Arsitektur | x64 | PASS |
| CPU | Intel Core i5-12400F, 6 core / 12 logical processor | PASS |
| RAM fisik | 34,130,747,392 byte (sekitar 32 GiB) | PASS |
| Ruang C: | `36,767,387,648` byte saat audit awal; `25,377,116,160` byte setelah setup SDK dan AVD | PASS |
| PowerShell | `5.1.26100.9711` | PASS |
| Virtualisasi Windows | Hypervisor terdeteksi; `emulator -accel-check` menghasilkan `WHPX(10.0.26200) is installed and usable`; emulator melaporkan `hasCompatibleHypervisor: Ok` dan boot sukses. WMI sebelumnya melaporkan `VirtualizationFirmware=False` dan `SLAT=False`, tetapi uji operasional WHPX membuktikan akselerasi CPU tersedia. | PASS |
| Windows Hypervisor Platform / Hyper-V | WHPX operasional dari emulator. Query fitur Windows online gagal karena akses elevasi tidak tersedia; tidak ada fitur OS yang diubah. | PASS OPERASIONAL |

Bukti perintah: `Get-ComputerInfo`, `systeminfo`, query WMI CPU/virtualization, `emulator -accel-check`, dan log startup AVD. Tidak ada perubahan fitur Windows.

## Toolchain

| Komponen | Versi / lokasi | Status |
|---|---|---|
| Git | `2.51.2.windows.1` | PASS |
| Node.js | `v24.11.0` | PASS |
| npm / npx | `11.6.1` | PASS |
| Python | `3.12.9` | PASS |
| uv | `0.11.25` | PASS |
| Bun | `1.4.3` | PASS |
| OMP | `18.12.6`, `C:\Users\jonatan\.bun\bin\omp.exe` | PASS |
| scrcpy | Genymobile `5.0.1`, user-scoped Winget install di `%LOCALAPPDATA%\Microsoft\WinGet\Packages\Genymobile.scrcpy_Microsoft.Winget.Source_8wekyb3d8bbwe\scrcpy-win64-v5.0.1\scrcpy.exe`; SHA-256 diverifikasi oleh Winget | PASS INSTALLED; authorized-device server push stalled |
| JDK | Microsoft OpenJDK `17.0.20.1` LTS, `C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot\` | PASS |
| `JAVA_HOME` | `C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot\` (machine environment) | PASS |
| Android SDK | Root `C:\Android\Sdk`; command-line tools `22.0` di `cmdline-tools\latest\bin` | PASS |
| Platform Tools / ADB | `37.0.1` / ADB `1.0.41`, build `37.0.1-15733141`; `C:\Android\Sdk\platform-tools\adb.exe` | PASS TOOL; handset enumerates `device`, but large-file sync stalls |
| Android platform / Build Tools | `platforms;android-36` revision `2`; `build-tools;35.0.0` | PASS |
| Emulator / system image | Emulator `37.2.12`; `system-images;android-36;google_apis;x86_64` revision `7` | PASS |
| AVD | `FotoLapor_API36`, Pixel 2 profile, API36 / x86_64, RAM4096MB, 720×1280, data partition16G, SD card1G; `C:\Users\jonatan\.android\avd\FotoLapor_API36.avd` | PASS |
| Emulator boot/restart | Serial `emulator-5554`; `sys.boot_completed=1`, API `36`, restart berhasil; `/data` berkapasitas `16G` dengan `15G` tersedia setelah boot. | PASS |
| Android SDK environment | `ANDROID_HOME` dan `ANDROID_SDK_ROOT` di scope user menunjuk `C:\Android\Sdk`; user PATH memuat `platform-tools`, `emulator`, dan `cmdline-tools\latest\bin`. | PASS |
| Gradle Wrapper | Wrapper `8.13` berjalan pada Microsoft JDK `17.0.20.1`; Gradle sistem tidak ditemukan dan tidak diperlukan. | PASS |

`sdkmanager.bat --list_installed --sdk_root=C:\Android\Sdk` mengonfirmasi platform-tools `37.0.1`, platform API36 revision2, Build Tools `35.0.0`, Emulator `37.2.12`, dan Google APIs x86_64 image revision7. `emulator -accel-check` menghasilkan `WHPX(10.0.26200) is installed and usable`. `adb version` menghasilkan `Android Debug Bridge version 1.0.41` / `37.0.1-15733141`. `gradlew.bat --version --no-daemon` menghasilkan Gradle `8.13` dan Launcher JVM Microsoft `17.0.20.1`. AVD terdaftar, boot, restart, dan ADB file push berhasil; perintah, screenshot, dan transfer DOCX dicatat di `test-results/gate-0/`.
Proses OMP yang sudah berjalan mewarisi PATH sebelum instalasi JDK/SDK. PATH efektif setelah menggabungkan registry Machine+User memetakan semua binari Android dan `java`/`javac`; log verifikasi ada di `test-results/gate-0/command-paths.txt`. Perintah Gradle dijalankan dengan `JAVA_HOME\bin` ditambahkan secara eksplisit. PATH machine tidak diubah untuk masalah ini; terminal baru akan membaca registry terbaru.
Emulator headless `-gpu auto` memakai renderer SwiftShader/OpenGL ES 3.0; WHPX CPU acceleration tetap aktif. Ini bukan uji performa GPU.
Host and AVD clocks both reported `2026-10-24T19:09:20+07:00`; orchestration date is `2026-11-06`. No clock change was made. Benchmark duration uses `elapsedRealtime`; use fixed dummy timestamps, not device wall-clock, for this POC.

## BMAD dan OMP

- BMAD Method `6.12.4`; modul `core` dan `bmm`; konfigurasi IDE terpasang menyebut `codex`.
- OMP `18.12.6`; `omp skill list` benar-benar menampilkan `bmad-build`, `bmad-agent-dev`, `bmad-architecture`, dan skill BMAD lain.
- Skill `.agents/skills/bmad-build` dan renderer `_bmad/scripts/render_skill.py` tersedia. Pada 2026-10-25, invokasi render yang diwajibkan berhenti dengan `generation output hash mismatch` pada file hasil lama `_bmad/render/bmad-build/fotolapor-bd59a1a4ff22/803b09abaee65c05bb9d/step-01-clarify-and-route.md`: manifest mengharapkan SHA-256 `5081d72801ff17599445d0ee40e94aa4d3666172d16d2f077787482a7a536478`, sedangkan file aktual `b54142a3a28532a4ba6b232a97bcbe60add6340d6044ce797826a245deee8dc3`; SHA-256 sumber skill `1e8095b08e9e9c57d9b24678b524e07d0b6bbb5af72ba213622f12a1c7d909cc`. Tidak ada step workflow dijalankan dan file lama tidak ditimpa.
- `_bmad-output` tetap menjadi source of truth. `skill://bmad-build` tidak dikenali resolver runtime; OMP melihat skill yang terpasang, tetapi workflow baru tidak dapat dimulai dengan aman sebelum mismatch ditinjau. Status gate BMAD dicatat di artefak proyek, bukan dilaporkan otomatis OMP.

## Status proyek setelah verifikasi

- Baseline awal tidak memiliki proyek Android/Gradle; aplikasi `com.fotolapor.poc` tetap bounded Gate 2 POC, bukan produk MVP. Latest debug APK: 11.585.900 byte, SHA-256 `879a8e6cf2e97b66141af0f9ec48093029ff348930b60112f64e7e6995834b12`; package minSdk24/targetSdk36/debug-signed; installed `base.apk` pada handset hash cocok byte-for-byte. Manifest evidence tetap menunjukkan no `INTERNET` permission dan `allowBackup=false`. Bukti build/install terkini ada di `test-results/gate-2/template-review-20261106/` dan `test-results/physical-device/template-review-20261106/`.
- API36 AVD JVM reports terbaru: 33 DOCX importer + 6 layout + 4 template-store = 43, zero failures/errors/skips. Latest full instrumentation `OK (35 tests)` in 104.393 s on explicit `emulator-5554` with airplane mode active and Wi-Fi disabled; includes exact-32-MiB media acceptance and >32 MiB rejection plus XML/image/package caps, XML node/depth, DTD/no-disk-read, external TargetMode, STORED gap and expansion-ratio regressions. Latest focused exact-boundary rerun on API36 passed 1/1 in 40.360 s. Logs: `test-results/gate-2/template-review-20261106/android-aggregate-exact-boundary-api36-full.log`, `...api36-reverified.log`, and identity-verification log; JVM reports remain under `app/build/test-results/testDebugUnitTest/`.
- Offline BMAD DOCX + 20 JPEG sintetis pada API36 menghasilkan PDF 9 halaman/154.876 byte; semua halaman dibuka `PdfRenderer`, footer mask nol mismatch, sembilan halaman ditinjau manual. Latest all-page review/PDF: `test-results/gate-2/api36-regression-20261106/twenty-photo-evidence/gate2-evidence-29428090/`. Benchmark PSS adalah dua sample, bukan continuous peak.
- Gate 1 `approved_with_conditions`; Gate 2 formal `in_progress`; Gate 3–6 belum dimulai. Manual offline API36 SAF UI flow sekarang membuktikan BMAD DOCX pilih → review/preview → explicit save → cold reopen untuk schema-v1 POC template, tanpa membuat PDF atau mengimpor foto nyata melalui UI. Current app/test dependency license graph audit dicatat di `docs/setup/DEPENDENCY-LICENSE-AUDIT.md`. Product story Epic 1/2 tetap backlog; sprint/artifact authority ada di `_bmad-output/implementation-artifacts/sprint-status.yaml`.
- `scrcpy 5.0.1` terinstal. SDK dan scrcpy sama-sama membawa ADB `37.0.1-15733141`. USB: file kecil/hash lulus, tetapi push APK 11.467.716 byte timeout 60 detik lalu shell/logcat stall; belum ada bukti penyebab kabel/port/adbd. Wireless Debugging pairing/connection pada LAN tepercaya berhasil; transfer/hash/install APK dan UI smoke dilanjutkan via Wi-Fi. Infinix memakai Microsoft WinUSB, PnP `OK`; tidak ada perubahan driver atau keamanan Android. Rincian: `test-results/physical-device/adb-root-cause-20261024.md`.
- Kandidat POI/poi-tl/docx4j hanya diuji pada build debug sementara; detail dan APK delta ada di `docs/setup/COMPATIBILITY-MATRIX.md`. Semua dependency/minSdk/packaging probes sudah dibersihkan dari app source; tidak ada kandidat di product APK.
- Physical API33: current Infinix X6528B Android 13 received the 11.585.900-byte APK over authorized Wi-Fi ADB; installed package hash matches host exactly. Current POC import/review/save/reopen and template-navigation UI instrumentation each passed 1/1; unknown-token rejection through local SAF fixture is captured. No handset connectivity changed. Physical offline remains NOT TESTED; product camera/report/export remains NOT IMPLEMENTED. Evidence: `test-results/physical-device/template-review-20261106/test-results.md`; prior physical engine-only PDF/stress records remain separate under `test-results/physical-device/test-results.md` and `gate2-poc-infinix-20261024/`.

## Catatan keamanan/telemetri tooling

`android.exe --help` dijalankan sekali saat memeriksa CLI; output menyatakan Android CLI mengumpulkan statistik penggunaan perintah dan menyarankan `--no-metrics`. CLI itu tidak dipakai untuk instalasi paket/AVD selanjutnya; perintah SDK Manager yang diminta spec dipakai untuk instalasi. Jangan gunakan Android CLI tanpa `--no-metrics`.
