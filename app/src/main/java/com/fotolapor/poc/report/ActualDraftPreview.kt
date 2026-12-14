package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A read-only, uncommitted draft, not another export path. Pair and finish confirmations stay in Review. */
@Composable
internal fun ActualDraftPreview(
    report: ReportDraft,
    photos: PhotoRepository,
    onBack: () -> Unit,
) {
    var index by rememberSaveable(report.id, report.revision) { mutableIntStateOf(0) }
    var retry by rememberSaveable { mutableIntStateOf(0) }
    val maxEdge = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx().coerceIn(600, 1440)
    }
    FullDocumentDialog(onBack) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            DesignHeading("Preview · Draf", report.title, onBack)
            val document = loadDraftPart(report, retry) {
                val source = photos.photosForReport(report.id)
                val watermark = photos.loadPhotoWatermarkSettings(report.id)
                val evidence = photos.evidenceStatesForReport(report.id)
                val lines = photos.frozenWatermarkLinesForReport(report.id)
                val stamped = photos.preStampedPhotoIdsForReport(report.id)
                val plan = requireNotNull(ReportPreviewCompiler.compile(
                    report = report,
                    orderedPhotos = source,
                    photoWatermarkConfig = watermark.config,
                    photoPlacements = source.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
                    evidenceStates = evidence,
                    frozenWatermarkLines = lines,
                    preStampedPhotoIds = stamped,
                ).plan)
                check(plan.pages.isNotEmpty())
                DraftPlan(plan, source.associateBy { it.id }, TemplateImageRenderer.decodePreviewImages(plan))
            }
            val current = document?.getOrNull()
            if (current == null) {
                DraftState(document != null, Modifier.weight(1f).fillMaxWidth()) { retry++ }
            } else {
                val pages = current.plan.pages
                val position = index.coerceIn(0, pages.lastIndex)
                val page = pages[position]
                val assets = loadDraftPart(page, maxEdge) {
                    page.elements.filterIsInstance<LayoutElement.Photo>().associate { item ->
                        val id = item.photo.id
                        id to requireNotNull(photos.previewBitmap(current.source.getValue(id), maxEdge))
                    }
                }
                val loaded = assets?.getOrNull()
                if (loaded == null) {
                    DraftState(assets != null, Modifier.weight(1f).fillMaxWidth()) { retry++ }
                } else DocumentPageViewport(
                    page, current.images, loaded, position, pages.size, onPage = { index = it },
                    description = "Foto laporan · halaman ${position + 1} dari ${pages.size}",
                    tag = "draft-preview", modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

private data class DraftPlan(
    val plan: LayoutPlan,
    val source: Map<String, PhotoEntity>,
    val images: Map<String, Bitmap>,
)

@Composable
private fun <T : Any> loadDraftPart(owner: Any, revision: Int, read: suspend () -> T): Result<T>? =
    key(owner, revision) {
        val value by produceState<Result<T>?>(null) {
            value = try {
                Result.success(withContext(Dispatchers.IO) { read() })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
        value
    }

@Composable
private fun DraftState(error: Boolean, modifier: Modifier, retry: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (error) Column(
            Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Draf belum dapat ditampilkan. Periksa foto dan data laporan.", color = MaterialTheme.colorScheme.error)
            Button(onClick = retry, modifier = Modifier.heightIn(min = 48.dp).testTag("draft-preview-retry")) {
                Text("Coba lagi")
            }
        } else CircularProgressIndicator()
    }
}
