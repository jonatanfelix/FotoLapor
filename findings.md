# FotoLapor — Findings and Evidence

## Environment snapshot

| Item | Observed | Status / limit |
|---|---|---|
| Node.js | `v24.11.0` | Available; above the stable BMAD v6.12 minimum of 20.12+. |
| npm | `11.6.1` | Available. Registry reports `bmad-method` latest `6.12.4`; tags: `latest=6.12.4`, `next=6.12.3-next.1`, `rollback=4.39.0`. |
| Python | `3.12.9` | Available; above v6.12 minimum of 3.10+. |
| uv | `0.11.25` | Available. |
| Git | `2.51.2.windows.1` | Available. |
| Java/JDK | `java` not found; `JAVA_HOME` empty; `C:\Program Files\Java` absent | Android build blocker until installed or a supported JDK location is configured. |
| Gradle | `gradle` not found | No system Gradle. A project Gradle wrapper could be used later, but needs a JDK and Android SDK. |
| Android SDK | `ANDROID_HOME`/`ANDROID_SDK_ROOT` empty; `C:\Users\jonatan\AppData\Local\Android\Sdk` absent; Android Studio common install path absent | Not available at checked locations; POC cannot yet run on an Android emulator. |
| ADB / emulator | `adb`, `emulator`, `sdkmanager` not found | No emulator/device verification possible currently. |
| Project | Temp working directory is not a Git worktree. Documents has no `settings.gradle*` or `AndroidManifest.xml`; FotoLapor directory did not previously exist. | Created a clean dedicated workspace at `C:\Users\jonatan\Documents\FotoLapor`. This is an operational default, not a product requirement. |

## BMAD state before installation (historical)

- **FACT:** Official BMAD Method README and installation guide identify stable v6.12 and use `npx bmad-method install`; current npm dist-tag resolves to package version 6.12.4.
- **FACT:** Active tool is OpenAI Codex. A user-level plugin labelled “bmad tool” exists, but its manifest has `capabilities: []` and generic developer metadata. This did not establish BMAD Method installation.
- **FACT:** No `bmad`/`BMAD` skill was present before installing the official method in this project.
- **Decision:** Do not count the unrelated/empty-capability user plugin as BMAD installation.

## Installed BMAD state and help result

- **FACT:** Official `npx bmad-method install` resolved to `bmad-method@6.12.4`; non-interactive install completed with the `codex` tool target, stable channel, and built-in `core` + `bmm` modules. `_bmad/_config/manifest.yaml` records installation/module version `6.12.4` and `ides: codex`.
- **FACT:** Codex integration files are present under `.agents/skills/`; runtime/config under `_bmad/`; output directory `_bmad-output/`. The BMAD resolver ran successfully with `uv run python _bmad/scripts/resolve_config.py --project-root .`. Merged config resolves project `FotoLapor`, output `_bmad-output`, document/communication language Indonesian and project knowledge path `docs`.
- **FACT:** The installed `bmad-help` skill describes its data-driven status procedure. It was applied using the resolver, `_bmad/_config/bmad-help.csv`, and current output directory (empty before planning). Result: setup is complete; planning has not started; the catalog routes this multi-epic, high-risk greenfield project through brief (optional), PRD, UX, architecture, epics/stories, sprint planning, then story-by-story Build. `bmad-sprint-planning` also lists a `status` action. No standalone `bmad status` CLI is claimed for v6.12.
- **FACT:** Actual installed roles are Mary (Business Analyst), John (Product Manager), Sally (UX Designer), Winston (System Architect), and Amelia (Senior Software Engineer). No dedicated Product Owner or Test Architect skill exists in the installed BMM agent inventory. `bmad-create-epics-and-stories` and `bmad-qa-generate-e2e-tests` are available workflows; they are not the missing roles.
- **Decision:** Use the installed v6.12 project workflow, and label Product Owner/test architecture analysis as independent/nearest-workflow work rather than claiming a BMAD agent performed it.

## Official BMAD sources

1. [Stable BMAD v6.12 README](https://raw.githubusercontent.com/bmad-code-org/BMAD-METHOD/V6.12/README.md) — identifies Node 20.12+, Python 3.10+, uv, `npx bmad-method install`, and `bmad-build`/`bmad-help` usage. Scope: upstream install overview; local manifest now confirms the Codex target.
2. [Official install guide](https://docs.bmad-method.org/start/install-bmad/) — v6.12 is stable/frozen aside from bug fixes; v7 Skills CLI/plugin setup belongs to a different path. `bmad setup`/`bmad status` are described for the newer skill route, so do not assume those commands exist in v6.12.
3. [Planning path guide](https://docs.bmad-method.org/plan/choose-a-planning-path/) — a greenfield, multi-epic, high-risk product is project-sized; shared product/UX/technical contracts and epics should precede story-level build. Installed v6.12 catalog was checked directly for the actual workflow names.
4. [Getting started](https://docs.bmad-method.org/start/build-your-first-change/) — BMad workflows are invoked from a coding tool after installation; actual skill availability depends on the coding tool integration. Scope: introductory single-session example, not a project plan.

## Pre-POC feasibility evidence — draft

- **Decision question:** Can an offline Android document engine import a deliberately constrained DOCX subset and reliably paginate repeated photos to a branded PDF without retaining a full Word rendering dependency?
- **Baseline:** No application code or emulator is available; no measured import/render time, memory, APK size, compatibility or output fidelity exists yet. **Unknown — measure first.**
- **Facts:** Android `PdfDocument` API behavior and DOCX/OPC ZIP/XML structure are sourced from official Android/Microsoft references in the platform/library sections below. They establish available APIs and package format, not Android Word-render compatibility.
- **Hypotheses:** Bounded OOXML parsing plus a FotoLapor-owned block/layout schema may keep Android dependencies and memory lower than a general-purpose Word renderer; it may also reject many user-authored Word layouts. These are hypotheses, not claims of success.
- **Alternatives:** (1) Apache POI / poi-tl, (2) docx4j, (3) a tightly bounded OOXML importer into internal JSON/block layout, (4) internal JSON-only templates with DOCX rejected; compare compatibility, size/RAM, license, repeated photos, layout fidelity, offline PDF and maintenance using sources and the emulator POC.
- **Metric / decision rule:** Before the POC, lock: 1 valid DOCX; 20 portrait/landscape images; table + logo + header; all required placeholders resolved; no clipping/overlap; PDF opens; footer appears on every page; no internet; peak memory/time/APK delta recorded. Reject the chosen path if it fails any hard functional criterion or cannot fit a bounded parser's security budget. Performance thresholds remain to be set after device profile and baseline are known.
- **Data limitations:** No device/API level, JDK, Android SDK, emulator, test corpus, package-size baseline, RSS/heap or timing baseline. Do not manufacture values.
- **Council / red team:** Completed installed BMAD architecture review lenses. Security findings tightened canonical package resolution, decoded-image limits, GPS consent, backup/SAF handling, and log redaction; adversarial review tightened active-session deletion, immutable template revisions, total photo order, watermark authority, and export destination states. The stack review first proposed API37/AGP9.3.3; the subsequent rubric review correctly distinguished Android17 OS release from the Preview-channel API37 SDK and found seven semantic gaps. Planning docs now use stable API36/AGP8.13.2 and close those gaps on paper; runtime claims remain untested. Review summary: `_bmad-output/planning-artifacts/architecture/architecture-FotoLapor-2026-10-24/reviews/review-spine-rubric-summary.md`; three original reports remain under that `reviews/` directory.

## Claims still to verify

- Source candidates are verified, but the exact KGP2.4.21/AGP8.13.2/Gradle8.13/JDK17/API36/Compose tuple still needs a clean build/lint/test; KSP selection, resolved AAR minSdk, merged manifest, and Android Studio/emulator compatibility remain open.
- Android compatibility, license, dependency size and rendering behavior for each DOCX option.
- Emulator availability after SDK/JDK installation; no emulator POC may be marked PASS before installing and launching the APK and inspecting actual PDF output.

## Resolved BMM planning workflow settings

- **FACT:** Installed customization resolvers were run for `bmad-product-brief`, `bmad-prd`, `bmad-ux`, `bmad-architecture`, and `bmad-create-epics-and-stories`. They resolve brief output under `_bmad-output/planning-artifacts/briefs/`, PRD under `.../prds/`, UX under `.../ux-designs/`, and architecture under `.../architecture/`; BMM's project-level templates and skill instructions are installed.
- **FACT:** BMM UX creates paired `DESIGN.md` (visual contract) and `EXPERIENCE.md` (behavior, states, flows, accessibility) files. The architecture skill creates a minimal invariant spine and requires current technology verification, a deterministic lint and adversarial reviewer gate before finalization.
- **Decision:** Use the Fast/headless paths because the user supplied a detailed product brief and explicitly said not to ask already-answered questions. Mark unresolved API/device/performance/Word fidelity assumptions instead of silently deciding them.
- **Boundary:** The UX customization mentions a Google Stitch handoff, but this task does not authorize or require external design tooling. Keep the deliverable local and source-of-truth in the installed BMM UX files.
## DOCX and Android source leads (not yet measured)

- **FACT:** Microsoft Learn describes Open XML files as ZIP packages containing multiple document parts and relationships. This supports the container model only; it does not imply arbitrary Word layout can be recreated by a limited importer. Sources: [package structure](https://learn.microsoft.com/en-us/office/open-xml/about-the-open-xml-sdk) and [package relationships](https://learn.microsoft.com/en-us/office/open-xml/general/how-to-create-a-package).
- **FACT:** Apache POI's current official docs distinguish the OOXML `poi-ooxml` component and describe JDK requirements; its legal page is the licensing source. These facts alone do not establish Android runtime compatibility or the dependency/APK cost.
- **FACT:** The poi-tl project README claims tag replacement and foreach rendering across document content, including images/tables; its repository lists Apache-2.0. This is feature documentation, not a fidelity guarantee or Android compatibility claim.
- **FACT:** docx4j's official project/changelog materials mention Android-related changes in a library release history and list Java 11+ for recent 17.x releases. Exact Android support matrix, current Android artifact, output limitations and dependency cost remain to be verified from primary pages.
- **Measurement limit:** Search snippets and README feature claims are insufficient for real APK size, RAM, compatibility or PDF fidelity; those remain emulator/POC measurements, not inferred benchmark values.
### Verified library facts

- **Apache POI (upstream FAQ/components):** DOCX uses `poi-ooxml` plus `poi-ooxml-lite` or `poi-ooxml-full`; FAQ reports the full schema jar at about 16 MB and lite at about 6 MB. Component docs say XWPF handles simpler WordprocessingML files and remains in development. Current component docs state POI requires Java 17; its additional dependencies further affect packaging. No Android runtime support claim is made by these pages.
- **poi-tl (upstream README):** Java DOCX template engine built on Apache POI; documents picture, table and foreach blocks, including images/tables/lists/charts, and table-row repetition. Version 1.12.x documentation states JDK 8+ and POI 5.2.2+, but upstream POI's current Java 17 requirement means the exact compatible version graph must be resolved before any use. Repository license is Apache-2.0. README fidelity statements are vendor claims, not independently tested Android behavior.
- **Unresolved:** The 6/16 MB schema jar figures are raw upstream jar sizes, not measured FotoLapor APK deltas. No mobile heap, rendering or conversion measurement exists. Apache POI/poi-tl Android support is not established by the docs read so far.
### Additional verified document-format/library facts

- **Microsoft Learn (updated 2025-01-21):** DOCX/Open XML is an OPC ZIP package with XML document parts and separate `.rels` relationship parts; WordprocessingML can include main content, headers/footers, comments, text boxes, footnotes and endnotes. This validates a bounded package parser as technically possible, but format-level parts/relationships still require explicit feature support and do not guarantee Word-equivalent rendering. The Microsoft Open XML SDK itself is a .NET SDK, not an Android library.
- **docx4j upstream:** README describes JAXB-based Open XML manipulation, content-control/variable/MERGEFIELD data binding, OpenDoPE repeats/conditionals and several PDF export strategies. It is Apache-2.0. Current README says the 17.x line targets Java 11+; the official downloads index listed 17.3.3 during this audit. Neither document proves Android package/API compatibility, small APK size or low RAM.
- **Licensing:** Apache POI's legal page confirms Apache License 2.0. poi-tl and docx4j repositories also identify Apache-2.0. Transitive notices and licenses still need an artifact-level audit if a library is selected.
## Android platform source leads

- **Android `PdfDocument` (official API reference):** Introduced in API 19; generates native Android PDF content, only one page is open for drawing at a time, the class is not thread-safe, and the documented sequence writes the completed document to an `OutputStream` after pages are finished. It does **not** promise streaming/constant-memory behavior across all pages. Render on a worker, serialize access, and measure memory with 10/50/100/300 photos. [API reference](https://developer.android.com/reference/android/graphics/pdf/PdfDocument).
- **CameraX (official release page, updated 2026-10-21):** stable artifacts are `1.6.2`; `1.7.0-rc01` is a release candidate. `1.6.2` is the stable candidate, not a final version pin; check minSdk/AGP/JDK compatibility when the Android build environment is available. [Release notes](https://developer.android.com/jetpack/androidx/releases/camera).
- **Room (official release page):** stable `2.8.5`, latest update 2026-09-09; Room abstracts SQLite. Candidate for report/template/photo metadata and schema migrations; no implementation pin until the Gradle toolchain is available. [Release notes](https://developer.android.com/jetpack/androidx/releases/room).
- **Photo Picker / SAF (official Android guidance):** Photo Picker grants selected-media access and falls back to `ACTION_OPEN_DOCUMENT` when unavailable; selection limits and older-device availability are OS/library-dependent. Use picker for existing local photos, SAF document picker for `.docx`, and SAF `CreateDocument` for PDF export. A system provider may be cloud-backed; the app itself must not depend on it. [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) · [SAF](https://developer.android.com/training/data-storage/shared/documents-files).
- **Recommendation (unimplemented):** Copy user-selected source images into app-owned report storage for durable offline processing while leaving the external source untouched; retain source URI/metadata where permitted. App-captured originals also remain unchanged; processing/export uses separate derivatives.
- **Stable SDK/Compose fallback:** Android SDK Platform API36 is listed stable; AGP8.13.2 supports API36.1 and defaults to Gradle8.13/JDK17/Build Tools35.0.0. The published Compose BOM POM `2026.06.01` resolves Compose 1.11.4 and Material 3 1.4.0; Android's setup guide places the API37 requirement at Compose1.12.0+. This is a source-checked candidate, not a build result. [AGP 8.13](https://developer.android.com/build/releases/agp-8-13-0-release-notes) · [API36 stable platform](https://developer.android.com/tools/releases/platforms) · [BOM POM](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/2026.06.01/compose-bom-2026.06.01.pom) · [Compose setup](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler).
- **Current library candidates:** Compose BOM 2026.06.01 / Compose UI1.11.4 / Material 3 1.4.0, DataStore1.3.0, CameraX1.6.2, Room2.8.5, and WorkManager2.12.0 are source-checked; not yet pinned or tested in a project. [Compose BOM release map](https://developer.android.com/develop/ui/compose/bom/bom-mapping) · [Material 3](https://developer.android.com/jetpack/androidx/releases/compose-material3) · [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) · [CameraX](https://developer.android.com/jetpack/androidx/releases/camera) · [Room](https://developer.android.com/jetpack/androidx/releases/room) · [WorkManager](https://developer.android.com/jetpack/androidx/releases/work).
- **DataStore:** official setup shows `androidx.datastore:datastore-preferences:1.3.0`; candidate for small user preferences only, not reports, templates, or photo metadata. [DataStore docs](https://developer.android.com/topic/libraries/architecture/datastore).
- **Offline-first architecture:** Android guidance treats persisted local data as the source of truth and has repositories expose local data; this app needs no network repository or synchronization layer. [Offline-first guidance](https://developer.android.com/topic/architecture/data-layer/offline-first).
- **Kotlin/AGP/Gradle compatibility:** KGP2.4.21's published support includes AGP8.13.x and Gradle8.13; AGP8.13.2 requires Gradle8.13, JDK17, and documents API36.1 support. The chosen exact tuple is not built. The former AGP9.3.3/API37 proposal was superseded after channel review; retain its prior review report as historical evidence only. [Kotlin matrix](https://kotlinlang.org/docs/gradle-configure-project.html#apply-the-plugin) · [AGP8.13 release notes](https://developer.android.com/build/releases/agp-8-13-0-release-notes).
- **SDK channel distinction:** Android17/API37 OS is released, but its SDK setup guide currently instructs the Preview platform and Build-Tools37; SDK platform release notes list API36 as latest stable. Current BOM2026.09.00 maps Compose1.12.1 and requires API37, so the draft deliberately chooses BOM2026.06.01/Compose1.11.4 with stable API36 until the preview SDK becomes stable. Compile SDK selection does not set targetSdk or Google Play policy. [Android17 SDK setup](https://developer.android.com/about/versions/17/setup-sdk) · [SDK platform notes](https://developer.android.com/tools/releases/platforms) · [Android17 announcement](https://developer.android.com/blog/posts/android-17-is-here) · [Compose BOM mapping](https://developer.android.com/develop/ui/compose/bom/bom-mapping?bom-version=2026.09.00).
- **WorkManager foreground export:** official guidance supports long-running user-important work via a foreground service with configurable progress notification and cancel `PendingIntent`; `dataSync` explicitly covers import/export and local file processing. API34+ targets must declare an FGS type. The proposal adds this contract but manifest/notification/Play behavior is untested. [Long-running workers](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) · [FGS types](https://developer.android.com/develop/background-work/services/fgs/service-types).

## Review outcomes

- The initial stack review corrected the Compose/API mismatch and lint-crash concern but proposed API37/AGP9.3.3 before checking the SDK package channel. The Good-Spine rubric review then found seven remaining contract gaps (placement snapshots, full product exclusions, accessibility binding, SDK channel, background export, explicit delete cleanup, and capability-map omissions). The planning docs and stack candidate were revised; details and disposition: `reviews/review-spine-rubric-summary.md`. All Android behavior remains unverified.
- The adversarial seam review identified six draft-contract gaps; the first five were already closed by later spec edits. The SAF-grant finding exposed an underspecified rule: the prior documents said to persist grants “when supported” but did not name `takePersistableUriPermission` or require coverage of returned flags and non-persistable providers. This follow-up now specifies exact grant handling and a reboot/provider test in PRD, spine, data model, engine/ADR, risk, test strategy, and the Step 1 inventory. All six seams are closed in planning drafts only; Android behavior remains unverified. Full historical review and current disposition: `architecture/architecture-FotoLapor-2026-10-24/reviews/review-adversarial-seams.md` and `architecture/architecture-FotoLapor-2026-10-24/reviews/review-spine-rubric-summary.md`.

## Current BMAD and gate status

- **FACT:** BMAD Method v6.12.4 with BMM is installed. The installed BMM workflow produced the planning artifacts under `_bmad-output`; OMP's named `skill://bmad-build` alias is unavailable, but the project-local skill and its rendered workflow were successfully read.
- **FACT:** `_bmad-output/planning-artifacts/epics.md` is final as a planning contract with 2 epics/15 stories and coverage maps. This does not mark architecture approval or Android behavior complete.
- **FACT:** `_bmad-output/implementation-artifacts/sprint-status.yaml` was generated and validated (`valid: true`, no problems); stories remain backlog.
- **Gate status:** Gate 0 BLOCKED, Gate 1 DRAFT/not approved, Gate 2 BLOCKED/not run. No APK build, emulator launch, or Android DOCX/PDF test has passed.
- **Constraint:** Existing product planning artifacts are the source of truth; the current task must not recreate the brief, PRD, UX, architecture, ADRs, or epics.
## Continuation toolchain audit — 2026-11-06

| Check | Observed | Limit |
|---|---|---|
| OMP BMAD alias | `skill://bmad-build` returns unknown skill; the project-local `.agents/skills/bmad-build/SKILL.md` is readable. Its prescribed renderer produced the absolute workflow path and the rendered workflow was read. | Local execution path works; BMAD is not registered as an OMP named skill. |
| JDK/Gradle/Android binaries | `where.exe` found none of `java`, `javac`, `gradle`, `adb`, `emulator`, `sdkmanager`, `avdmanager`. | Does not by itself exclude an SDK outside PATH; Android environment variables are unset and common SDK paths were absent in the previous audit. |
| Install path | `winget` available; Microsoft OpenJDK 17.0.20.101 and Android Studio 2026.2.1.8 are listed by its package source. | Listing is not installation evidence. |
| Emulator host | C: has 33,157,738,496 bytes free; `systeminfo` reports a hypervisor detected. | Emulator acceleration and API36 image still need an actual launch check. |

No application/build/POC PASS is claimed. The existing BMAD output remains the product source of truth and will not be regenerated.

## Gate 2 fixture and SDK research

- Existing DOCX ZIP contains `[Content_Types].xml`, `_rels/.rels`, `word/document.xml`, `word/_rels/document.xml.rels`, `word/header1.xml`, `word/_rels/header1.xml.rels`, and `word/media/logo.png`. The header contains an internal inline image relationship; the body contains simple tables and all nine listed scalar/photo-flow token forms.
- The sample does **not** contain the 20 report-photo inputs. The package-level evidence proves fixture structure only; it does not prove parser acceptance, diagnostic safety, mapping/order, pagination, offline execution, PDF output, or footer rendering.
- Read-only official-doc review: stable API36 packages are `platforms;android-36`, `build-tools;35.0.0`, `platform-tools`, `emulator`, plus an API36 system image whose exact ID must be read from SDK Manager. Windows acceleration requires an actual `emulator -accel-check`; host-reported hypervisor detection is not sufficient.
- Android docs label `sdkmanager`/`emulator` deprecated in favor of Android CLI, but still document SDK Manager bootstrap, `sdkmanager --list`, `--install`, and `--licenses`. The current planned bootstrap should inspect package availability before selecting an image; no current SDK tool has yet been installed.
- The official-source cross-check did not revalidate the architecture's pinned AGP8.13.2/Gradle8.13.0 tuple; this remains a build-time check against the existing roadmap, not an assumption.
- Tool note: `read` can extract the DOCX text but cannot select its internal members; standard-library ZIP inspection was used as a read-only fallback. A first `winget` async invocation used service mode incorrectly; the corrected unnamed finite install job `bg_9` is running.

## BMAD implementation workflow checkpoint — 2026-11-06

- The real `.agents/skills/bmad-build` skill was read, rendered once using its prescribed `_bmad/scripts/render_skill.py` invocation, and the emitted workflow/Step 1/Step 2 instructions were followed. OMP cannot resolve the `skill://bmad-build` alias, but can read/run the installed project-local skill via path.
- Step 2 produced `_bmad-output/implementation-artifacts/spec-fotolapor-gate0-gate2-poc.md`; the implementation-spec draft has no Open Questions and is 1,582 tokens under the 1,600-token route threshold. It scopes only the toolchain smoke and DOCX/PDF feasibility POC; existing PRD/UX/architecture/epics were not recreated.
- The draft explicitly preserves Gate 1 as DRAFT/not approved. User-directed POC execution is evidence only; the formal Gate 2 cannot be marked PASS until the Gate 1 approval and all Gate 2 criteria are met.
- BMAD Step 2 requires a user choice at its checkpoint before implementation. No app source has been created. JDK17 installation is running as asynchronous job `bg_9`; not verified yet.
