package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.composeAutoLapor
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDesignCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference

internal const val PRINTER_EXAMPLE_SCENE = "printer-paper-tray"

internal fun String?.usesPrinterExample(): Boolean = this == "printer"

/** Bundled examples only. The picker never opens a project, a camera, or the user's gallery. */
internal data class ReportSampleMedia(
    val scenes: List<Bitmap>,
    val logo: Bitmap,
    val logoBase64: String,
    val captionSubjects: List<String>,
    val title: String?,
) {
    companion object {
        // Only two bounded sample groups; no Activity or personal media is retained.
        private val cache = mutableMapOf<Boolean, WeakReference<ReportSampleMedia>>()

        @Synchronized
        fun load(context: Context, examplePresetId: String? = null): ReportSampleMedia {
            val printer = examplePresetId.usesPrinterExample()
            cache[printer]?.get()?.let { return it }
            val options = BitmapFactory.Options().apply { inSampleSize = 2 }
            val files = if (printer) {
                listOf(PRINTER_EXAMPLE_SCENE, "printer-open-cover").map { "template-preview-photos/$it.jpg" }
            } else {
                listOf("day_wide", "day_tall", "night_wide", "night_tall").map { "watermark_scenes/$it.jpg" }
            }
            val scenes = files.map { path ->
                context.assets.open(path).use { stream ->
                    requireNotNull(BitmapFactory.decodeStream(stream, null, options))
                }
            }
            val subjects = if (printer) listOf("Baki keluaran printer", "Akses kartrid printer")
                else listOf("Unit AC luar", "Rak penyimpanan", "Area proyek", "Menara derek")
            val logo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff13644e.toInt() }
            Canvas(logo).apply {
                drawRoundRect(0f, 0f, 96f, 96f, 24f, 24f, paint)
                paint.color = 0xffffffff.toInt()
                drawRoundRect(19f, 25f, 39f, 74f, 6f, 6f, paint)
                drawRoundRect(46f, 45f, 66f, 74f, 6f, 6f, paint)
                paint.color = 0xffffc46b.toInt()
                drawCircle(65f, 23f, 11f, paint)
            }
            val bytes = ByteArrayOutputStream().use {
                check(logo.compress(Bitmap.CompressFormat.PNG, 100, it))
                it.toByteArray()
            }
            val media = ReportSampleMedia(scenes, logo, Base64.encodeToString(bytes, Base64.NO_WRAP),
                subjects, if (printer) "Contoh servis printer" else null)
            cache[printer] = WeakReference(media)
            return media
        }
    }
}

internal sealed interface ReportSample {
    data object Loading : ReportSample
    data object Unavailable : ReportSample
    data class Ready(
        val plan: LayoutPlan,
        val images: Map<String, Bitmap>,
        val photos: Map<String, Bitmap>,
        val media: ReportSampleMedia,
    ) : ReportSample
}

/** Same immutable template, compiler and AutoLapor plan as export. Never persist this local copy. */
internal fun sampleReport(
    options: AutoLaporSnapshot, media: ReportSampleMedia, withBrand: Boolean = true,
): ReportSample.Ready {
    val example = options.templateDefaults().copy(
        company = if (withBrand) "Ruang Teknik · Contoh" else "",
        logoPngBase64 = if (withBrand) media.logoBase64 else "",
        customer = if (withBrand) "Area operasional" else "",
        accentHex = if (withBrand) "#13644E" else "",
        footerNote = "Ilustrasi susunan foto",
    ).validated()
    val pair = example.templateId == PAIR_FORMAT
    val inspection = example.templateId == INSPECTION_FORMAT
    val fields = mapOf(
        "JUDUL" to (media.title ?: when {
            pair -> "Perbandingan area kerja"
            inspection -> "Inspeksi fasilitas"
            else -> "Kegiatan lapangan"
        }),
        "TANGGAL" to "12 Desember 2026",
        "PETUGAS" to if (withBrand) "Tim Teknik" else "",
        "LOKASI" to "Area A",
    )
    val photos = linkedMapOf<String, Bitmap>()
    val stages = example.stages.keys.toList()
    // Show the same scene on each side. These are illustrative samples, not claims
    // that unrelated photographs document the result of a particular intervention.
    val count = maxOf(4, example.photosPerPage + if (pair) 2 else 1)
    val shots = List(count) { i ->
        val scene = (if (pair) i / 2 else i) % media.scenes.size
        val bitmap = media.scenes[scene]
        val id = "example-$i"
        photos[id] = bitmap
        val stage = if (pair) {
            if (i % 2 == 0) "BEFORE" else "AFTER"
        } else stages[(i * stages.size / count).coerceAtMost(stages.lastIndex)]
        LayoutPhoto(
            id, stage, bitmap.width, bitmap.height,
            caption = media.captionSubjects[scene] + if (pair) " · ilustrasi" else " · Titik ${i + 1}",
            pairId = if (pair) "example-pair-${i / 2}" else null,
        )
    }
    val template = BuiltInTemplates.auto.single { it.id == example.templateId }
    val document = ReportPreviewCompiler.builtInTemplateDocument(template, fields, sampleData = false)
    val plan = LayoutPlanner.composeAutoLapor(document, example, shots, fields)
    check(plan.pages.isNotEmpty())
    val images = plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Image>()
        .associate { it.partName to media.logo }
    return ReportSample.Ready(plan, images, photos, media)
}

@Composable
internal fun rememberReportSample(
    options: AutoLaporSnapshot, retry: Int = 0, withBrand: Boolean = true, examplePresetId: String? = null,
): ReportSample {
    val app = LocalContext.current.applicationContext
    // Changing the grid must not leave a stale rendered page or an enabled Use button.
    return key(options, retry, withBrand, examplePresetId.usesPrinterExample()) {
        val sample by produceState<ReportSample>(ReportSample.Loading, app) {
            value = try {
                val media = withContext(Dispatchers.IO) { ReportSampleMedia.load(app, examplePresetId) }
                withContext(Dispatchers.Default) { sampleReport(options, media, withBrand) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ReportSample.Unavailable
            }
        }
        sample
    }
}

@Composable
internal fun ProfessionalDesignExample(
    options: AutoLaporSnapshot, modifier: Modifier = Modifier, withBrand: Boolean = true,
    examplePresetId: String? = null,
) {
    val design = ReportDesignCatalog.resolve(options)
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (val sample = rememberReportSample(options, withBrand = withBrand, examplePresetId = examplePresetId)) {
            is ReportSample.Ready -> RenderedDocumentPage(
                sample.plan.pages.first(), sample.images, sample.photos, 0, sample.plan.pages.size,
                "Contoh ${design.name}, halaman pertama",
                Modifier.fillMaxSize().testTag("professional-example-${design.id}"),
            )
            ReportSample.Loading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            ReportSample.Unavailable -> Text("Contoh tidak tersedia", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun ProfessionalDesignSummary(
    options: AutoLaporSnapshot, modifier: Modifier = Modifier, withBrand: Boolean = true,
    examplePresetId: String? = null,
) {
    val design = ReportDesignCatalog.resolve(options)
    val family = GalleryFamily.entries.single { it.templateId == options.templateId }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ProfessionalDesignExample(options, Modifier.width(76.dp).height(106.dp), withBrand, examplePresetId)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Contoh · ${family.label}", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            Text(if (options.designId.isEmpty()) "Format awal" else design.name, style = MaterialTheme.typography.titleSmall)
            val grid = if (options.gridId.isEmpty()) "${options.photosPerPage} foto"
                else ReportDesignCatalog.grid(options).label
            Text("$grid per halaman", style = MaterialTheme.typography.bodySmall)
        }
    }
}
