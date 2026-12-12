package com.fotolapor.poc.report

import android.util.AtomicFile
import android.util.Base64
import com.fotolapor.poc.docx.CanvasAlign
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasFontFamily
import com.fotolapor.poc.docx.CanvasTextRole
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateLogoAlignment
import com.fotolapor.poc.docx.TemplateLogoSettings
import com.fotolapor.poc.docx.TemplateLogoSize
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.layout.DocumentPalette
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Drafts can be incomplete. Never pass them through publication validation just to persist them. */
internal class TemplateDraftFile(directory: File) {
    private val file = AtomicFile(File(directory, "editor-draft-v1.json"))

    fun read(): CustomTemplateEditorDraft? {
        val root = try {
            file.openRead().use { input ->
                check(input.channel.size() <= MAX_BYTES) { "Draf terlalu besar." }
                JSONObject(input.readBytes().toString(Charsets.UTF_8))
            }
        } catch (_: FileNotFoundException) {
            return null
        }
        val blocks = root.getJSONArray("blocks").mapObjects(::readBlock)
        return CustomTemplateEditorDraft(
            name = root.getString("name"),
            orientation = CustomTemplatePageOrientation.valueOf(root.getString("orientation")),
            documentPalette = DocumentPalette.valueOf(root.getString("palette")),
            originalDocument = root.optJSONObject("source")?.let { source ->
                val margins = source.getJSONArray("margins")
                val fieldOrder = source.optJSONArray("fieldOrder")
                val fields = if (fieldOrder == null) emptyList() else blocks.flatMap { block ->
                    if (block.kind == CustomTemplateBlockKind.CUSTOM_FIELD) listOf(
                        TemplateFieldDefinition(
                            block.fieldId, block.fieldType, block.fieldLabel, block.fieldRequired,
                            block.fieldOptions, block.tableSettings,
                        ),
                    ) else block.tableFields
                }.associateBy { it.fieldId }.let { definitions ->
                    List(fieldOrder.length()) { index -> definitions[fieldOrder.getString(index)] }.filterNotNull()
                }
                TemplateDocument(
                    blocks = emptyList(),
                    scalarTokens = source.optJSONArray("scalarTokens")?.let { tokens ->
                        List(tokens.length(), tokens::getString).toSet()
                    }.orEmpty(),
                    unknownTokens = emptyList(),
                    schemaVersion = source.getInt("schema"),
                    pageMargins = TemplatePageMargins(
                        margins.getDouble(0).toFloat(), margins.getDouble(1).toFloat(),
                        margins.getDouble(2).toFloat(), margins.getDouble(3).toFloat(),
                    ),
                    photoWatermarkDefaults = ReportPhotoWatermarkConfigJson.decode(source.getString("watermark"))
                        .rendererConfig(source.getBoolean("watermarkGps")),
                    formFields = fields,
                    omitEmptyBuiltInSections = source.optBoolean("omitEmptySections"),
                    photoCompositionV2 = source.optBoolean("photoCompositionV2"),
                    editorialDesign = source.optionalString("editorialDesign")
                        ?.let(com.fotolapor.poc.layout.EditorialDesign::valueOf),
                )
            },
            photosPerPage = root.optInt("photosPerPage").takeIf { it != 0 },
            templateId = root.optionalString("templateId"),
            expectedContentRevision = root.optInt("revision").takeIf { it > 0 },
            logo = root.optJSONObject("logo")?.let {
                TemplateImage(it.getString("path"), Base64.decode(it.getString("data"), Base64.NO_WRAP))
            },
            blocks = blocks,
        )
    }

    fun write(draft: CustomTemplateEditorDraft?) {
        if (draft == null) {
            file.delete()
            return
        }
        val root = JSONObject().put("name", draft.name).put("orientation", draft.orientation.name)
            .put("palette", draft.documentPalette.name).put("photosPerPage", draft.photosPerPage)
            .put("templateId", draft.templateId).put("revision", draft.expectedContentRevision)
            .put("logo", draft.logo?.let { image ->
                JSONObject().put("path", image.partName).put("data", Base64.encodeToString(image.bytes, Base64.NO_WRAP))
            })
            .put("source", draft.originalDocument?.let { source ->
                val margins = source.pageMargins
                JSONObject().put("schema", source.schemaVersion)
                    .put("margins", JSONArray(listOf(margins.leftPoints, margins.topPoints,
                        margins.rightPoints, margins.bottomPoints)))
                    .put("watermark", ReportPhotoWatermarkConfigJson.encode(
                        ReportPhotoWatermarkConfigV1.fromTemplate(source.photoWatermarkDefaults)))
                    .put("watermarkGps", source.photoWatermarkDefaults.includeGps)
                    .put("omitEmptySections", source.omitEmptyBuiltInSections)
                    .put("photoCompositionV2", source.photoCompositionV2)
                    .put("editorialDesign", source.editorialDesign?.name)
                    .put("scalarTokens", JSONArray(source.scalarTokens.toList()).takeIf { source.omitEmptyBuiltInSections })
                    .put("fieldOrder", JSONArray(source.formFields.map { it.fieldId }).takeIf { source.omitEmptyBuiltInSections })
            })
            .put("blocks", JSONArray(draft.blocks.map(::writeBlock)))
        val encoded = root.toString().toByteArray(Charsets.UTF_8)
        if (encoded.size > MAX_BYTES) throw IOException("Draf terlalu besar untuk disimpan.")
        val stream = file.startWrite()
        try {
            stream.write(encoded)
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    private fun readChecklistResponseMode(json: JSONObject): com.fotolapor.poc.docx.ChecklistResponseMode =
        json.optionalString("checklistResponseMode")?.let(com.fotolapor.poc.docx.ChecklistResponseMode::valueOf)
            ?: com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK

    private fun writeBlock(block: CustomTemplateBlock): JSONObject = JSONObject()
        .put("id", block.id).put("kind", block.kind.name).put("content", block.content)
        .put("fieldName", block.fieldName).put("fieldLabel", block.fieldLabel).put("columns", block.columns)
        .put("fieldId", block.fieldId).put("type", block.fieldType.name).put("required", block.fieldRequired)
        .put("options", JSONArray(block.fieldOptions.map { JSONObject().put("id", it.id).put("label", it.label) }))
        .put("checklistResponseMode", block.checklistResponseMode.name.takeUnless {
            block.checklistResponseMode == com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK
        })
        .put("category", block.photoCategoryId).put("categoryLabel", block.photoCategoryLabel)
        .put("showTitle", block.showTitle).put("pairRepeat", block.pairRepeat)
        .put("pairRequired", block.pairRequired).put("pairStudioRules", block.pairStudioRules)
        .put("footerPageNumbers", block.footerShowPageNumbers)
        .put("headingRole", block.headingRole?.name)
        .put("heroGallery", if (block.heroGallery) true else null)
        .put("threePhotoGallery", if (block.threePhotoGallery) true else null)
        .put("explicitPhotoCategory", if (block.explicitPhotoCategory) true else null)
        .put("staticTableRows", block.tableRows.takeIf { it.isNotEmpty() }?.let { rows ->
            JSONArray(rows.map { JSONArray(it) })
        })
        .put("staticTableFields", block.tableFields.takeIf { it.isNotEmpty() }?.let { fields ->
            JSONArray(fields.map { field ->
                JSONObject().put("id", field.fieldId).put("type", field.type.name)
                    .put("label", field.label).put("required", field.required)
                    .put("options", JSONArray(field.options.map { JSONObject().put("id", it.id).put("label", it.label) }))
                    .put("table", field.table?.let(::writeTableSettings))
                    .put("checklistResponseMode", field.checklistResponseMode.name.takeUnless {
                        field.checklistResponseMode == com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK
                    })
            })
        })
        .put("logoSettings", block.logoSettings?.let {
            JSONObject().put("size", it.size.name).put("alignment", it.alignment.name)
        })
        .put("table", block.tableSettings?.let(::writeTableSettings))
        .put("gridStyle", block.photoGridStyle?.let {
            JSONObject().put("ratio", it.aspectRatio.name).put("size", it.size.name).put("gap", it.gapPoints)
                .put("caption", it.showCaption).put("number", it.showNumber).put("border", it.showBorder)
        })
        .put("noteAppearance", block.noteAppearance?.let {
            JSONObject().put("border", it.showBorder).put("background", it.showBackground)
        })
        .put("canvas", JSONArray(block.canvasElements.map(::writeElement)))

    private fun readBlock(json: JSONObject): CustomTemplateBlock = CustomTemplateBlock(
        id = json.getString("id"), kind = CustomTemplateBlockKind.valueOf(json.getString("kind")),
        content = json.getString("content"), fieldName = json.getString("fieldName"),
        fieldLabel = json.getString("fieldLabel"), columns = json.getInt("columns"),
        fieldId = json.getString("fieldId"), fieldType = ReportFieldType.valueOf(json.getString("type")),
        fieldRequired = json.getBoolean("required"),
        noteAppearance = json.optJSONObject("noteAppearance")?.let {
            com.fotolapor.poc.docx.TemplateNoteAppearance(
                showBorder = it.getBoolean("border"),
                showBackground = it.getBoolean("background"),
            )
        },
        fieldOptions = json.getJSONArray("options").mapObjects { TemplateFieldOption(it.getString("id"), it.getString("label")) },
        checklistResponseMode = readChecklistResponseMode(json),
        photoCategoryId = json.getString("category"), photoCategoryLabel = json.optionalString("categoryLabel"),
        showTitle = json.getBoolean("showTitle"), pairRepeat = json.getBoolean("pairRepeat"),
        pairRequired = json.getBoolean("pairRequired"), pairStudioRules = json.getBoolean("pairStudioRules"),
        footerShowPageNumbers = json.optBoolean("footerPageNumbers", true),
        headingRole = json.optionalString("headingRole")?.let(com.fotolapor.poc.docx.PageHeadingRole::valueOf),
        heroGallery = json.optBoolean("heroGallery"),
        threePhotoGallery = json.optBoolean("threePhotoGallery"),
        explicitPhotoCategory = json.optBoolean("explicitPhotoCategory"),
        tableRows = json.optJSONArray("staticTableRows")?.let { rows ->
            List(rows.length()) { index ->
                rows.getJSONArray(index).let { cells -> List(cells.length(), cells::getString) }
            }
        }.orEmpty(),
        tableFields = json.optJSONArray("staticTableFields")?.mapObjects { field ->
            TemplateFieldDefinition(
                field.getString("id"), ReportFieldType.valueOf(field.getString("type")),
                field.getString("label"), field.getBoolean("required"),
                field.getJSONArray("options").mapObjects { TemplateFieldOption(it.getString("id"), it.getString("label")) },
                field.optJSONObject("table")?.let(::readTableSettings),
                checklistResponseMode = readChecklistResponseMode(field),
            )
        }.orEmpty(),
        logoSettings = json.optJSONObject("logoSettings")?.let {
            TemplateLogoSettings(
                size = TemplateLogoSize.valueOf(it.getString("size")),
                alignment = TemplateLogoAlignment.valueOf(it.getString("alignment")),
            )
        },
        tableSettings = json.optJSONObject("table")?.let(::readTableSettings),
        canvasElements = json.getJSONArray("canvas").mapObjects(::readElement),
        photoGridStyle = json.optJSONObject("gridStyle")?.let {
            com.fotolapor.poc.docx.PhotoGridStyle(
                aspectRatio = com.fotolapor.poc.docx.PhotoGridAspectRatio.valueOf(it.getString("ratio")),
                size = com.fotolapor.poc.docx.PhotoGridSize.valueOf(it.getString("size")),
                gapPoints = it.getInt("gap"), showCaption = it.getBoolean("caption"),
                showNumber = it.getBoolean("number"), showBorder = it.getBoolean("border"),
            )
        },
    )

    private fun writeTableSettings(table: com.fotolapor.poc.docx.RepeatableTableSettings): JSONObject =
        JSONObject().put("header", table.showHeader).put("borders", table.showBorders).put("repeat", table.repeatHeader)
            .put("columnTypes", JSONObject(table.columnTypes.mapValues { it.value.name }))
            .put("columnWeights", JSONObject(table.columnWeights))
            .put("headerFill", table.headerFillColor)
            .put("alignments", JSONObject(table.columnAlignments.mapValues { it.value.name }))
            .put("rowHeight", table.minimumRowHeightPoints)
            .put("allowAddRows", table.allowReportAddRows)
            .put("sampleRows", table.sampleRows?.let { rows -> JSONArray(rows.map { JSONObject(it) }) })

    private fun readTableSettings(json: JSONObject): com.fotolapor.poc.docx.RepeatableTableSettings {
        val columns = json.getJSONObject("columnTypes")
        val weights = json.optJSONObject("columnWeights")
        val alignments = json.optJSONObject("alignments")
        return com.fotolapor.poc.docx.RepeatableTableSettings(
            columnTypes = columns.keys().asSequence().associateWith { id ->
                com.fotolapor.poc.docx.TableColumnType.valueOf(columns.getString(id))
            },
            showHeader = json.getBoolean("header"), showBorders = json.getBoolean("borders"),
            repeatHeader = json.getBoolean("repeat"),
            columnWeights = if (weights == null) emptyMap() else
                weights.keys().asSequence().associateWith { id -> weights.getInt(id) },
            headerFillColor = if (json.isNull("headerFill")) null else json.getInt("headerFill"),
            columnAlignments = alignments?.let { values ->
                values.keys().asSequence().associateWith { id ->
                    com.fotolapor.poc.docx.TableColumnAlignment.valueOf(values.getString(id))
                }
            }.orEmpty(),
            minimumRowHeightPoints = json.optInt("rowHeight", com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS),
            allowReportAddRows = json.optBoolean("allowAddRows", true),
            sampleRows = json.optJSONArray("sampleRows")?.mapObjects { row ->
                row.keys().asSequence().associateWith { id -> row.getString(id) }
            },
        )
    }

    private fun writeElement(element: CanvasElement): JSONObject = JSONObject()
        .put("id", element.id).put("kind", element.kind.name)
        .put("x", element.leftPt).put("y", element.topPt).put("w", element.widthPt).put("h", element.heightPt)
        .put("text", element.text).put("role", element.textRole.name).put("align", element.align.name)
        .put("category", element.photoCategoryId).put("fill", element.fillColor).put("layer", element.z)
        .put("font", element.typography.fontFamily.name).put("size", element.typography.fontSizePt)
        .put("bold", element.typography.bold).put("italic", element.typography.italic)
        .put("underline", element.typography.underline)

    private fun readElement(json: JSONObject): CanvasElement = CanvasElement(
        id = json.getString("id"), kind = CanvasElementKind.valueOf(json.getString("kind")),
        leftPt = json.getDouble("x").toFloat(), topPt = json.getDouble("y").toFloat(),
        widthPt = json.getDouble("w").toFloat(), heightPt = json.getDouble("h").toFloat(),
        text = json.getString("text"), textRole = CanvasTextRole.valueOf(json.getString("role")),
        align = CanvasAlign.valueOf(json.getString("align")), photoCategoryId = json.getString("category"),
        fillColor = json.getInt("fill"), z = json.getInt("layer"), typography = CanvasTypography(
            fontFamily = CanvasFontFamily.valueOf(json.getString("font")),
            fontSizePt = if (json.isNull("size")) null else json.getDouble("size").toFloat(),
            bold = if (json.isNull("bold")) null else json.getBoolean("bold"),
            italic = if (json.isNull("italic")) null else json.getBoolean("italic"),
            underline = json.getBoolean("underline"),
        ),
    )

    private fun JSONObject.optionalString(key: String): String? = if (isNull(key)) null else getString(key)
    private fun <T> JSONArray.mapObjects(read: (JSONObject) -> T): List<T> = List(length()) { read(getJSONObject(it)) }

    private companion object { const val MAX_BYTES = 20 * 1024 * 1024 }
}
