# Proposal: 03-seal-captured-evidence

## Why

The owner wants automatic SHA-256 evidence before photos appear as report-ready. Existing code hashes original files and signs explicit share derivatives, but does not persist capture-time signed evidence.

## What Changes

- R11: Capture evidence before readiness.
- R12: Immutable signed capture record.
- R13: Honest signer trust.
- R14: Versioned watermark derivatives.
- R15: Origin and historical integrity status.
- R16: Durable seal processing.

Scope: Immutable capture evidence, signed watermark derivatives, pending/retry status, trustworthy verification, portable proof; report integrity manifest is a separately gated extension. No removal of existing features or destructive data change is authorized. Non-goals: No claim that images cannot be fabricated; no compulsory external authority, online timestamp, hardware attestation, legal e-sign, AI or blockchain.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `photo-evidence`: R11, R12, R13, R14, R15, R16.

## Impact

- Source: `report/data/PhotoRepository.kt`, `report/data/ReportRepository.kt`, `watermark/PhotoSeal.kt`, `report/PhotoSealUi.kt`, `report/ProductPdfExport.kt`, `report/ProductPdfExportJob.kt`, `report/ReportPreviewCompiler.kt`.
- Dependencies: 01-stabilize-report-composition, 02-streamline-camera-workflow
- Owner gate: OWNER DECISION D03/D04/D05: capture snapshot, export/evidence trust policy and retention/migration; security review required.
- Problems: P09 P10 P11 P12; see audit register and trace matrix.
- Compatibility: preserve historical report/template and original-file contracts. No deployment.
- Success: all requirement scenarios and task evidence for this change pass on real Android emulators; unresolved owner decisions or baseline defects are explicit blockers.
