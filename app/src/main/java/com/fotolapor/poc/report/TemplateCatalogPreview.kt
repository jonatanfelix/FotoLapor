package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.layout.LayoutException
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.template.StoredTemplate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

internal sealed interface TemplateCatalogSelection {
    data class BuiltIn(val template: BuiltInTemplate) : TemplateCatalogSelection
    data class Custom(val template: StoredTemplate) : TemplateCatalogSelection
}

private data class TemplateCatalogPreviewContent(
    val name: String,
    val schemaVersion: Int,
    val contentRevision: Int,
    val layoutPlan: LayoutPlan,
    val samplePhotoCount: Int,
    val displayedPhotoCount: Int,
)

private data class TemplateCatalogPreviewState(
    val content: TemplateCatalogPreviewContent? = null,
    val images: Map<String, Bitmap> = emptyMap(),
    val photoBitmaps: List<Map<String, Bitmap>> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

@Composable
internal fun TemplateCatalogPreviewScreen(
    selection: TemplateCatalogSelection?,
    viewModel: ReportHomeViewModel,
    onBack: () -> Unit,
    onUseBuiltIn: (BuiltInTemplate) -> Unit,
    onUseCustom: (StoredTemplate) -> Unit,
    onDuplicate: () -> Unit,
) {
    val stateHolder = remember { mutableStateOf(TemplateCatalogPreviewState()) }
    val state = stateHolder.value
    var retryNonce by remember { mutableStateOf(0) }
    val context = LocalContext.current

    DisposableEffect(stateHolder) {
        onDispose { recycleCatalogPreviewImages(stateHolder.value.images) }
    }
    LaunchedEffect(selection, retryNonce) {
        val previousImages = stateHolder.value.images
        stateHolder.value = TemplateCatalogPreviewState(loading = selection != null)
        recycleCatalogPreviewImages(previousImages)
        if (selection == null) return@LaunchedEffect

        val decodedImagesHolder = AtomicReference<Map<String, Bitmap>?>(null)
        try {
            val content = when (selection) {
                is TemplateCatalogSelection.BuiltIn -> withContext(Dispatchers.Default) {
                    val template = selection.template
                    val sampleValues = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template)
                    val document = ReportPreviewCompiler.builtInTemplateDocument(
                        template = template,
                        scalarValues = template.metadataFields.associateWith {
                            sampleValues[it] ?: "Data contoh"
                        },
                    )
                    val preview = DocxTemplateCandidatePreviewBuilder.create(
                        document,
                        scalarValuesOverrides = sampleValues,
                    )
                    TemplateCatalogPreviewContent(
                        name = template.name,
                        schemaVersion = template.schemaVersion,
                        contentRevision = template.contentRevision,
                        layoutPlan = preview.layoutPlan,
                        samplePhotoCount = preview.samplePhotoCount,
                        displayedPhotoCount = preview.displayedPhotoCount,
                    )
                }
                is TemplateCatalogSelection.Custom -> {
                    val revision = viewModel.loadCustomTemplateRevision(selection.template)
                    withContext(Dispatchers.Default) {
                        val preview = DocxTemplateCandidatePreviewBuilder.create(revision.document)
                        TemplateCatalogPreviewContent(
                            name = revision.metadata.name,
                            schemaVersion = revision.metadata.schemaVersion,
                            contentRevision = revision.metadata.contentRevision,
                            layoutPlan = preview.layoutPlan,
                            samplePhotoCount = preview.samplePhotoCount,
                            displayedPhotoCount = preview.displayedPhotoCount,
                        )
                    }
                }
            }
            val appContext = context.applicationContext
            val images = withContext(Dispatchers.IO) {
                TemplateImageRenderer.decodePreviewImages(content.layoutPlan).also(decodedImagesHolder::set)
            }
            val photoBitmaps = withContext(Dispatchers.IO) {
                content.layoutPlan.pages.map { page ->
                    TemplatePreviewPhotoCache.decodeForPage(appContext, page)
                }
            }
            currentCoroutineContext().ensureActive()
            stateHolder.value = TemplateCatalogPreviewState(
                content = content,
                images = images,
                photoBitmaps = photoBitmaps,
            )
            decodedImagesHolder.compareAndSet(images, null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            stateHolder.value = TemplateCatalogPreviewState(error = templateCatalogPreviewFailure(failure))
        } finally {
            decodedImagesHolder.getAndSet(null)?.let(::recycleCatalogPreviewImages)
        }
    }

    val content = state.content
    val pages = content?.layoutPlan?.pages.orEmpty()

    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("saved-template-preview-back"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text("Preview Template", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pages.isNotEmpty()) {
                            val summaryPage = pages.first()
                            Canvas(
                                modifier = Modifier.width(56.dp)
                                    .aspectRatio(summaryPage.widthPoints / summaryPage.heightPoints)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                drawIntoCanvas { composeCanvas ->
                                    TemplatePagePreviewRenderer.draw(
                                        canvas = composeCanvas.nativeCanvas,
                                        page = summaryPage,
                                        scaleX = size.width / summaryPage.widthPoints,
                                        scaleY = size.height / summaryPage.heightPoints,
                                        previewImages = state.images,
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                content?.name ?: selection?.displayName().orEmpty(),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                selection?.subtitle().orEmpty(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (selection is TemplateCatalogSelection.Custom && content != null) {
                                Text(
                                    "Schema ${content.schemaVersion} · revisi ${content.contentRevision}",
                                    modifier = Modifier.testTag("saved-template-preview-revision"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                when (selection) {
                                    is TemplateCatalogSelection.BuiltIn -> onUseBuiltIn(selection.template)
                                    is TemplateCatalogSelection.Custom -> onUseCustom(selection.template)
                                    null -> Unit
                                }
                            },
                            enabled = content != null && selection != null,
                            modifier = Modifier.weight(1.45f).heightIn(min = 48.dp)
                                .testTag("saved-template-preview-use"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) { Text("Gunakan Template", maxLines = 1) }
                        OutlinedButton(
                            onClick = { onDuplicate() },
                            enabled = content != null && selection != null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("saved-template-preview-duplicate"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) { Text("Duplikasi", maxLines = 1) }
                    }
                    if (selection is TemplateCatalogSelection.BuiltIn) {
                        Text(
                            "Duplikasi membuka salinan desain untuk diedit tanpa mengubah template bawaan.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (content != null) {
                        Text(
                            "Data contoh · ${content.samplePhotoCount} foto portrait/landscape",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "Foto contoh ditempatkan: ${content.displayedPhotoCount}",
                            modifier = Modifier.testTag("saved-template-preview-sample-count"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            when {
                selection == null -> Text(
                    "Preview tidak tersedia setelah pemulihan sesi. Kembali ke daftar template untuk memilih ulang.",
                    color = MaterialTheme.colorScheme.error,
                )
                state.loading -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Menyusun preview offline…")
                    }
                }
                state.error != null -> {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(
                        onClick = { retryNonce++ },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("saved-template-preview-retry"),
                    ) { Text("Coba lagi") }
                }
                content != null && pages.isEmpty() -> Text(
                    "Template tidak menghasilkan halaman preview yang dapat ditampilkan.",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (content != null) {
                Text(
                    "Preview di atas memakai data contoh. Laporan asli memakai data pekerjaan dan foto Anda.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            pages.forEachIndexed { index, page ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CatalogPreviewPage(
                            page = page,
                            images = state.images,
                            photoBitmaps = state.photoBitmaps.getOrNull(index).orEmpty(),
                            pageIndex = index,
                            pageCount = pages.size,
                            zoomFraction = 1f,
                        )
                        Text(
                            "Halaman ${index + 1} dari ${pages.size}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogPreviewPage(
    page: LayoutPage,
    images: Map<String, Bitmap>,
    photoBitmaps: Map<String, Bitmap> = emptyMap(),
    pageIndex: Int,
    pageCount: Int,
    zoomFraction: Float,
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier.fillMaxWidth(zoomFraction)
                .aspectRatio(page.widthPoints / page.heightPoints)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .semantics { contentDescription = "Halaman ${pageIndex + 1}, footer Generated with FotoLapor" }
                .testTag("saved-template-preview-page-$pageIndex"),
        ) {
            drawIntoCanvas { composeCanvas ->
                TemplatePagePreviewRenderer.draw(
                    canvas = composeCanvas.nativeCanvas,
                    page = page,
                    scaleX = size.width / page.widthPoints,
                    scaleY = size.height / page.heightPoints,
                    previewImages = images,
                    photoBitmaps = photoBitmaps,
                    pageIndex = pageIndex,
                    pageCount = pageCount,
                )
            }
        }
    }
}

private fun TemplateCatalogSelection.displayName(): String = when (this) {
    is TemplateCatalogSelection.BuiltIn -> template.name
    is TemplateCatalogSelection.Custom -> template.name
}

private fun TemplateCatalogSelection.subtitle(): String = when (this) {
    is TemplateCatalogSelection.BuiltIn -> template.purpose
    is TemplateCatalogSelection.Custom ->
        "Template saya · revisi ${template.contentRevision}"
}

private fun templateCatalogPreviewFailure(failure: Exception): String = when (failure) {
    is LayoutException -> "Tata letak template tidak dapat dipratinjau: ${failure.message ?: "struktur halaman tidak didukung"}."
    else -> "Revisi template tidak dapat dipratinjau. Gunakan template bawaan atau impor ulang dokumen yang valid."
}

private fun recycleCatalogPreviewImages(images: Map<String, Bitmap>) {
    images.values.distinct().forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
}
