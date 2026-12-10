# FotoLapor always-apply rules

- Never edit, delete, or weaken `todo.txt` requirements without explicit user approval. Read the whole file for a new project session and the relevant requirement sections before each story.
- Preserve user work and data. No destructive system/device actions, security changes, payment, publishing, external upload, or personal-device connectivity changes without explicit permission.
- Use existing BMAD artifacts; do not invent workflow execution or mark a gate PASS before all required acceptance criteria are verified.
- Every PASS must identify the requirement/story, implementation, actual command/result, evidence path, and device when relevant. POC, build, unit, emulator, and physical-device results are separate claims.
- Keep `docs/EXECUTION_STATE.md` current and resume from it after any context reset.
- Before any navigation/template UI work, read `docs/UI_DESIGN_CONTRACT.md` and `docs/UI_AUDIT_BEFORE_AFTER.md`. The latest owner board at `docs/design-reference/OWNER_UI_REFERENCE.png` supersedes older five-destination mockups.
- Navigation lock: exactly four primary destinations `Beranda | Proyek | Template | Pengaturan`; Camera is a contextual center action, not a destination; Reports remain reachable from Home/Project.
- Use only the owner’s single synthetic preview dataset and label it `DATA CONTOH`; never seed it into user data. Preserve existing LayoutPlan/rendering, Room schema, CameraX, immutable template revisions, and exporter-owned `Generated with FotoLapor`; do not expose unsupported controls as functional.
- UI changes are implemented only in the isolated `FotoLapor-overnight` workspace unless the owner explicitly directs otherwise. Physical-device tests stay deferred until reauthorized.