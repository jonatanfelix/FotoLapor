# Research references (consulted or follow-up, 2026-12-10)

Source-derived claims are anchored to the pinned repo in audit. External references consulted via public docs and source (or marked follow-up; no hands-on tests). URLs are intentionally plain links so the next agent can verify again.

| ID | Source | Use / confidence |
|---|---|---|
| R01 | https://www.timemark.com/faq ; https://www.timemark.com/features/photo-verification ; https://help.timemark.com/en/app/ | Official watermark/PDF/Photo Code docs; network time and server record claims are vendor claims. |
| R02 | https://help.companycam.com/en/articles/17339716-creating-a-report-using-documents ; https://help.companycam.com/en/articles/18925573-changing-photo-settings-in-documents | Official layouts and report workflow. |
| R03 | https://www.canva.com/help/navigate-canva-mobile-app/ | Official mobile templates/recent/navigation. |
| R04 | https://solocator.com/frequently-asked-questions/ | Original/stamped photo storage. |
| R05 | https://www.siteauditpro.com/ | Product reference from earlier research; check current themes/flows directly before copying. |
| R06 | https://safetyculture.com/ ; https://help.safetyculture.com/ | Reference for inspection template workflow; offline prior-sync model from vendor training; no PDF source analysis in this package. |
| R07 | https://www.adobe.com/acrobat/mobile/scanner-app.html | Adjacent scan-to-PDF pattern; follow-up UI observation not performed. |
| R08 | https://support.google.com/photos/ | Familiar gallery and sharing pattern; high-level reference. |
| R09 | https://support.google.com/drive/ | File selection/recent patterns; high-level reference. |
| R10 | https://www.notion.com/help/guides | Template/structured content pattern; high-level reference. |
| R11 | https://github.com/hyscaler/HyCanvas/tree/development/packages/templates ; https://github.com/hyscaler/HyCanvas/tree/development/packages/editor ; https://github.com/hyscaler/HyCanvas/blob/development/COMMERCIAL.md | Previously inspected source: template fill/locking, object editor; AGPL. |
| R12 | https://github.com/pdfme/pdfme ; https://github.com/pdfme/pdfme/blob/main/packages/schemas/src/graphics/image.ts | Previously inspected source: JSON designer and image fit; MIT. |
| R13 | https://github.com/mir-ashiq/canvix/blob/main/docs/MOBILE-EDITING.md ; https://github.com/mir-ashiq/canvix/blob/main/src/lib/templates/fields.ts | Previously inspected source: mobile editor; MIT. |
| R14 | https://github.com/clawnify/OpenDesign/blob/main/src/server/fields.ts | Previously inspected source; MIT. |
| R15 | https://developer.android.com/media/camera/camerax/preview ; https://developer.android.com/media/camera/camerax/configuration ; https://developer.android.com/media/camera/camerax/camera-control | CameraX preview, crop rect and camera controls. Verify API for pinned 1.6.2. |
| R16 | https://developer.android.com/develop/ui/compose/accessibility/api-defaults ; https://developer.android.com/guide/topics/ui/accessibility/apps | Touch target and semantics. |
| R17 | https://developer.android.com/privacy-and-security/security-key-attestation ; https://source.android.com/docs/security/features/keystore/attestation ; https://developer.android.com/privacy-and-security/keystore | Trust and key limits. Attestation is not required for offline signing; don't imply hardware backing without proof. |
| R18 | https://spec.c2pa.org/specifications/specifications/2.4/explainer/Explainer.html | Provenance is not proof depicted content is true. |
| R19 | https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview ; https://developer.android.com/codelabs/android-macrobenchmark-inspect | Benchmark methodology and emulator limits. |
| R20 | https://developer.android.com/topic/libraries/architecture/workmanager ; https://developer.android.com/training/data-storage/shared/photopicker ; https://developer.android.com/training/data-storage/room/migrating-db-versions | Implementation reference for existing WorkManager, photo picker compatibility, migrations; verify exact SDK APIs. |
| R21 | https://www.nngroup.com/articles/progressive-disclosure/ ; https://www.nngroup.com/articles/recognition-and-recall/ ; https://www.nngroup.com/articles/ten-usability-heuristics/ | Design heuristics; not proof of FotoLapor usability. |
| R22 | https://github.com/Fission-AI/OpenSpec/releases/tag/v2.3.0 ; https://github.com/Fission-AI/OpenSpec/blob/v2.3.0/package.json ; https://github.com/Fission-AI/OpenSpec/blob/v2.3.0/schemas/spec-driven/schema.yaml ; https://github.com/Fission-AI/OpenSpec/blob/main/docs/existing-projects.md ; https://github.com/Fission-AI/OpenSpec/blob/main/docs/cli.md ; https://github.com/Fission-AI/OpenSpec/blob/v2.3.0/docs/customization.md | Official release/schema/CLI/constraints. Release 2026-12-02, Node >=22.20.0. |
| R23 | https://github.com/google/elephant-goldfish-model ; https://github.com/obra/superpowers/tree/main/skills/test-driven-development ; https://github.com/obra/superpowers/tree/main/skills/verification-before-completion | Review with fresh perspective and TDD/evidence before completion. No independent subagent actually run. |
| R24 | https://docs.maestro.dev/ ; https://developer.android.com/tools/agents/android-skills/browse | Optional implementation agent tools; verify installed versions and avoid paid services. |

License and maintenance check is required before introducing any actual new dependency; no new production library is selected by this package. Sources labeled follow-up need verification if used for material design decisions. No competitor performance comparison executed.
