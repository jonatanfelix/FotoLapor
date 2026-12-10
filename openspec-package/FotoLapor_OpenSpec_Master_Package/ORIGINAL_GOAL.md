# Original product goal (owner)

FotoLapor originates from watermark camera applications: people take photos with metadata but still need to manually arrange images into a report. FotoLapor removes that manual assembly. The daily workflow is **choose/reuse a template → capture photos with configured watermark → automatically protect integrity using SHA-256 and a digital seal → automatically populate a report → preview and share PDF**. A recurring worker should simply open the active report, capture and share; no Word assembly or repeated report selection.

Owner has explicitly emphasized easy like Canva, not complexity like Photoshop; UI must be clear, not confusing; reports/templates must not look like generic Word; camera should be simple. Preserve important functionality behind simple controls. No demand for a full Canva clone. User stated SHA-256 as evidence before adding photos to reports; terminology normalized to SHA-256, with a cryptographic signature recommended because hashing alone cannot establish trusted origin. No absolute anti-forgery claim.

Product rules: offline-first native Android; preserve working data architecture, local processing and existing owner constraints. See product contract. Security acts automatically and honestly: missing/failed evidence is not silently treated as valid; original photo is never discarded to force success. Report preview is continuously composed; a final PDF is rendered on demand. The template editor is a supporting tool, not the product's center.

**Original goal is fixed.** Implementation techniques, scope of advanced editor and evidence sharing protocol remain proposals until owner approves their specifics. This planning package does not authorize production changes.
