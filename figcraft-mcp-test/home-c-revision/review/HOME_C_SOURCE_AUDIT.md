# HOME_C — Source Audit (read-only)

Scope: `app/src/main/java/com/fotolapor/poc/report/ReportHomeActivity.kt`, `ReportRepository.kt`, `PhotoRepository.kt`.
No Kotlin/DB/PDF changes were made in this revision.

## CONFIRMED_IN_SOURCE

| Behavior | Evidence |
|---|---|
| Entry activity | `ReportHomeActivity` |
| Bottom nav current app | `bottom-nav-home`, `bottom-nav-projects`, `bottom-nav-camera`, `bottom-nav-templates`, `bottom-nav-settings` |
| Active project | `selectedProject`, `active-project` label, project cards `project-open-*` |
| Active report id | `repository.activeReportId()`; `activeId` state |
| Create report requires selected project | template picker flow from dashboard; report creation binds selected project |
| Continue/resume | report detail with active report title/`Lanjutkan` action |
| Camera uses active report only | `openDashboardCamera()` reads `activeId`; if no valid ACTIVE report sets `cameraNeedsReport = true` instead of silently choosing |
| Activate report action exists | `select-active-*` → `selectActive(report.id, ...)` |
| Project creation | `createProject`; selection only after save success |
| Template library | `dashboard-template-library`/`templatePicker`; does not create a report |

## HISTORICAL_ONLY

- HOME_A/HOME_B concepts in this FigCraft document.
- Earlier PDF `3FotoLapor Full App Redesign.pdf` with inconsistent header/extra report rows.
- Previous MCP smoke frames (`FotoLapor-MCP-Test.figcraft`).

## PROPOSED_UX (not approved)

- Bottom nav: **Beranda · Proyek · Laporan · Template · Pengaturan**, removing center camera FAB.
- Camera is contextual only inside an active report; no global camera action.
- Report list can live in global Laporan tab; `Aktifkan` changes report context.
- Draft has no export/preview action on Beranda; export belongs to report detail.
- HOME_C layouts and whitespace decisions.

## UNVERIFIED

- Exact visual behavior of report list when a report is tapped vs `Aktifkan` (source has detail navigation and select-active; combined behavior not re-run on device in this phase).
- Global Laporan destination does not exist yet; current "Lihat semua laporan" is a Home tab state.
- Android font scaling 200% and dynamic type.
- Real device/insets behavior for the proposed layout.

## Navigation decision details (PROPOSED)

| Tab | Unique function | Scope |
|---|---|---|
| Beranda | Contextual workspace: active project/report, continue, contextual camera | Project-scoped |
| Proyek | Create/select/manage projects | Global |
| Laporan | Browse all reports / switch active report | Global list, report context |
| Template | Browse/import templates; no report creation | Global |
| Pengaturan | App/watermark/storage settings | Global |

- **Proyek vs Laporan:** Proyek organizes work containers; Laporan manages the documents inside them and switches active context.
- **Camera:** not a global tab. Source confirms camera requires an active report; when absent the app asks to choose one. A global camera tab would imply a target that does not exist.
- **No active project:** Laporan tab has no scoped content; HOME_C_NO_PROJECT offers Buat proyek/Jelajahi template; camera remains unavailable.
