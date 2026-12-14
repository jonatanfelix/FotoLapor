package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.workKey
import com.fotolapor.poc.watermark.*

/** The same stable built-in identities feed Preset, the style picker, and work presets. */
internal val builtInWatermarkDesigns = StampDesign.entries.filterNot { it == StampDesign.LEGACY }

/**
 * A ready-to-use recipe starts clean. Retain the user's visual evidence opt-out,
 * never a past job's note, logo bitmap, source code, or location consent.
 * Unlike a style adjustment in Isi, this value can be applied directly or edited as a copy.
 * The profile logo flag is resolved against the authorized profile only at capture.
 */
internal fun builtInWatermarkPreset(
    design: StampDesign,
    showEvidenceStamp: Boolean = true,
): WatermarkPreset {
    val recipe = curatedStamp(design, ReportPhotoWatermarkConfigV1())
    return WatermarkPreset(
        design.workKey(), design.label,
        recipe.copy(style = recipe.style.copy(showEvidenceStamp = showEvidenceStamp)),
    )
}

/**
 * One catalog for the designer and work presets. Entries are editable values, not flattened pictures.
 * No location permission, contact detail, or device setting is changed by browsing or applying a style.
 */
internal fun curatedStamp(
    design: StampDesign,
    old: ReportPhotoWatermarkConfigV1,
): ReportPhotoWatermarkConfigV1 {
    if (design == StampDesign.LEGACY) return old
    val original = old.style
    val style = PhotoWatermarkStyle.FIELD.copy(
        design = design, catalogLayout = true, catalogRevision = 2, includeStage = false,
        showEvidenceStamp = original.showEvidenceStamp,
        logoPngBase64 = original.logoPngBase64, useProfileLogo = false,
        datePattern = original.datePattern, clock12 = original.clock12,
    )
    val base = old.copy(
        enabled = true, includeDate = true, includeTime = true, includeStaff = false,
        includeJob = false, includeLocation = false, style = style,
    )
    return when (design) {
        StampDesign.MINIMAL -> base.copy(style = style.copy(
            textScale = 102, backgroundOpacity = 0, padding = 22, margin = 4,
        ))
        StampDesign.CLOCK -> base.copy(style = style.copy(
            panelRgb = 0x0e1b22, textRgb = 0xf4fff9, textScale = 105, backgroundOpacity = 89, padding = 56, datePattern = StampDate.LONG,
        ))
        StampDesign.EDITORIAL -> base.copy(includeJob = true, includeStaff = true, style = style.copy(
            panelRgb = 0x241c17, textRgb = 0xfff6e3, backgroundOpacity = 84, font = StampFont.SERIF,
            padding = 72, spacing = 23, datePattern = StampDate.LONG, corner = PhotoWatermarkCorner.TOP_LEFT,
        ))
        StampDesign.STRIP -> base.copy(includeJob = true, style = style.copy(
            center = StampCenter.BOTTOM, alignment = StampAlignment.CENTER, padding = 43,
            textScale = 103, backgroundOpacity = 87, panelRgb = 0x092c36,
        ))
        StampDesign.CORNER -> base.copy(style = style.copy(
            textScale = 103, padding = 62, panelRgb = 0x192126, alignment = StampAlignment.CENTER,
            corner = PhotoWatermarkCorner.TOP_RIGHT, font = StampFont.MONO, datePattern = StampDate.NUMERIC,
        ))
        StampDesign.COMPANY -> base.copy(includeStaff = true, includeJob = true, style = style.copy(
            includeCompany = true, panelRgb = 0xf7fbf9, textRgb = 0x102e29, logoSize = 12, spacing = 16,
            useProfileLogo = original.logoPngBase64 == null, padding = 68, backgroundOpacity = 94,
        ))
        StampDesign.SPLIT -> base.copy(includeLocation = true, style = style.copy(
            includeCompany = true, center = StampCenter.BOTTOM, alignment = StampAlignment.RIGHT,
            useProfileLogo = original.logoPngBase64 == null, backgroundOpacity = 89, logoSize = 10,
            padding = 50, spacing = 16, textScale = 105, panelRgb = 0x102a2d,
        ))
        StampDesign.FIELD -> base.copy(includeLocation = true, includeJob = true, style = style.copy(
            includeStage = true, textScale = 102, padding = 58, spacing = 18,
            panelRgb = 0x09281f, backgroundOpacity = 88,
        ))
        StampDesign.TECHNICAL -> base.copy(includeStaff = true, includeLocation = true, style = style.copy(
            font = StampFont.MONO, textScale = 98, bold = false, padding = 57, spacing = 16,
            panelRgb = 0x102132, corner = PhotoWatermarkCorner.BOTTOM_RIGHT, backgroundOpacity = 94,
        ))
        StampDesign.LOCATION -> base.copy(includeLocation = true, includeJob = true, style = style.copy(
            padding = 62, spacing = 17, backgroundOpacity = 94, panelRgb = 0xf2f8eb, textRgb = 0x10372e,
        ))
        StampDesign.COORDINATES -> base.copy(includeLocation = true, style = style.copy(
            font = StampFont.MONO, panelRgb = 0x0d222f, textRgb = 0xdff7fc, spacing = 16,
            corner = PhotoWatermarkCorner.TOP_LEFT, textScale = 96, backgroundOpacity = 92,
        ))
        StampDesign.PANEL -> base.copy(includeStaff = true, includeJob = true, includeLocation = true,
            style = style.copy(
                includeCompany = true, includeCustomer = true, panelRgb = 0x182839,
                font = StampFont.SANS, textScale = 95, backgroundOpacity = 94, padding = 60, spacing = 14,
            ))
        StampDesign.INSPECTION -> base.copy(includeJob = true, includeStaff = true, style = style.copy(
            includeCustomer = true, textRgb = 0x36200c, panelRgb = 0xffedbf, backgroundOpacity = 96,
            corner = PhotoWatermarkCorner.BOTTOM_RIGHT, padding = 66, spacing = 19,
        ))
        StampDesign.STAGE -> base.copy(includeJob = true, style = style.copy(
            includeStage = true, panelRgb = 0x123f36, textRgb = 0xd6ffec, backgroundOpacity = 94,
            corner = PhotoWatermarkCorner.TOP_LEFT, padding = 52,
        ))
        StampDesign.VERTICAL -> base.copy(includeStaff = true, includeJob = true, style = style.copy(
            includeCompany = true, useProfileLogo = original.logoPngBase64 == null, logoSize = 10,
            alignment = StampAlignment.RIGHT, corner = PhotoWatermarkCorner.BOTTOM_RIGHT,
            textScale = 94, padding = 54, spacing = 17, panelRgb = 0x251e35, backgroundOpacity = 90,
        ))
        StampDesign.EVIDENCE -> base.copy(style = style.copy(
            textScale = 91, padding = 43, spacing = 8, font = StampFont.MONO, panelRgb = 0x0d1b24,
            corner = PhotoWatermarkCorner.BOTTOM_RIGHT, alignment = StampAlignment.RIGHT, backgroundOpacity = 90,
        ))
        StampDesign.LEGACY -> old
    }
}
