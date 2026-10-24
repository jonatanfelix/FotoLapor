# FotoLapor stack/version freshness review

**Review date:** 2026-10-24  
**Lens:** Verify every committed stack/version/framework decision against current official release and compatibility documentation; distinguish documented compatibility from an actual build.  
**Scope:** `ARCHITECTURE-SPINE.md` Stack and its compatibility caveat, plus the companion `ARCHITECTURE-PROPOSAL.md` candidate toolchain, `DECISION-LOG.md` D-008/D-009, and Gate 0/verification status where those claims clarify a stack choice. This does not approve or edit the draft architecture.

## Verdict

**Needs revision before architecture approval.** Two material stack issues remain: the selected Compose BOM is not compatible with the API 36 compile SDK candidate, and the selected AGP 9.3.1/JDK 17 pair has an officially documented lint crash fixed only in AGP 9.3.2, which is outside the KGP matrix's fully supported AGP ceiling. Other named versions are currently documented stable candidates, and the KGP/Gradle/AGP compatibility claim is accurate for the exact `.1` tuple. None of this is build evidence: the architecture's own Test Strategy says Gate 0 is blocked and that no APK or Android test has run.

## Findings

### 1. High — Raise `compileSdk` to 37 for the selected Compose BOM

**Affected sections:** `ARCHITECTURE-SPINE.md`, Stack rows “Android SDK Platform (compile candidate)” and “Jetpack Compose BOM”, and the compatibility caveat; `ARCHITECTURE-PROPOSAL.md`, “Candidate Runtime and Toolchain”; `IMPLEMENTATION-ROADMAP.md`, Gate 0 SDK setup.

The spine pairs `compileSdk` API 36 with Compose BOM `2026.09.00` and calls API 36 the latest stable platform. Google's current Compose setup page uses BOM `2026.09.00`; its compiler/dependency setup documentation says Compose 1.12.0 and later require `compileSdk 37` and AGP 9. The BOM mapping lists Compose 1.12.1 for the current BOM, so this is the selected dependency generation, not a hypothetical upgrade. Google announced Android 17 (API 37) as released on 2026-06-16. Thus API 36 is no longer the latest stable platform, and, more importantly, it is below the compile SDK required by the chosen Compose libraries. AGP 9.3 supports API 37, so the documented AGP candidate itself can support the corrected compile SDK. Update the compile candidate and Gate 0 SDK package to API 37, or choose an older Compose BOM whose mapped libraries support API 36 and revise the “latest” claim. Changing `compileSdk` does not itself decide `targetSdk` or Play policy.

**Documented-current evidence (primary sources):**
- Compose BOM page (current stable BOM sample is `2026.09.00`): https://developer.android.com/develop/ui/compose/bom
- Compose dependency/compiler setup (Compose >= 1.12.0 requires `compileSdk 37` and AGP 9; last updated 2026-10-16): https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler
- Compose BOM-to-library mapping: https://developer.android.com/develop/ui/compose/bom/bom-mapping
- Android 17 release announcement (2026-06-16; identifies Android 17 as API 37): https://developer.android.com/blog/posts/android-17-is-here
- AGP 9.3 compatibility notes (maximum supported API 37): https://developer.android.com/build/releases/agp-9-3-0-release-notes

**Not actually built:** The API 36 / BOM combination has not been built in this repository. The incompatibility is from Google's documented minimum compile SDK, not an observed build failure.

### 2. Medium — Resolve the AGP 9.3.1 / JDK 17 lint crash before locking the candidate

**Affected sections:** `ARCHITECTURE-SPINE.md`, Stack rows AGP/JDK and its compatibility caveat; `ARCHITECTURE-PROPOSAL.md`, “Candidate Runtime and Toolchain”.

The selected tuple is inside Kotlin's published fully supported matrix: KGP 2.4.20–2.4.21 supports Gradle through 9.7.0 and AGP through 9.3.1. Separately, Google's AGP 9.3 release notes require/default JDK 17 and record that AGP 9.3 lint crashes on JDK 17 with `NoSuchMethodError: java.util.List.removeLast()`; AGP 9.3.2 fixes that issue. The candidate pins 9.3.1, while the proposal itself acknowledges 9.3.2/9.3.3 are above the KGP matrix ceiling. Therefore this is not evidence that a normal APK compile universally fails, but it is a concrete task-level failure whenever the project runs AGP lint with the proposed JDK. Before treating the candidate as a validated toolchain, either resolve and exercise a supported/patched toolchain combination or explicitly record that lint cannot be relied on with the matrix-supported candidate. Gate 0 should include the lint task if the patched AGP path is chosen.

**Documented-current evidence (primary sources):**
- Kotlin's KGP/Gradle/AGP matrix: https://kotlinlang.org/docs/gradle-configure-project.html
- AGP 9.3 release notes: JDK 17 minimum/default; AGP 9.3.2 fix for the JDK 17 lint crash; AGP 9.3.3 release fixes: https://developer.android.com/build/releases/agp-9-3-0-release-notes

**Not actually built:** No lint or other Gradle task has run for this project. The bug/fix status comes from Google's release notes.

## Stack/version audit

“Documented current” below means the official publisher currently documents the version/status or compatibility fact; it does **not** mean FotoLapor resolves or builds it. The stack is explicitly unpinned and not built.

| Decision in draft | Official-source check as of review | Assessment |
|---|---|---|
| Kotlin/KGP 2.4.21 | Kotlin release documentation lists 2.4.21 as the latest release in the 2.4 line (released 2026-10-08); Kotlin documents that KGP and Kotlin share version numbering. https://kotlinlang.org/docs/releases.html and https://kotlinlang.org/docs/gradle-configure-project.html | Current, and KGP candidate is documented. |
| AGP 9.3.1 | AGP 9.3 release notes specify Gradle minimum/default 9.5.0, JDK minimum/default 17, and support through API 37. The same page records later 9.3.2 and 9.3.3 patches. https://developer.android.com/build/releases/agp-9-3-0-release-notes | Stable candidate, but has the JDK 17 lint issue in Finding 2. |
| Gradle 9.7.0 | Official Gradle release page lists 9.8.2 (2026-10-19) as newer. Kotlin's published fully supported ceiling for KGP 2.4.21 is 9.7.0. https://gradle.org/releases/ and https://kotlinlang.org/docs/gradle-configure-project.html | 9.7.0 is not the latest Gradle release, but is a deliberate conservative choice at the KGP fully supported ceiling; no mismatch established. |
| JDK 17 | AGP 9.3 requires and defaults to JDK 17. https://developer.android.com/build/releases/agp-9-3-0-release-notes | Current compatibility fit; see lint caveat in Finding 2. |
| Compile SDK API 36 | Android 17/API 37 was released before this review, and current Compose 1.12.x requires compileSdk 37. Google's platform-list page cited by the proposal still presents API 36, but the Android 17 release announcement and current Compose compatibility instructions establish the newer platform and required level. https://developer.android.com/blog/posts/android-17-is-here and https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler | Stale candidate and direct mismatch with selected Compose BOM; Finding 1. |
| Compose BOM 2026.09.00 / Material 3 1.4.0 | Official Compose setup names 2026.09.00 as the current BOM; the BOM mapping lists Material3 1.4.0 and Compose 1.12.1; Material3 release notes list 1.4.0 as stable (with 1.5.0-beta02 prerelease). https://developer.android.com/develop/ui/compose/bom, https://developer.android.com/develop/ui/compose/bom/bom-mapping, and https://developer.android.com/jetpack/androidx/releases/compose-material3 | Versions/current stable status are documented; compile SDK is wrong for the mapped Compose 1.12.x libraries (Finding 1). |
| CameraX 1.6.2 | AndroidX release notes list 1.6.2 as stable; 1.7.0-rc01 is prerelease. https://developer.android.com/jetpack/androidx/releases/camera | Current stable candidate; the RC is not a reason to switch for a stable-only stack. Current AndroidX default minSdk is 24; verify the resolved artifact manifest in Gate 0. |
| Room 2.8.5 | AndroidX release notes list 2.8.5 as stable. Room 2.8.0 raised its own minSdk to API 23, so 2.8.5 fits the conditional app minSdk 24. https://developer.android.com/jetpack/androidx/releases/room | Current stable candidate; API floor fits. The Room docs recommend KSP for Kotlin sources, but the KSP plugin/version is not yet selected in this draft and remains a build prerequisite to research/pin. |
| DataStore Preferences 1.3.0 | AndroidX release notes list 1.3.0 as stable (2026-10-21) and show the Preferences artifact. The AndroidX library default minSdk is currently 24; AndroidX notes that individual artifacts can differ. https://developer.android.com/jetpack/androidx/releases/datastore and https://developer.android.com/jetpack/androidx/versions | Current stable candidate. Release notes do not state a DataStore-specific minSdk; inspect the resolved manifest at Gate 0 rather than treating the platform-wide default as per-artifact proof. |
| WorkManager 2.12.0 / minSdk 24 | AndroidX release notes list 2.12.0 as stable (2026-09-23) and explicitly state that minSdk rose from API 23 to 24. https://developer.android.com/jetpack/androidx/releases/work | Version and D-009's conditional minSdk are directly verified. API 24 is compatible with the proposed Compose/Room/AndroidX floors. |
| Android `PdfDocument` (API 19+) | Android API reference documents this platform API. https://developer.android.com/reference/android/graphics/pdf/PdfDocument | Platform API exists below the proposed app minSdk 24; no version conflict. |

## Validation boundary and remaining open items

- **Documented current:** Version/release/matrix/minimum-SDK statements above are taken from official Kotlin, Gradle, and Android Developers sources available for the review date.
- **Not actually built:** No Gradle wrapper/version catalog/project dependency resolution, Android SDK install, APK build, lint, emulator run, DOCX/PDF POC, or performance run was performed. `TEST-STRATEGY.md` says Gate 0 is blocked and none of those executions has occurred. Do not describe the candidates as build-verified or a successful POC.
- `minSdk = 24` is correctly implied if WorkManager 2.12.0 is retained. Room's documented API 23 floor is below it; Compose's setup guidance's base API 21 floor is also below it. AndroidX currently states a default minSdk of 24 for new library releases but explicitly allows individual artifacts to differ. Because DataStore's release notes do not specify a DataStore-specific minSdk, and the Room compiler backend/KSP plugin is not versioned, inspect resolved AAR manifests and select compatible KSP during Gate 0. These are unresolved build checks, not demonstrated incompatibilities in the current draft.
- The candidate Gradle 9.7.0 is intentionally behind latest Gradle 9.8.2 to stay within KGP 2.4.21's published full-support range. That conservative choice is documented and is not by itself a defect.