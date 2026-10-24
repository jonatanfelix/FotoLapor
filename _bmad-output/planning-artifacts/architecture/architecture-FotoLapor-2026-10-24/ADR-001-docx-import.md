# ADR-001: DOCX Import Strategy

- **Status:** Proposed for Gate 2 experiment; not accepted as final production engine
- **Date:** 2026-10-24
- **Scope:** DOCX template import into FotoLapor's internal report model
- **Owners:** Product/Architecture; user approval remains required if the supported subset proves inadequate

## Context

DOCX import is a critical product requirement. `.docx` is an OPC ZIP/XML package; it may contain relationships, headers/footers, tables, drawings, text boxes, and other WordprocessingML parts. Android does not provide a complete Word layout renderer. The current workstation has no Java/JDK, Gradle, Android SDK, ADB, or emulator, so no candidate has been built or imported on-device.

A broad Java library can increase APK/dependency size, runtime memory, and compatibility risk, yet may still fail to preserve Word layout. A static template or positional PDF does not satisfy the editable DOCX requirement.

## Decision (Provisional)

For the POC, implement a **bounded OOXML importer** that parses a documented subset and converts it into FotoLapor's schema-versioned internal block model. The internal layout/pagination engine, not Word, places repeated photos. Evaluate Apache POI, poi-tl, and docx4j against the same fixture only after the Android toolchain is available; do not add one to the production dependency graph merely because it is popular.

This decision authorizes an experiment, not a release claim or a silent requirement reduction.

## Alternatives Considered

| Alternative | Benefit | Cost / risk | Current decision |
|---|---|---|---|
| Apache POI / XWPF | Mature OOXML tooling; Apache-2.0 | Full/lite schema JARs are about 16/6 MB before transitive APK size; current POI requires Java 17; XWPF coverage described as still in development; Android and repeat-pagination behavior untested | Do not select before same-emulator compatibility and size test |
| poi-tl | High-level Word-template loops, images, and table features documented; Apache-2.0 | Built on POI; inherits dependency/Android uncertainty; template manipulation is not Word/PDF rendering | Candidate only if its repeat semantics materially reduce code and it builds/tests on emulator |
| docx4j | Rich OOXML/JAXB manipulation and OpenDoPE repeat concepts; Apache-2.0 | Java/JAXB and transitive footprint; current Android compatibility and offline PDF path not established | Defer; evaluate only if bounded parser misses required structures and emulator evidence justifies it |
| Bounded OOXML → internal blocks | Minimal third-party DOCX dependency; precise allowlist, security caps, deterministic layout | High custom parser/security maintenance; intentionally limited Word fidelity; requires comprehensive fixtures | POC recommendation; production decision after Gate 2 evidence |
| Internal JSON blocks only | Smallest, most deterministic engine; ideal canonical model | Cannot import editable Word templates by itself | Use as canonical target, never as a hidden replacement for DOCX |
| Positional PDF template | Fixed page coordinates can preserve a supplied PDF's geometry | Not an editable Word source; placeholder editing/user workflow is different | Not a substitute; revisit only with explicit product approval |

## Consequences

### Positive

- Built-in templates and DOCX templates share one schema and layout engine.
- Security boundaries are explicit and no full Word-renderer fidelity is implied.
- The app can remain offline and avoid cloud conversion services.
- Unsupported package parts can be rejected before persistence.

### Negative / Risk

- The parser must handle relationship resolution, text-run splitting, XML limits, package abuse, and Word-version variation.
- The user may need to simplify an existing Word document.
- Layout will be semantically similar, not pixel-identical; fonts and page breaks may differ from Word.
- No APK delta, import RAM/time, page fidelity, or emulator evidence exists.

## Revisit Conditions

Return to alternatives if the bounded parser cannot pass the POC's 20 mixed-orientation photos, simple table/logo/header, known placeholders, pagination, offline PDF, or invalid-file security cases; or if actual user templates require unsupported Word structures. If every candidate fails, report the evidence and request a product decision. Do not silently replace DOCX with static templates or PDF positional layout.

## Evidence Links

- [Microsoft Open XML SDK overview](https://learn.microsoft.com/en-us/office/open-xml/about-the-open-xml-sdk)
- [Apache POI components](https://poi.apache.org/components) · [FAQ](https://poi.apache.org/help/faq.html) · [license](https://poi.apache.org/legal.html)
- [poi-tl upstream](https://github.com/Sayi/poi-tl)
- [docx4j upstream](https://github.com/plutext/docx4j) · [downloads](https://www.docx4java.org/docx4j/)
- [FotoLapor compatibility subset](DOCX-COMPATIBILITY.md)
- [POC decision matrix and blocker](ARCHITECTURE-PROPOSAL.md#docx-to-pdf-poc-plan)