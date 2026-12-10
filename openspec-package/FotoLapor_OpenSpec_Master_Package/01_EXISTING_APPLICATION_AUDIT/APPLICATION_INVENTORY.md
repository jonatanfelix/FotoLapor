# Application and feature inventory

Source tree inventory is more reliable than inferred screenshots. All rows are source-inferred unless explicitly labeled. These are preservation/regression obligations, not claims of completed runtime behavior.

| Feature group | Screens, code, persistence | Verification status |
|---|---|---|
| First-run & home | OnboardingScreen; ReportHomeActivity; active report & recent work, project picker, bottom destinations | NOT_RUN |
| Projects | create/select/archive/list; ProjectEntity, ReportDao, ProjectMigration7To8 | NOT_RUN |
| Reports | create metadata, active report, details, fields, archive/deletion path; ReportHomeViewModel, ReportRepository, ReportDeletion | NOT_RUN |
| Camera | CameraCaptureScreen, CameraX, shutter, last thumbnail, flash, permission feedback, live watermark | NOT_RUN |
| Photos | PhotoRepository, PhotoLocation, PhotoPlacement, PhotoOrdering; import, capture, crop, order, pair, caption, duplicate, delete/recover | NOT_RUN |
| Watermark | AppSettingsScreen, ReportHomeActivity watermark settings, DefaultPhotoWatermarkPreferences, config/snapshot/renderer | NOT_RUN |
| Integrity | PhotoSealUi, PhotoSeal, sourceSha256, Keystore, trusted fingerprint set | NOT_RUN |
| Templates | BuiltInTemplates, TemplateCatalogPreview, TemplateSelectionFlow, StudioPresets, CustomTemplateScreens, TemplateDraftFile, TemplateBlockOutline, TemplateEditorPages, CanvasEditorScreen | NOT_RUN |
| Dynamic fields | TemplateFormSchema, QuickTemplateSchemaCompiler, CustomTemplateDocumentFactory, ReportFieldValueCodec, ChecklistResponseEditor, RepeatableRowsFieldEditor, TemplateTryFillScreen | NOT_RUN |
| DOCX | DocxImporter, TemplateValidator, PhotoFlowMapping, DocxImportDiagnostics/Presentation, DocxTemplateCandidatePreview | NOT_RUN |
| Layout | CanvasPage, PhotoGridStyle, LayoutPlan, LayoutCanvasStyles, DocumentDesignTokens, DocumentFooter, TemplateImageRenderer, TemplatePagePreviewRenderer | NOT_RUN |
| Export | ReportPreviewScreen/Compiler, ProductPdfExport, ProductPdfExportJob/Destination, Gate2ExportJobStore, Gate2SafPdfCopier, PdfExport, PdfImageQuality | NOT_RUN |
| Settings | AppSettingsScreen, AppThemeMode, AppSettingsStore, default staff, theme, image quality, watermark, privacy | NOT_RUN |
| Test-only | ReportHomeTestActivity, CanvasEditorTestActivity, DocxTemplatePreviewTestActivity, fixture providers; ensure never available as release-only escape hatch | NOT_RUN |

Source code path prefix: `app/src/main/java/com/fotolapor/poc/`. Existing report/layout and template Kotlin code is retained; do not infer absent capabilities from this compact inventory. Inspect fresh checkout and build before editing. Debug/test assets include realistic worksite JPEGs and bounded DOCX fixtures. Preserve attributions; this ZIP includes no third-party image files.
