# Emulator Keyboard Setup (FotoLapor_API36)

Emulator: `C:\Android\Sdk\emulator\emulator.exe -avd FotoLapor_API36`

## Changed

`C:\Users\jonatan\.android\avd\FotoLapor_API36.avd\config.ini`

| Key | Value | Effect |
|---|---|---|
| `hw.keyboard` | `yes` | host keyboard types straight into the emulator |
| `hw.ramSize` | `2048` | smaller snapshot reservation (was 4096) |
| `fastboot.forceFastBoot` | `no` | always cold boot |
| `fastboot.forceColdBoot` | `yes` | no quick boot restore |
| `firstboot.saveToLocalSnapshot` | `no` | no new boot snapshot on first start |

Emulator settings (persisted in the AVD data):
- default IME `com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME` (Gboard)
- `settings put secure show_ime_with_hard_keyboard 1` - on-screen keyboard stays available while the host keyboard is active

## Verified on device

- input devices present: `AT Translated Set 2 keyboard`, `qwerty2`
- on-screen keyboard appears on focus: `dumpsys input_method` -> `mInputShown=true`
- typed `fotolapor` in Settings search -> text rendered + Gboard suggestions shown
- typed `Budi Santoso` into FotoLapor `Pengaturan -> Nama petugas` -> field value updated

Screenshots: `docs/v3/evidence/emulator-keyboard-settings.png`, `docs/v3/evidence/emulator-keyboard-app-field.png`

## Using it

- Click the emulator window, then type on the physical keyboard.
- If the soft keyboard should hide while the host keyboard is attached:
  `adb shell settings put secure show_ime_with_hard_keyboard 0`
- Switch input method: `adb shell ime list -s`, then `adb shell ime set <id>`
- Text with spaces through adb: `adb shell input text "Budi%sSantoso"`
