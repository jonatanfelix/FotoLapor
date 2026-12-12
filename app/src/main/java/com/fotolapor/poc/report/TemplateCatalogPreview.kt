package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.layout.LayoutException
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.TemplatePagePreviewRenderer
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Both catalog entry points use the actual revision's document shape (no illustrative-only
 * rows). Pass demo values through BOTH compilation stages, or token expansion falls back to
 * the generic warehouse title even when a technician or sales template was selected.
 */
internal fun builtInCatalogSample(template: BuiltInTemplate): DocxTemplateCandidatePreview {
    val values = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template)
    val document = ReportPreviewCompiler.builtInTemplateDocument(
        template = template,
        scalarValues = values,
        sampleData = false,
    )
    return DocxTemplateCandidatePreviewBuilder.create(document, scalarValuesOverrides = values)
}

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
                    val preview = builtInCatalogSample(template)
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
    val ready = selection != null && pages.isNotEmpty()
    val fontScale = LocalDensity.current.fontScale
    val stackActions = LocalConfiguration.current.screenWidthDp / fontScale < 345f

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Let large type and short landscape windows scroll rather than squeezing the document
        // into a sliver. In a regular phone viewport the entire sheet fits above pinned actions.
        val compactHeight = maxHeight / fontScale < 410.dp
        val shortStageHeight = minOf(maxWidth * 1.25f, 420.dp)
        Column(
            modifier = if (compactHeight) Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                else Modifier.fillMaxSize(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("saved-template-preview-back"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
                Column(Modifier.weight(1f)) {
                    Text("Preview Template", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = content?.name ?: selection?.displayName().orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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
            val stage = if (compactHeight) Modifier.height(shortStageHeight) else Modifier.weight(1f)
            Box(
                modifier = stage.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    selection == null -> Text(
                        "Preview tidak tersedia setelah pemulihan sesi. Kembali ke daftar template untuk memilih ulang.",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                    state.loading -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Menyusun preview offline.")
                    }
                    state.error != null -> Column(
                        Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(state.error, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(
                            onClick = { retryNonce++ },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("saved-template-preview-retry"),
                        ) { Text("Coba lagi") }
                    }
                    content != null && pages.isEmpty() -> Text(
                        "Template tidak menghasilkan halaman preview yang dapat ditampilkan.",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                    pages.isNotEmpty() -> CatalogPageDeck(pages, state)
                }
            }
            if (content != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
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

            val actions: @Composable (Modifier, Modifier) -> Unit = { useModifier, duplicateModifier ->
                Button(
                    onClick = {
                        when (selection) {
                            is TemplateCatalogSelection.BuiltIn -> onUseBuiltIn(selection.template)
                            is TemplateCatalogSelection.Custom -> onUseCustom(selection.template)
                            null -> Unit
                        }
                    },
                    enabled = ready,
                    modifier = useModifier.heightIn(min = 48.dp).testTag("saved-template-preview-use"),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) { Text("Gunakan Template") }
                OutlinedButton(
                    onClick = onDuplicate,
                    enabled = ready,
                    modifier = duplicateModifier.heightIn(min = 48.dp).testTag("saved-template-preview-duplicate"),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) { Text("Edit salinan") }
            }
            Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                val inset = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                if (stackActions) {
                    Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        actions(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
                    }
                } else {
                    Row(inset, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        actions(Modifier.weight(1.45f), Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Every tile, swipe and enlargement uses the actual page plan: no illustrated mock documents. */
@Composable
private fun CatalogPageDeck(pages: List<LayoutPage>, state: TemplateCatalogPreviewState) {
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var enlarged by remember { mutableStateOf<Int?>(null) }
    val current = pager.currentPage.coerceIn(pages.indices)
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("saved-template-preview-pager"),
        ) { index ->
            Box(
                modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                CatalogPreviewPage(
                    page = pages[index],
                    state = state,
                    pageIndex = index,
                    pageCount = pages.size,
                    modifier = Modifier.shadow(3.dp)
                        .clickable(role = Role.Button, onClickLabel = "Perbesar halaman") { enlarged = index }
                        .testTag("saved-template-preview-page-$index"),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { scope.launch { pager.animateScrollToPage((current - 1).coerceAtLeast(0)) } },
                enabled = current > 0,
                modifier = Modifier.testTag("saved-template-preview-prev"),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Halaman sebelumnya") }
            Text("${current + 1} / ${pages.size}", style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 8.dp).semantics {
                    contentDescription = "Halaman ${current + 1} dari ${pages.size}"
                })
            IconButton(
                onClick = { scope.launch { pager.animateScrollToPage((current + 1).coerceAtMost(pages.lastIndex)) } },
                enabled = current < pages.lastIndex,
                modifier = Modifier.testTag("saved-template-preview-next"),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Halaman berikutnya") }
            IconButton(
                onClick = { enlarged = current },
                modifier = Modifier.testTag("saved-template-preview-enlarge"),
            ) { Icon(Icons.Filled.Search, "Perbesar halaman") }
        }
    }
    enlarged?.takeIf { it in pages.indices }?.let { index ->
        Dialog(
            onDismissRequest = { enlarged = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                TextButton(
                    onClick = { enlarged = null },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("saved-template-preview-close-zoom"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Text("Tutup perbesaran")
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val zoomWidth = maxWidth * 2f
                    Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        CatalogPreviewPage(
                            page = pages[index],
                            state = state,
                            pageIndex = index,
                            pageCount = pages.size,
                            modifier = Modifier.width(zoomWidth).testTag("saved-template-preview-zoom-page"),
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
    state: TemplateCatalogPreviewState,
    pageIndex: Int,
    pageCount: Int,
    modifier: Modifier,
) {
    Canvas(
        modifier = modifier.aspectRatio(page.widthPoints / page.heightPoints)
            .background(Color.White)
            .semantics { contentDescription = "Halaman ${pageIndex + 1}, footer Generated with FotoLapor" },
    ) {
        drawIntoCanvas { composeCanvas ->
            TemplatePagePreviewRenderer.draw(
                canvas = composeCanvas.nativeCanvas,
                page = page,
                scaleX = size.width / page.widthPoints,
                scaleY = size.height / page.heightPoints,
                previewImages = state.images,
                photoBitmaps = state.photoBitmaps.getOrNull(pageIndex).orEmpty(),
                pageIndex = pageIndex,
                pageCount = pageCount,
            )
        }
    }
}


private fun TemplateCatalogSelection.displayName(): String = when (this) {
    is TemplateCatalogSelection.BuiltIn -> template.name
    is TemplateCatalogSelection.Custom -> template.name
}

private fun templateCatalogPreviewFailure(failure: Exception): String = when (failure) {
    is LayoutException -> "Tata letak template tidak dapat dipratinjau: ${failure.message ?: "struktur halaman tidak didukung"}."
    else -> "Revisi template tidak dapat dipratinjau. Gunakan template bawaan atau impor ulang dokumen yang valid."
}

private fun recycleCatalogPreviewImages(images: Map<String, Bitmap>) {
    images.values.distinct().forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
}
