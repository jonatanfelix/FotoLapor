# FotoLapor V3 — PDF Layout Architecture

**Status:** Keep current renderer; add V3 field binding at the shared layout boundary. This is a target architecture, not proof of V3 parity.

## Shared pipeline

```text
Pinned TemplateRevision
  ├── FormSchema (field definitions, validation)
  └── DocumentLayoutSchema (ordered sections/blocks, fieldId references)
          + Report scalar metadata
          + ReportFieldValues
          + ordered Photos / placements
          ↓
      validated LayoutPlan
          ├── Compose page preview
          └── existing PdfDocument exporter
                 └── system-owned footer: Generated with FotoLapor
```

One compiler resolves values and photos. Preview and PDF consume the same `LayoutPlan` instance or an equivalent frozen plan from the same immutable report/template snapshot. No separate Compose-only geometry or HTML-to-PDF engine is introduced.

## Field binding

- `TemplateDocument` contains explicit `TemplateFieldDefinition`s with stable IDs.
- A `ReportField(fieldId)` layout token resolves only against a validated value map. Missing required values block report save/export; optional empty values render an explicitly defined empty state, not a placeholder token.
- Invalid/missing field IDs or unsupported types produce a typed, user-visible validation issue before layout. No silent token removal or fallback to a newer template revision.
- Long text wrapping/pagination, tables, checklists and repeated rows must use existing text/table layout operations; they may not place content below reserved footer geometry.
- Photo groups refer to stable category IDs, preserve report ordering and placements, and do not modify original source bytes.

## Preview modes

- Template preview uses deterministic synthetic sample values and local fixture images, labeled `DATA CONTOH`.
- `Coba Isi` uses ephemeral values and may invoke the layout compiler without creating a Report or Room write.
- Real Report preview loads its exact pinned revision and persisted values/photos. Any revision/value mismatch is visible and blocks export rather than silently changing documents.

## PDF/export invariants

- Preserve `LayoutPlan`, `ProductPdfExporter`, `PdfExportEngine`, image-quality choices, output temp/finalization, recovery, and existing mandatory footer.
- Each page reserves footer bounds outside body elements. Product snapshot validation continues enforcing bounds.
- Export snapshots include report revision, pinned template ID/schema/revision/hash, canonical definition, dynamic values by stable ID, photo IDs/order/placement/source hashes and renderer settings. Retries use the same snapshot.
- PDF open/render verification uses `PdfRenderer`. Inspect first/middle/last pages, long text/table boundaries, portrait/landscape pages, every-page footer and photograph order.

## Parity criteria

Preview and PDF must share page count, section/field order, image frames, orientation/crop decisions, page breaks and footer bounds. Raster antialiasing may differ; missing content, shifted structural regions, overflow or different pagination is a failure. Establish image comparison tolerance from a paired fixture rather than selecting an arbitrary threshold.

## Existing engine boundary

The exporter and `LayoutPlan` already have product-path evidence. V3 should extend only token/value resolution and schema validation. PDF engine replacement, new dependency, compression default change, or removal of current quality tier requires a separate measured POC and owner authorization; it is not needed to add dynamic text fields.
