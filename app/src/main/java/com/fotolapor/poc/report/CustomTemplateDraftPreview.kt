package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutEditOwners
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPageOrigin
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference

private data class DraftPreviewState(
    val plan: LayoutPlan? = null,
    val images: Map<String, Bitmap> = emptyMap(),
    val photoBitmaps: Map<String, Bitmap> = emptyMap(),
    val loading: Boolean = false,
    val error: String? = null,
)

@Composable
internal fun CustomTemplateDraftPreview(
    blocks: List<CustomTemplateBlock>,
    logo: TemplateImage?,
    orientation: CustomTemplatePageOrientation,
    photosPerPage: Int?,
    reportFieldValues: Map<String, String> = emptyMap(),
    previewTagPrefix: String = "custom-template",
    samplePhotoCount: Int = DocxTemplateCandidatePreviewBuilder.SAMPLE_PHOTO_COUNT,
    scalarValuesOverrides: Map<String, String> = emptyMap(),
    pageWidthFraction: Float = 0.88f,
    compact: Boolean = false,
    fullScreenRequest: MutableState<Boolean>? = null,
    sampleComparisonMissing: Boolean = false,
    documentPalette: com.fotolapor.poc.layout.DocumentPalette = com.fotolapor.poc.layout.DocumentPalette.DEFAULT,
    selectedBlockId: String? = null,
    onBlockSelected: ((String) -> Unit)? = null,
    originalDocument: com.fotolapor.poc.docx.TemplateDocument? = null,
    manualPageRequest: MutableState<String?>? = null,
) {
    val stateHolder = remember { mutableStateOf(DraftPreviewState()) }
    val appContext = LocalContext.current.applicationContext
    val state = stateHolder.value
    var pageIndex by remember { mutableStateOf(0) }
    var fullScreenPreview by remember { mutableStateOf(false) }

    LaunchedEffect(fullScreenRequest?.value) {
        if (fullScreenRequest?.value == true) {
            fullScreenRequest.value = false
            fullScreenPreview = true
        }
    }

    DisposableEffect(stateHolder) {
        onDispose { recycleDraftPreviewImages(stateHolder.value.images) }
    }

    LaunchedEffect(
        blocks, logo, orientation, photosPerPage, reportFieldValues, samplePhotoCount,
        scalarValuesOverrides, sampleComparisonMissing, documentPalette, originalDocument,
    ) {
        stateHolder.value = stateHolder.value.copy(loading = true, error = null)
        val decodedImages = AtomicReference<Map<String, Bitmap>?>(null)
        try {
            val plan = withContext(Dispatchers.Default) {
                val headerOwners = if (onBlockSelected != null) mutableListOf<String>() else null
                val bodyOwners = if (onBlockSelected != null) mutableListOf<String>() else null
                val document = CustomTemplateDocumentFactory.create(
                    blocks = blocks,
                    logo = logo ?: draftLogoPlaceholder.takeIf {
                        blocks.any { block -> block.kind == CustomTemplateBlockKind.LOGO }
                    },
                    orientation = orientation,
                    photosPerPage = photosPerPage,
                    modernDesign = true,
                    documentPalette = documentPalette,
                    originalDocument = originalDocument,
                    onBlockCompiled = if (headerOwners != null && bodyOwners != null) {
                        { id, headerCount, bodyCount ->
                            repeat(headerCount) { headerOwners.add(id) }
                            repeat(bodyCount) { bodyOwners.add(id) }
                        }
                    } else null,
                )
                DocxTemplateCandidatePreviewBuilder.create(
                    document,
                    reportFieldValues = reportFieldValues,
                    samplePhotoCount = samplePhotoCount,
                    scalarValuesOverrides = scalarValuesOverrides,
                    sampleComparisonMissing = sampleComparisonMissing,
                    editOwners = if (headerOwners != null && bodyOwners != null) LayoutEditOwners(
                        headerOwners, bodyOwners,
                        blocks.firstOrNull { it.kind == CustomTemplateBlockKind.LOGO }?.id,
                        footerBlock = blocks.firstOrNull { it.kind == CustomTemplateBlockKind.COMPANY_FOOTER }?.id,
                    ) else null,
                ).layoutPlan
            }
            val images = withContext(Dispatchers.IO) {
                TemplateImageRenderer.decodePreviewImages(plan).also(decodedImages::set)
            }
            val previousManualPage = stateHolder.value.plan?.pages?.getOrNull(pageIndex)?.manualCanvasBlockId
            val resolvedPage = previousManualPage?.let { id ->
                plan.pages.indexOfFirst { it.manualCanvasBlockId == id }.takeIf { it >= 0 }
            } ?: pageIndex.coerceIn(0, plan.pages.lastIndex.coerceAtLeast(0))
            val photoBitmaps = plan.pages.getOrNull(resolvedPage)?.let { page ->
                withContext(Dispatchers.IO) { TemplatePreviewPhotoCache.decodeForPage(appContext, page) }
            }.orEmpty()
            currentCoroutineContext().ensureActive()
            val previousImages = stateHolder.value.images
            stateHolder.value = DraftPreviewState(
                plan = plan,
                images = images,
                photoBitmaps = photoBitmaps,
            )
            decodedImages.compareAndSet(images, null)
            pageIndex = resolvedPage
            recycleDraftPreviewImages(previousImages)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            stateHolder.value = stateHolder.value.copy(loading = false, error = draftPreviewFailure(failure))
        } finally {
            decodedImages.getAndSet(null)?.let(::recycleDraftPreviewImages)
        }
    }

    LaunchedEffect(selectedBlockId) {
        val id = selectedBlockId ?: return@LaunchedEffect
        val pages = state.plan?.pages ?: return@LaunchedEffect
        if (pages.getOrNull(pageIndex)?.editRegions?.any { it.blockId == id } == true) return@LaunchedEffect
        val first = pages.indexOfFirst { page -> page.editRegions.any { it.blockId == id } }
        if (first >= 0) pageIndex = first
    }

    LaunchedEffect(state.plan, manualPageRequest?.value) {
        val request = manualPageRequest ?: return@LaunchedEffect
        val id = request.value ?: return@LaunchedEffect
        val page = state.plan?.pages?.indexOfFirst { it.manualCanvasBlockId == id } ?: -1
        if (page >= 0) {
            pageIndex = page
            request.value = null
        }
    }

    LaunchedEffect(state.plan, pageIndex) {
        val plan = state.plan ?: return@LaunchedEffect
        val page = plan.pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        stateHolder.value = stateHolder.value.copy(
            photoBitmaps = withContext(Dispatchers.IO) {
                TemplatePreviewPhotoCache.decodeForPage(appContext, page)
            },
        )
    }
    Card(
        Modifier.fillMaxWidth().testTag("$previewTagPrefix-live-preview"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "PRATINJAU LANGSUNG",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "DATA CONTOH",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            when {
                state.loading && state.plan == null -> {
                    CircularProgressIndicator()
                    Text("Menyusun pratinjau contoh…")
                }
                state.plan == null && state.error != null -> Text(
                    state.error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("$previewTagPrefix-preview-error"),
                )
                state.plan?.pages.isNullOrEmpty() -> Text(
                    "Tambahkan atau perbaiki blok agar halaman pratinjau dapat dibuat.",
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {
                    val pages = requireNotNull(state.plan).pages
                    val visibleIndex = pageIndex.coerceIn(0, pages.lastIndex)
                    val page = pages[visibleIndex]
                    state.error?.let {
                        Text("Pratinjau terakhir · $it", color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("$previewTagPrefix-preview-error"))
                    }
                    val summary = page.elements.filterIsInstance<LayoutElement.Text>()
                        .joinToString(" · ") { it.text }
                    val orientationLabel = orientation.label.replace(" · ", " ")
                    if (!compact) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Halaman ${visibleIndex + 1} dari ${pages.size} · $orientationLabel",
                                modifier = Modifier.weight(1f)
                                    .testTag("$previewTagPrefix-preview-page-label"),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            TextButton(
                                onClick = { fullScreenPreview = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("$previewTagPrefix-preview-fullscreen"),
                            ) { Text("Perbesar") }
                        }
                    }
                    if (compact && fullScreenRequest == null) {
                        TextButton(
                            onClick = { fullScreenPreview = true },
                            modifier = Modifier.heightIn(min = 48.dp).align(Alignment.End)
                                .testTag("$previewTagPrefix-preview-fullscreen"),
                        ) { Text("Perbesar preview") }
                    }
                    DraftPreviewPage(
                        page = page,
                        images = state.images,
                        photoBitmaps = state.photoBitmaps,
                        orientationLabel = orientationLabel,
                        pageCount = pages.size,
                        pageIndex = visibleIndex,
                        textSummary = summary,
                        widthFraction = pageWidthFraction,
                        previewTagPrefix = previewTagPrefix,
                        selectedBlockId = selectedBlockId,
                        onBlockSelected = onBlockSelected,
                    )
                    if (compact && (pages.size > 1 || manualPageRequest != null)) {
                        val source = if (manualPageRequest == null) "dari data contoh" else page.origin.editorLabel()
                        Text(
                            "Halaman ${visibleIndex + 1}/${pages.size} · $source",
                            modifier = Modifier.testTag("$previewTagPrefix-preview-page-label"),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (!compact || pages.size > 1) Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { pageIndex = (visibleIndex - 1).coerceAtLeast(0) },
                            enabled = visibleIndex > 0,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("$previewTagPrefix-preview-previous"),
                        ) { Text("‹ Sebelumnya") }
                        OutlinedButton(
                            onClick = { pageIndex = (visibleIndex + 1).coerceAtMost(pages.lastIndex) },
                            enabled = visibleIndex < pages.lastIndex,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("$previewTagPrefix-preview-next"),
                        ) { Text("Berikutnya ›") }
                    }
                }
            }
        }
    }
    if (fullScreenPreview && !state.plan?.pages.isNullOrEmpty()) {
        val pages = requireNotNull(state.plan).pages
        val visibleIndex = pageIndex.coerceIn(0, pages.lastIndex)
        val page = pages[visibleIndex]
        Dialog(
            onDismissRequest = { fullScreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(12.dp),
                    // Reserve room for both tool rows before fitting the paper on small screens.
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Preview penuh · DATA CONTOH",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        TextButton(
                            onClick = { fullScreenPreview = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("$previewTagPrefix-preview-close-fullscreen"),
                        ) { Text("Tutup") }
                    }
                    Text(
                        "Halaman ${visibleIndex + 1} dari ${pages.size}" +
                            if (manualPageRequest == null) "" else " · ${page.origin.editorLabel()}",
                    )
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val fit = (maxHeight * (page.widthPoints / page.heightPoints)) / maxWidth
                        DraftPreviewPage(
                            page = page,
                            images = state.images,
                            photoBitmaps = state.photoBitmaps,
                            pageIndex = visibleIndex,
                            orientationLabel = orientation.label,
                            pageCount = pages.size,
                            textSummary = page.elements.filterIsInstance<LayoutElement.Text>()
                                .joinToString(" · ") { it.text },
                            widthFraction = fit.coerceAtMost(1f),
                            previewTagPrefix = "$previewTagPrefix-large",
                            selectedBlockId = selectedBlockId,
                            onBlockSelected = onBlockSelected?.let { select ->
                                { id ->
                                    fullScreenPreview = false
                                    select(id)
                                }
                            },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pageIndex = (visibleIndex - 1).coerceAtLeast(0) },
                            enabled = visibleIndex > 0,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("‹ Halaman") }
                        OutlinedButton(
                            onClick = { pageIndex = (visibleIndex + 1).coerceAtMost(pages.lastIndex) },
                            enabled = visibleIndex < pages.lastIndex,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Halaman ›") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftPreviewPage(
    page: LayoutPage,
    images: Map<String, Bitmap>,
    photoBitmaps: Map<String, Bitmap>,
    pageIndex: Int,
    orientationLabel: String,
    pageCount: Int,
    textSummary: String,
    widthFraction: Float,
    previewTagPrefix: String,
    selectedBlockId: String? = null,
    onBlockSelected: ((String) -> Unit)? = null,
) {
    val onSelect by rememberUpdatedState(onBlockSelected)
    val accent = MaterialTheme.colorScheme.primary
    val selection = remember(page, selectedBlockId) {
        if (selectedBlockId == null) null else {
            var left = Float.POSITIVE_INFINITY
            var top = Float.POSITIVE_INFINITY
            var right = Float.NEGATIVE_INFINITY
            var bottom = Float.NEGATIVE_INFINITY
            for (region in page.editRegions) {
                if (region.blockId == selectedBlockId) {
                    left = minOf(left, region.bounds.left)
                    top = minOf(top, region.bounds.top)
                    right = maxOf(right, region.bounds.right)
                    bottom = maxOf(bottom, region.bounds.bottom)
                }
            }
            if (left.isFinite()) androidx.compose.ui.geometry.Rect(left, top, right, bottom) else null
        }
    }
    val hits = if (onBlockSelected == null) Modifier else Modifier.pointerInput(page) {
        detectTapGestures { position ->
            val x = position.x * page.widthPoints / size.width
            val y = position.y * page.heightPoints / size.height
            page.editRegions.lastOrNull {
                x in it.bounds.left..it.bounds.right && y in it.bounds.top..it.bounds.bottom
            }?.blockId.let { owner ->
                // A manual page is one editable canvas. It may have no flow edit regions.
                (owner ?: page.manualCanvasBlockId)?.let { onSelect?.invoke(it) }
            }
        }
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier.fillMaxWidth(widthFraction)
                .aspectRatio(page.widthPoints / page.heightPoints)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .then(hits)
                .semantics {
                    contentDescription = buildString {
                        append("Preview template ")
                        append(orientationLabel)
                        append(", halaman ${pageIndex + 1} dari $pageCount. ")
                        append(textSummary)
                        append(". Data contoh, tidak disimpan. Footer Generated with FotoLapor.")
                    }
                }
                .testTag("$previewTagPrefix-preview-page-$pageIndex"),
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
            if (selection != null) {
                val scaleX = size.width / page.widthPoints
                val scaleY = size.height / page.heightPoints
                val pad = 4.dp.toPx()
                val topLeft = Offset(selection.left * scaleX - pad, selection.top * scaleY - pad)
                val selectionPx = Size(selection.width * scaleX + pad * 2, selection.height * scaleY + pad * 2)
                drawRect(
                    color = accent.copy(alpha = 0.12f),
                    topLeft = topLeft,
                    size = selectionPx,
                )
                drawRect(
                    color = accent,
                    topLeft = topLeft,
                    size = selectionPx,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
        }
    }
}

private fun LayoutPageOrigin.editorLabel(): String = when (this) {
    LayoutPageOrigin.FLOW -> "Alur otomatis"
    LayoutPageOrigin.OVERFLOW -> "Lanjutan otomatis"
    LayoutPageOrigin.MANUAL_CANVAS -> "Kanvas manual"
}

private fun draftPreviewFailure(failure: Exception): String =
    "Preview belum bisa dibuat: ${failure.message ?: "periksa isi blok template"}. Perubahan belum disimpan."

private fun recycleDraftPreviewImages(images: Map<String, Bitmap>) {
    images.values.distinct().forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
}

private val draftLogoPlaceholder by lazy {
    val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    try {
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFFE8F1ED.toInt())
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF466159.toInt()
            strokeWidth = 2f
            style = android.graphics.Paint.Style.STROKE
        }
        canvas.drawRect(3f, 3f, 125f, 125f, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.textSize = 26f
        canvas.drawText("LOGO", 64f, 60f, paint)
        paint.textSize = 16f
        canvas.drawText("Belum dipilih", 64f, 85f, paint)
        val bytes = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
        TemplateImage("word/media/draft-logo-placeholder.png", bytes.toByteArray())
    } finally {
        bitmap.recycle()
    }
}
