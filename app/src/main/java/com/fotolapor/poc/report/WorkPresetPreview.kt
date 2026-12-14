package com.fotolapor.poc.report

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only the local catalogs are read. The active job is deliberately not a preview input. */
internal data class WorkWatermarks(
    val quick: ReportPhotoWatermarkConfigV1? = null,
    val named: List<WatermarkPreset> = emptyList(),
    val failed: Boolean = false,
) {
    fun preview(preset: AutoLaporPreset, profile: AutoLaporProfileRow): WorkStampPreview? {
        if (quick == null) return null
        val selected = try {
            named.workStamp(preset.watermarkId)
        } catch (_: IllegalArgumentException) {
            return null
        } catch (_: IllegalStateException) {
            return null
        }
        val config = preset.workSnapshotStamp(profile, selected?.config, quick)
        val identity = preset.workProfile(profile).forCamera().copy(
            job = preset.title.ifBlank { preset.name }, stage = preset.options.displayStages.values.first(),
        )
        return WorkStampPreview(selected?.name ?: "Kamera · " + config.style.design.label, config, identity)
    }
}

internal data class WorkStampPreview(
    val name: String,
    val config: ReportPhotoWatermarkConfigV1,
    val identity: CameraStampContext,
) {
    fun fields(): String = with(config) {
        if (!enabled) return@with "Watermark nonaktif"
        buildList {
            if (includeDate) add("Tanggal")
            if (includeTime) add("Waktu")
            if (includeJob) add("Judul")
            if (style.includeStage) add("Tahap")
            if (includeLocation) add("Lokasi bila diisi")
            if (style.includeCustomer) add("Pelanggan bila diisi")
            if (includeStaff && identity.operator != null) add("Petugas")
            if (style.includeCompany && identity.company != null) add("Perusahaan")
            if (style.includeContact && listOf(identity.phone, identity.email, identity.address).any { it != null }) {
                add("Kontak")
            }
            if (if (style.useProfileLogo) identity.logoPngBase64 != null else style.logoPngBase64 != null) add("Logo")
            if (style.showEvidenceStamp) add("Cap bukti")
        }.joinToString(" · ").ifBlank { "Tanpa informasi tambahan" }
    }
}

@Composable
internal fun rememberWorkWatermarks(repository: AutoLaporRepository?): WorkWatermarks {
    val app = LocalContext.current.applicationContext
    val catalog by produceState(WorkWatermarks(), app, repository) {
        value = try {
            withContext(Dispatchers.IO) {
                WorkWatermarks(
                    repository?.quickWorkStamp() ?: ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD),
                    WatermarkPresetStore(app).list(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WorkWatermarks(failed = true)
        }
    }
    return catalog
}

@Composable
internal fun WorkWatermarkExample(
    sources: WorkWatermarks, preview: WorkStampPreview?, examplePresetId: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    when {
        sources.failed -> Text("Watermark tidak terbaca. Buka lagi setelah memeriksa pengaturan Kamera.",
            style = type.bodyMedium, color = colors.error)
        sources.quick == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        preview == null -> Text("Watermark sudah tidak tersedia. Pilih desain lain di pengaturan preset.",
            style = type.bodyMedium, color = colors.error)
        else -> {
            Text("Contoh watermark · " + preview.name, style = type.titleSmall)
            StampScenePreview(
                preview.config, preview.identity,
                Modifier.fillMaxWidth().aspectRatio(1.6f).clip(MaterialTheme.shapes.medium)
                    .testTag("work-watermark"),
                scene = if (examplePresetId.usesPrinterExample()) PRINTER_EXAMPLE_SCENE else "day_wide",
            )
            Text(preview.fields(), style = type.bodySmall, color = colors.onSurfaceVariant)
            if (preview.config.style.design == StampDesign.COORDINATES) {
                Text("Koordinat hanya ilustrasi. Preset tidak mengaktifkan GPS.",
                    style = type.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

internal fun AutoLaporPreset.reportFields(saved: AutoLaporProfileRow): String {
    val profile = workProfile(saved)
    val data = profile.brand(options.templateDefaults())
    return buildList {
        add("Judul")
        if (data.templateId == PAIR_FORMAT || data.show(ReportPiece.STAGE)) add("Tahap")
        if (data.show(ReportPiece.DATE)) add("Tanggal")
        if (data.show(ReportPiece.STAFF) && profile.reportOperator() != "-") add("Petugas")
        if (data.show(ReportPiece.CUSTOMER)) add("Pelanggan bila diisi")
        if (data.show(ReportPiece.LOCATION)) add("Lokasi bila diisi")
        if (data.show(ReportPiece.BRAND) && data.company.isNotEmpty()) add("Perusahaan")
        if (data.show(ReportPiece.BRAND) && data.logoPngBase64.isNotEmpty()) add("Logo")
        if (data.show(ReportPiece.CONTACT) &&
            (data.phone.isNotBlank() || data.email.isNotBlank() || data.address.isNotBlank())) add("Kontak")
        if (data.accentHex.isNotBlank()) add("Aksen")
    }.joinToString(" · ")
}
