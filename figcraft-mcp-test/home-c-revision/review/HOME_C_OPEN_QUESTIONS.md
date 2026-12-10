# HOME_C — Open Questions for Owner

1. **Navigation:** approve replacing global camera FAB with `Beranda · Proyek · Laporan · Template · Pengaturan`? Proposed, not source-current. Source camera is confirmed contextual (`activeId`), but the global Laporan tab is new.
2. **MULTIPLE list model:** we chose **Option A** — active report only in the top strip, list shows the two other reports. Is that clearer than Option B (active repeated in the list with an ACTIVE badge)?
3. **Empty state whitespace:** EMPTY/ACTIVE intentionally leave lower space with a sticky bottom CTA. Approve this, or should the action sit directly under the card?
4. **Draft export:** confirm no “Lihat PDF/Pratinjau” at Beranda for Draft; export/preview belongs to report detail.
5. **Aktifkan interaction:** current proposal is an inline action per report row. Should this require a confirmation or a selection mode?
6. **NO_PROJECT nav:** Laporan tab is shown but has no content until a project exists. Should it be disabled/explained, or remain tappable to an empty report screen?
7. **Stress/font scale:** baseline long-title wrapping is tested in FigCraft; Android 200% font scaling remains `NOT_EXECUTED`. Approve proceeding to Android verification later, or require an additional design stress pass?
8. **Scroll/sticky policy:** V2 annotates content scroll `104–740`, sticky CTA `692–740`, nav `758–844`. Confirm this is the intended Android behavior, including keyboard/inset handling; it is not runtime-tested.
