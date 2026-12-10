# Camera and photo workflow

Camera is the daily product, not a dashboard. Portrait-first; clear active report at top, viewfinder dominates, flash if supported, tap focus/pinch zoom, shutter ~76dp, thumbnail left and Report right, optional category only if template needs it. Watermark overlay tap opens a sheet; style presets Minimal, Professional, Field evidence, Company brand are proposals, not required all at once. First ship readable date/time/project/name/notes/location and existing corner/opacity, then evaluate extra styles/branding D01. Live preview matches stamped output within defined framing; no fabricated GPS, time or map.

## Source baseline and decisions

`CameraCaptureScreen.kt` uses CameraX PreviewView COMPATIBLE + FILL_CENTER, back camera, `CAPTURE_MODE_MINIMIZE_LATENCY`, `captureInProgress`, lifecycle binding, permission feedback, report-owned watermark; `takePicture` → commitCapturedFile → count and thumbnail. `PhotoRepository` validates JPEG/source, computes SHA-256, moves file, transaction inserts source, location consent, duplicate status; thumbnail derivative separate. Improve only necessary paths. CameraX camera control and ViewPort/UseCaseGroup (R15 docs) can align visible crop; decide whether preview matches full saved sensor image or explicit crop, preserve exact camera output. Existing source may be cropped by CameraX if viewport selected; do not label that as untouched full sensor raw. Capture timestamp at shutter, metadata snapshot and report ID fixed before asynchronous work; update actual capture rotation and device location with timestamp/accuracy and source distinction. Location disabled by default unless existing consent; EXIF consent separate. Do not use location returned by stale async report state. Category and pair context capture when shutter tapped, no repeated chooser; no inferred pair based on sequence.

## Capture state transitions

```
NO_PERMISSION -> permission requested -> PREVIEW_STARTING -> READY
READY -> CAPTURING -> SOURCE_COMMITTING -> SOURCE_SAVED_PENDING_SEAL
                 -> CAPTURE_FAILED (retry; no invalid DB row)
SOURCE_SAVED_PENDING_SEAL -> SEALING -> SEALED -> report layout eligible
                                  -> SEAL_FAILED (retain source; retry)
READY returns after durable source commit; thumbnail/sealing work queued, bounded.
```

Count distinction: "8 foto · 1 diamankan" may show saved total and pending separately; ready layout count only eligible. If final seal policy blocked, report shows exact blocker. Do not silently exclude photo from PDF. UI progress not blocking camera for nonessential work; bounded queue/backpressure if storage/memory limited, clear status. No duplicate accepted capture ID on retry. Last photo review distinct from Report action. No mandatory retake/confirmation on every shot; explicit retake/delete with confirmation if user chooses. Import via existing chooser/scoped storage; preserve original bytes, sourceKind=import, no fabricated capture timestamp. If EXIF unknown show unavailable; orientation aware decode.

## Failure and recovery matrix

- Camera unavailable/permission deny/revoke: safe exit/retry/settings; existing report untouched. No flash/zoom capability: hide or disable clear. Orientation changes: capture snapshot and rotation stable or reject safely.
- Rapid taps: accept one while commit guard active or queue bounded approved; each accepted photo exactly once. Switching active report mid-flight uses frozen owner ID; deleted target fails cleanly; no orphan.
- Low storage / temp rename failure / process death: atomic file+DB reconciliation; never report saved before durable commit; preserve recoverable originals; clean only owned, confirmed orphan temp files. Retry must not overwrite originals.
- Background/foreground: release camera lifecycle, recheck permissions, resume correct report; queued seal continues/reconciles. Offline: no network needed; GPS if allowed and available without network; mark absence honestly.
- Large collections: thumbnail decode bounded to display size, original not decoded all at once; non-destructive crop and photo order; unique photo benchmark, queue memory profile. No blanket application quota; show physical resource error and recovery.

## Verification

Compose UI and real API24/36 emulator, virtual scene markers for capture parity, ADB/logcat and actual output file hashes. Physical camera test needed for AF/flash/zoom, motion, EXIF, device-specific behavior, GPS and hardware key. Existing CameraMultiReportRestartInstrumentedTest, PhotoCaptureTempCleanupInstrumentedTest, PhotoCommitCancellationInstrumentedTest, PhotoDeviceLocationConsentInstrumentedTest, PhotoExifLocationConsentInstrumentedTest and PhotoProcessRestartInstrumentedTest. R05–R10 and evidence R11–R16; record exact hardware/AVD. No claim of camera test performed in planning.
