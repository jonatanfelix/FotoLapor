# Screen-by-screen interaction contract (proposal)

Screen specs refine the proposed deltas, not replace them. References use Rxx IDs in OpenSpec; exact visual treatment requires D01. Existing Settings remains if not defective.

| Screen | Entry / primary / secondary | Layout and state | Errors, accessibility and acceptance |
|---|---|---|---|
| First run | fresh install; Mulai; Lewati | one brief value statement + optional staff name; no login; show sample flow | deny permission only on use; input optional according to approved contract; R27 R29 |
| Home | startup/Back; Lanjutkan foto if active, otherwise Buat laporan; recent work | active title/project and count visible, one dominant CTA, project/report list secondary, bottom nav | no report → guided chooser, invalid active → clear selection; loading retry; R26 R28 |
| Project | tab; choose/create; archive/settings overflow | searchable list, last-used group, project details with reports | no forced duplicate; archived status, explicit ownership; R26 R27 |
| Report chooser | camera with no valid active; choose active/recent or New | compact sheet/list, project + report title + recency; no silent redirect | loading/invalid list disables shutter; explicit cancel; R05 R26 |
| Template gallery | Templates/new report; tap preview and Use | two-column realistic thumbnails, purpose category/search, recent/custom as needed; no form before sample | render error fallback labeled, not fake thumbnail; empty custom state; R17 |
| Template preview | gallery; Gunakan; Edit salinan | labeled dummy data, multi-page preview, style/purpose details | show unsupported template error; preserve actual selection; R17 R19 |
| New report | use template; Mulai foto; edit project/details | prefill known date/staff, show essential fields, optional details collapsed. Required stage D07 | inline field errors; save draft, no accidental project creation; R27 |
| Camera | active report; shutter; last photo/report/watermark/flash | dark viewfinder dominant, report title, optional category chip, watermark overlay, last thumbnail and report action; permission and processing state | flash if supported, tap focus/zoom, camera unavailable retry, no duplicate commit, pending evidence count; R05–R10 |
| Watermark sheet | tap overlay; Selesai; preset/details | style previews, field switches, positioning, opacity in advanced; scope label | GPS unavailable never fabricated; separate GPS consent; snapshot policy D03; R07 R14 |
| Photo review | last photo or report gallery; back; crop/caption/category/order/delete | image large, photo count/identity, source and seal status in detail; edits contextual | source preserved; import labeled; deletion confirm/recovery; R13 R15 R31 |
| Report preview | camera report action / recent; Bagikan PDF; tambah foto/edit info | title, count/status, zoomable page preview, one primary share action; data fields in secondary sheet | pending/required/stale/missing explicit; no unverified completed report; R30 R32 R34 |
| Report fill | preview details; Simpan; cancel | only report values, labels, required/optional state; field type-specific inputs, checklist/table controls existing | no template edit; stable IDs; long text supported; R22 R27 |
| Template studio | Edit copy/create; Simpan; Undo/Redo | preview dominant, selected object context sheet, bottom Add/Theme/Pages/Advanced secondary; sample label | preserve draft, warn replace/save conflict; R21 R23 R25 |
| Advanced existing canvas | Studio advanced; Apply/Back | existing supported TEXT/PHOTO/BOX, selection, drag resize, deterministic layer, read-only preview | safe bounds; undo transaction; leave draft; no new arbitrary features; R24 |
| Export | share action; OS share/save; cancel/retry | progress and summary, quality existing setting, no manual reselect photos | stale job/revoked SAF/low storage recovery; no partial success; R32 R34 |
| Verify evidence | photo detail/Settings; select proof; inspect trust | plain-language integrity, origin, key fingerprint, exact artifact; optional report package if approved | unknown signer not trusted; missing/invalid clearly distinct; R13 R15 R33 |
| Settings | existing tab; existing actions | preserve default staff/theme/quality/watermark preferences; add verifier link only as needed | don't redesign for aesthetics alone; B26 R29 |

State contract for all changed screens: loading indicator + meaningful retry; empty with relevant action; error with plain-language recovery and preservation; selection visible; keyboard/inset safe; Back restores appropriate prior route. Test light/dark, small width/font scale, offline, permission denied/revoked and process death. Existing route and test tags must be migrated deliberately; never update selectors merely to hide functional failures.
