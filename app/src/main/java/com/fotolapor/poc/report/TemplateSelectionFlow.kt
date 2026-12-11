package com.fotolapor.poc.report

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.normalizePhotoFlowMappings
import com.fotolapor.poc.docx.photoFlowMappingIssue
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.layout.LayoutException
import com.fotolapor.poc.layout.DocumentPalette
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.template.QuickTemplateDraft
import com.fotolapor.poc.template.QuickTemplateSchemaCompiler
import com.fotolapor.poc.template.TemplateStoreError
import com.fotolapor.poc.template.TemplateStoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

private enum class TemplateFlowRoute {
    PICKER, LIBRARY, START, STUDIO_PRESETS, QUICK_BUILDER, DUPLICATE_PICKER, EDITOR, DOCX_IMPORT, PREVIEW,
}

private data class TemplateCategoryOption(
    val id: String,
    val label: String,
    val builtInTemplateId: String?,
    val icon: ImageVector,
)

private val templateCategoryOptions = listOf(
    TemplateCategoryOption("all", "Semua", null, Icons.Filled.List),
    TemplateCategoryOption("sales", "Sales", "builtin.sales", Icons.Filled.ShoppingCart),
    TemplateCategoryOption("technician", "Servis", "builtin.ac", Icons.Filled.Build),
    TemplateCategoryOption("inspection", "Inspeksi", "builtin.inspection", Icons.Filled.List),
    TemplateCategoryOption("project", "Proyek", "builtin.progress", Icons.Filled.DateRange),
)

/**
 * Built-in entries without a dedicated chip stay reachable through "Semua"; their cards still
 * carry a readable category badge.
 */
private val additionalCategoryBadges = mapOf(
    "builtin.cleaning" to ("Cleaning" to Icons.Filled.Person),
    "builtin.maintenance" to ("Maintenance" to Icons.Filled.Build),
    "builtin.installation" to ("Instalasi" to Icons.Filled.Build),
    "builtin.general" to ("Umum" to Icons.Filled.Person),
)

private fun categoryBadge(builtInTemplateId: String): Pair<String, ImageVector> {
    templateCategoryOptions.firstOrNull { it.builtInTemplateId == builtInTemplateId }
        ?.let { return it.label to it.icon }
    return additionalCategoryBadges[builtInTemplateId] ?: ("Template" to Icons.Filled.List)
}

@Composable
internal fun TemplateSelectionFlowScreen(
    viewModel: ReportHomeViewModel,
    onBuiltInSelected: (BuiltInTemplate) -> Unit,
    onCustomSelected: (StoredTemplate) -> Unit,
    onBack: () -> Unit,
    mainNavigation: (@Composable () -> Unit)? = null,
    contextNote: String? = null,
) {
    var routeName by rememberSaveable { mutableStateOf(TemplateFlowRoute.PICKER.name) }
    var selectedCategoryId by rememberSaveable { mutableStateOf("all") }
    var builtInSearchQuery by rememberSaveable { mutableStateOf("") }
    var previewSelection by remember { mutableStateOf<TemplateCatalogSelection?>(null) }
    var customTemplates by remember { mutableStateOf<List<StoredTemplate>>(emptyList()) }
    var libraryError by rememberSaveable { mutableStateOf<String?>(null) }
    var editorError by rememberSaveable { mutableStateOf<String?>(null) }
    val restoredDraft = viewModel.customTemplateEditorDraft
    var templateName by rememberSaveable { mutableStateOf(restoredDraft?.name.orEmpty()) }
    var blocks by remember { mutableStateOf(restoredDraft?.blocks.orEmpty()) }
    var orientationName by rememberSaveable {
        mutableStateOf(restoredDraft?.orientation?.name ?: CustomTemplatePageOrientation.PORTRAIT.name)
    }
    var photosPerPage by rememberSaveable { mutableStateOf(restoredDraft?.photosPerPage) }
    var documentPalette by rememberSaveable { mutableStateOf(restoredDraft?.documentPalette ?: DocumentPalette.DEFAULT) }
    var logo by rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.listSaver(
            save = { listOf(it?.partName, it?.bytes?.toList()) },
            restore = { saved ->
                val partName = saved.getOrNull(0) as? String
                val bytes = (saved.getOrNull(1) as? List<*>)
                    ?.map { (it as Number).toByte() }?.toByteArray()
                if (partName != null && bytes != null) {
                    com.fotolapor.poc.docx.TemplateImage(partName, bytes)
                } else {
                    null
                }
            },
        ),
    ) { mutableStateOf(restoredDraft?.logo) }
    var editingTemplateId by rememberSaveable { mutableStateOf(restoredDraft?.templateId) }
    var expectedContentRevision by rememberSaveable {
        mutableStateOf(restoredDraft?.expectedContentRevision)
    }
    var originalDocument by remember { mutableStateOf(restoredDraft?.originalDocument) }
    var isSaving by remember { mutableStateOf(false) }
    var limitReached by rememberSaveable { mutableStateOf(false) }
    var libraryReturnToEditor by rememberSaveable { mutableStateOf(false) }
    var previewReturnToLibrary by rememberSaveable { mutableStateOf(false) }
    var previewReturnToStudio by rememberSaveable { mutableStateOf(false) }
    var editorFromLibrary by rememberSaveable { mutableStateOf(false) }
    var importedDocxName by rememberSaveable { mutableStateOf("") }
    var docxSaveError by rememberSaveable { mutableStateOf<String?>(null) }
    var docxLimitReached by rememberSaveable { mutableStateOf(false) }
    var quickBuilderError by rememberSaveable { mutableStateOf<String?>(null) }
    var libraryReturnToDocx by rememberSaveable { mutableStateOf(false) }
    val route = TemplateFlowRoute.valueOf(routeName)
    val orientation = CustomTemplatePageOrientation.valueOf(orientationName)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val activeEditor = route == TemplateFlowRoute.EDITOR || (route == TemplateFlowRoute.LIBRARY && libraryReturnToEditor)
    var recoveringEditor by remember { mutableStateOf(activeEditor && restoredDraft == null) }
    var resumedEditor by rememberSaveable { mutableStateOf(false) }
    val undoBlocks = remember(activeEditor) {
        androidx.compose.runtime.mutableStateListOf<Pair<List<CustomTemplateBlock>, TemplateImage?>>()
    }
    val redoBlocks = remember(activeEditor) {
        androidx.compose.runtime.mutableStateListOf<Pair<List<CustomTemplateBlock>, TemplateImage?>>()
    }
    var lastEditedBlock by remember(activeEditor) { mutableStateOf<String?>(null) }
    var lastEditTime by remember(activeEditor) { mutableStateOf(0L) }

    // The editor keeps its own block list; adopt externally written drafts (draft recovery, tests)
    // without fighting the local state that owns normal edits.
    LaunchedEffect(restoredDraft) {
        val incoming = restoredDraft ?: return@LaunchedEffect
        if (incoming.blocks != blocks) blocks = incoming.blocks
        if (incoming.logo != logo) logo = incoming.logo
    }

    fun persistDraft() {
        viewModel.updateCustomTemplateEditorDraft(
            CustomTemplateEditorDraft(
                name = templateName,
                blocks = blocks.toList(),
                orientation = CustomTemplatePageOrientation.valueOf(orientationName),
                photosPerPage = photosPerPage,
                documentPalette = documentPalette,
                logo = logo,
                templateId = editingTemplateId,
                expectedContentRevision = expectedContentRevision,
                originalDocument = originalDocument,
            ),
        )
    }

    fun changeBlocks(next: List<CustomTemplateBlock>, nextLogo: TemplateImage? = logo, typingBlock: String? = null) {
        if (isSaving || recoveringEditor) return
        if (next == blocks && nextLogo == logo) return
        val time = android.os.SystemClock.elapsedRealtime()
        if (typingBlock == null || typingBlock != lastEditedBlock || time - lastEditTime > 750L) {
            if (undoBlocks.size == 20) undoBlocks.removeAt(0)
            undoBlocks.add(blocks to logo)
        }
        lastEditedBlock = typingBlock
        lastEditTime = time
        redoBlocks.clear()
        blocks = next
        logo = nextLogo
        persistDraft()
        editorError = null
    }

    fun restoreBlocks(redo: Boolean) {
        if (isSaving || recoveringEditor) return
        val from = if (redo) redoBlocks else undoBlocks
        val to = if (redo) undoBlocks else redoBlocks
        val snapshot = from.removeLastOrNull() ?: return
        to.add(blocks to logo)
        blocks = snapshot.first
        logo = snapshot.second
        lastEditedBlock = null
        persistDraft()
        editorError = null
    }

    fun reloadTemplates() {
        scope.launch {
            try {
                customTemplates = viewModel.customTemplates()
                libraryError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                libraryError = "Template kustom belum dapat dibaca. Coba muat ulang atau gunakan template bawaan."
            }
        }
    }

    fun openEditor(
        fromLibrary: Boolean,
        initialName: String = "",
        initialBlocks: List<CustomTemplateBlock> = emptyList(),
    ) {
        templateName = initialName
        blocks = initialBlocks
        orientationName = CustomTemplatePageOrientation.PORTRAIT.name
        photosPerPage = null
        documentPalette = DocumentPalette.DEFAULT
        logo = null
        editingTemplateId = null
        expectedContentRevision = null
        originalDocument = null
        persistDraft()
        editorError = null
        limitReached = false
        editorFromLibrary = fromLibrary
        routeName = TemplateFlowRoute.EDITOR.name
    }

    fun startTemplateCreation(fromLibrary: Boolean) {
        editorFromLibrary = fromLibrary
        routeName = TemplateFlowRoute.START.name
    }

    fun resumeDraft(draft: CustomTemplateEditorDraft) {
        resumedEditor = true
        templateName = draft.name
        blocks = draft.blocks
        orientationName = draft.orientation.name
        photosPerPage = draft.photosPerPage
        documentPalette = draft.documentPalette
        logo = draft.logo
        editingTemplateId = draft.templateId
        expectedContentRevision = draft.expectedContentRevision
        originalDocument = draft.originalDocument
        editorError = null
        limitReached = false
        persistDraft()
        routeName = TemplateFlowRoute.EDITOR.name
    }

    fun openAdvancedFromQuick(name: String, quickDraft: QuickTemplateDraft) {
        templateName = name
        blocks = QuickTemplateSchemaCompiler.createBlocks(quickDraft)
        orientationName = quickDraft.orientation.name
        photosPerPage = null
        documentPalette = DocumentPalette.DEFAULT
        logo = quickDraft.logo
        editingTemplateId = null
        expectedContentRevision = null
        originalDocument = null
        editorError = null
        persistDraft()
        routeName = TemplateFlowRoute.EDITOR.name
    }

    fun duplicateBuiltInTemplate(template: BuiltInTemplate) {
        val duplicate = duplicateCatalogTemplate(template)
        blocks = duplicate.editor.blocks
        templateName = "${template.name} (Kustom)"
        orientationName = duplicate.editor.orientation.name
        photosPerPage = duplicate.editor.photosPerPage
        documentPalette = duplicate.source.documentPalette
        logo = duplicate.editor.logo
        editingTemplateId = null
        expectedContentRevision = null
        originalDocument = duplicate.source
        persistDraft()
        editorError = null
        limitReached = false
        routeName = TemplateFlowRoute.EDITOR.name
    }

    fun editTemplate(template: StoredTemplate) {
        scope.launch {
            libraryError = null
            try {
                val revision = viewModel.loadCustomTemplateRevision(template)
                val definition = withContext(Dispatchers.Default) {
                    CustomTemplateDocumentFactory.editDefinition(revision.document)
                }
                templateName = revision.metadata.name
                blocks = definition.blocks
                orientationName = definition.orientation.name
                photosPerPage = definition.photosPerPage
                documentPalette = revision.document.documentPalette
                logo = definition.logo
                editingTemplateId = revision.metadata.id
                expectedContentRevision = revision.metadata.contentRevision
                originalDocument = revision.document
                persistDraft()
                editorError = null
                limitReached = false
                editorFromLibrary = true
                routeName = TemplateFlowRoute.EDITOR.name
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                libraryError = failure.message ?: "Template tidak dapat dibuka untuk diedit tanpa mengubah layout."
            }
        }
    }

    fun duplicateCustomTemplate(template: StoredTemplate) {
        scope.launch {
            libraryError = null
            try {
                val revision = viewModel.loadCustomTemplateRevision(template)
                val definition = withContext(Dispatchers.Default) {
                    CustomTemplateDocumentFactory.editDefinition(revision.document)
                }
                templateName = "${revision.metadata.name} (Salinan)"
                blocks = definition.blocks
                orientationName = definition.orientation.name
                photosPerPage = definition.photosPerPage
                documentPalette = revision.document.documentPalette
                logo = definition.logo
                editingTemplateId = null
                expectedContentRevision = null
                originalDocument = revision.document
                persistDraft()
                editorError = null
                limitReached = false
                editorFromLibrary = true
                routeName = TemplateFlowRoute.EDITOR.name
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                libraryError = failure.message ?: "Template tidak dapat diduplikasi tanpa mengubah layout."
            }
        }
    }


    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                if (route == TemplateFlowRoute.QUICK_BUILDER) quickBuilderError = null else editorError = null
                try {
                    val selectedLogo = withContext(Dispatchers.IO) { readTemplateLogo(uri, context.contentResolver) }
                    if (route == TemplateFlowRoute.EDITOR) changeBlocks(blocks, selectedLogo) else logo = selectedLogo
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: IllegalArgumentException) {
                    val message = failure.message ?: "Pilih file PNG atau JPEG yang valid."
                    if (route == TemplateFlowRoute.QUICK_BUILDER) quickBuilderError = message else editorError = message
                } catch (_: Exception) {
                    val message = "Logo tidak dapat dibaca. Pilih file lokal PNG atau JPEG lain."
                    if (route == TemplateFlowRoute.QUICK_BUILDER) quickBuilderError = message else editorError = message
                }
            }
        }
    }
    val docxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            importedDocxName = ""
            docxSaveError = null
            docxLimitReached = false
            viewModel.importDocxTemplate(uri, context.contentResolver)
            routeName = TemplateFlowRoute.DOCX_IMPORT.name
        }
    }

    LaunchedEffect(viewModel.docxTemplateImportState) {
        val candidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
        if (candidate != null && importedDocxName.isBlank()) {
            importedDocxName = candidate.documentName.substringBeforeLast('.').take(80)
        }
    }
    LaunchedEffect(viewModel) { reloadTemplates() }
    LaunchedEffect(viewModel, route) {
        // Saved instance state can restore the editor route before the new ViewModel
        // has read the file. Do not let an empty in-memory editor replace that draft.
        if (route == TemplateFlowRoute.EDITOR && recoveringEditor) {
            try {
                val saved = viewModel.restoreTemplateDraft()
                if (saved == null) routeName = TemplateFlowRoute.START.name else resumeDraft(saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                libraryError = "Draf lokal tidak dapat dibaca."
                routeName = TemplateFlowRoute.START.name
            } finally {
                recoveringEditor = false
            }
        }
    }
    var recoverableDraft by remember { mutableStateOf<CustomTemplateEditorDraft?>(null) }
    var replaceDraftAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun openNewDraft(action: () -> Unit) {
        if (isSaving || recoveringEditor) return
        scope.launch {
            val saved = try {
                viewModel.restoreTemplateDraft()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                replaceDraftAction = action
                return@launch
            }
            val replace = { resumedEditor = false; action() }
            if (saved?.hasWork() == true) {
                replaceDraftAction = replace
            } else {
                replace()
            }
        }
    }
    LaunchedEffect(route) {
        if (route == TemplateFlowRoute.START) {
            try {
                recoverableDraft = viewModel.restoreTemplateDraft()
                    ?.takeIf { it.hasWork() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                recoverableDraft = null
                libraryError = "Draf lokal tidak dapat dibaca."
            }
        }
    }

    BackHandler(
        enabled = route != TemplateFlowRoute.PICKER && !isSaving && !viewModel.savingImportedDocxTemplate,
    ) {
        when (route) {
            TemplateFlowRoute.PICKER -> onBack()
            TemplateFlowRoute.LIBRARY -> {
                when {
                    libraryReturnToDocx -> {
                        libraryReturnToDocx = false
                        routeName = TemplateFlowRoute.DOCX_IMPORT.name
                    }
                    libraryReturnToEditor -> {
                        libraryReturnToEditor = false
                        routeName = TemplateFlowRoute.EDITOR.name
                    }
                    else -> routeName = TemplateFlowRoute.PICKER.name
                }
            }
            TemplateFlowRoute.START -> {
                routeName = if (editorFromLibrary) {
                    TemplateFlowRoute.LIBRARY.name
                } else {
                    TemplateFlowRoute.PICKER.name
                }
            }
            TemplateFlowRoute.QUICK_BUILDER -> routeName = TemplateFlowRoute.START.name
            TemplateFlowRoute.STUDIO_PRESETS -> routeName = TemplateFlowRoute.START.name
            TemplateFlowRoute.DUPLICATE_PICKER -> routeName = TemplateFlowRoute.START.name
            TemplateFlowRoute.EDITOR -> routeName = TemplateFlowRoute.START.name
            TemplateFlowRoute.DOCX_IMPORT -> {
                viewModel.clearDocxTemplateImport()
                docxSaveError = null
                docxLimitReached = false
                routeName = TemplateFlowRoute.PICKER.name
            }
            TemplateFlowRoute.PREVIEW -> {
                previewSelection = null
                if (previewReturnToStudio) {
                    previewReturnToStudio = false
                    routeName = TemplateFlowRoute.STUDIO_PRESETS.name
                    return@BackHandler
                }
                routeName = if (previewReturnToLibrary) {
                    previewReturnToLibrary = false
                    TemplateFlowRoute.LIBRARY.name
                } else {
                    TemplateFlowRoute.PICKER.name
                }
            }
        }
    }

    TemplateWorkspaceTheme {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
    when (route) {
        TemplateFlowRoute.PICKER -> TemplatePickerScreen(
            contextNote = contextNote,
            viewModel = viewModel,
            templates = customTemplates,
            selectedCategoryId = selectedCategoryId,
            searchQuery = builtInSearchQuery,
            errorMessage = libraryError,
            onSearchQueryChange = { builtInSearchQuery = it },
            onCategorySelected = { selectedCategoryId = it },
            onPreviewBuiltIn = {
                previewReturnToLibrary = false
                previewSelection = TemplateCatalogSelection.BuiltIn(it)
                routeName = TemplateFlowRoute.PREVIEW.name
            },
            onPreviewCustom = {
                previewReturnToLibrary = false
                previewSelection = TemplateCatalogSelection.Custom(it)
                routeName = TemplateFlowRoute.PREVIEW.name
            },
            onCreate = { startTemplateCreation(fromLibrary = false) },
            onManage = {
                libraryError = null
                libraryReturnToEditor = false
                libraryReturnToDocx = false
                routeName = TemplateFlowRoute.LIBRARY.name
            },
            onImportDocx = { docxPicker.launch(arrayOf(DOCX_MIME_TYPE)) },
            onBack = onBack,
        )
        TemplateFlowRoute.LIBRARY -> CustomTemplateLibraryScreen(
            templates = customTemplates,
            errorMessage = libraryError,
            backLabel = when {
                libraryReturnToDocx -> "Kembali ke impor DOCX"
                libraryReturnToEditor -> "Kembali ke editor"
                else -> "Kembali ke pilihan template"
            },
            onBack = {
                when {
                    libraryReturnToDocx -> {
                        libraryReturnToDocx = false
                        routeName = TemplateFlowRoute.DOCX_IMPORT.name
                    }
                    libraryReturnToEditor -> {
                        libraryReturnToEditor = false
                        routeName = TemplateFlowRoute.EDITOR.name
                    }
                    else -> routeName = TemplateFlowRoute.PICKER.name
                }
            },
            onPreview = { template ->
                previewReturnToLibrary = true
                previewSelection = TemplateCatalogSelection.Custom(template)
                routeName = TemplateFlowRoute.PREVIEW.name
            },
            onEdit = { template -> openNewDraft { editTemplate(template) } },
            onDuplicate = { template -> openNewDraft { duplicateCustomTemplate(template) } },
            onRename = { template, newName ->
                scope.launch {
                    libraryError = null
                    try {
                        viewModel.renameCustomTemplate(template, newName)
                        customTemplates = viewModel.customTemplates()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        libraryError = failure.message ?: "Nama template tidak dapat diperbarui."
                    }
                }
            },
            onCreate = { startTemplateCreation(fromLibrary = true) },
            onUse = { id ->
                val selected = customTemplates.firstOrNull { it.id == id }
                if (selected == null) {
                    libraryError = "Template sudah tidak tersedia. Muat ulang daftar template."
                    reloadTemplates()
                } else {
                    onCustomSelected(selected)
                }
            },
            onDelete = { id ->
                scope.launch {
                    libraryError = null
                    try {
                        val deleted = viewModel.softDeleteCustomTemplate(id)
                        customTemplates = viewModel.customTemplates()
                        if (!deleted) libraryError = "Template sudah tidak tersedia; daftar telah diperbarui."
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        libraryError = "Template tidak dapat dihapus. Template dan laporan lain tetap aman."
                    }
                }
            },
        )
        TemplateFlowRoute.START -> CustomTemplateStartScreen(
            resumeDraft = recoverableDraft?.let { draft -> { resumeDraft(draft) } },
            onStartReady = { routeName = TemplateFlowRoute.STUDIO_PRESETS.name },
            onStartQuick = {
                quickBuilderError = null
                logo = null
                routeName = TemplateFlowRoute.QUICK_BUILDER.name
            },
            onStartBlank = { openNewDraft { openEditor(fromLibrary = editorFromLibrary) } },
            onDuplicateBuiltIn = { routeName = TemplateFlowRoute.DUPLICATE_PICKER.name },
            onBack = {
                routeName = if (editorFromLibrary) {
                    TemplateFlowRoute.LIBRARY.name
                } else {
                    TemplateFlowRoute.PICKER.name
                }
            },
        )
        TemplateFlowRoute.STUDIO_PRESETS -> TemplateStudioPresets(
            onBack = { routeName = TemplateFlowRoute.START.name },
            onBlank = { openNewDraft { openEditor(fromLibrary = editorFromLibrary) } },
            onApply = { name, presetBlocks -> openNewDraft { openEditor(editorFromLibrary, name, presetBlocks) } },
            onBuiltInPreview = {
                previewReturnToStudio = true
                previewSelection = TemplateCatalogSelection.BuiltIn(it)
                routeName = TemplateFlowRoute.PREVIEW.name
            },
        )
        TemplateFlowRoute.QUICK_BUILDER -> QuickTemplateBuilderScreen(
            templateCount = customTemplates.size,
            isSaving = isSaving,
            limitReached = customTemplates.size >= 3,
            errorMessage = quickBuilderError,
            logo = logo,
            onChooseLogo = { logoPicker.launch(arrayOf("image/png", "image/jpeg")) },
            onRemoveLogo = {
                logo = null
                quickBuilderError = null
            },
            onOpenAdvanced = { name, draft -> openNewDraft { openAdvancedFromQuick(name, draft) } },
            onSave = { requestedName, quickDraft ->
                if (!isSaving && customTemplates.size < 3) {
                    isSaving = true
                    quickBuilderError = null
                    scope.launch {
                        try {
                            val document = withContext(Dispatchers.Default) {
                                QuickTemplateSchemaCompiler.createDocument(quickDraft)
                            }
                            viewModel.saveCustomTemplate(requestedName, document)
                            customTemplates = viewModel.customTemplates()
                            libraryReturnToEditor = false
                            editorFromLibrary = false
                            routeName = TemplateFlowRoute.LIBRARY.name
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: TemplateStoreException) {
                            quickBuilderError = failure.message
                                ?: "Template tidak dapat disimpan. Data sebelumnya tetap aman."
                        } catch (failure: Exception) {
                            quickBuilderError = failure.message
                                ?: "Template tidak dapat disimpan. Data sebelumnya tetap aman."
                        } finally {
                            isSaving = false
                        }
                    }
                }
            },
            onBack = { routeName = TemplateFlowRoute.START.name },
        )
        TemplateFlowRoute.DUPLICATE_PICKER -> BuiltInTemplateDuplicateScreen(
            templates = BuiltInTemplates.all,
            onSelect = { template -> openNewDraft { duplicateBuiltInTemplate(template) } },
            onBack = { routeName = TemplateFlowRoute.START.name },
        )
        TemplateFlowRoute.EDITOR -> if (recoveringEditor) {
            CircularProgressIndicator(modifier = Modifier.padding(24.dp))
        } else CustomTemplateEditorScreen(
            isEditing = editingTemplateId != null,
            resumedDraft = resumedEditor,
            name = templateName,
            blocks = blocks,
            logo = logo,
            orientation = orientation,
            photosPerPage = photosPerPage,
            documentPalette = documentPalette,
            originalDocument = originalDocument,
            onDocumentPaletteChange = {
                if (!isSaving) {
                    documentPalette = it
                    persistDraft()
                    editorError = null
                }
            },
            templateCount = customTemplates.size,
            isSaving = isSaving,
            errorMessage = editorError,
            limitReached = limitReached,
            onNameChange = {
                if (!isSaving) {
                    templateName = it
                    persistDraft()
                    editorError = null
                }
            },
            onOrientationChange = {
                if (!isSaving) {
                    orientationName = it.name
                    persistDraft()
                    editorError = null
                }
            },
            onPhotosPerPageChange = {
                if (!isSaving) {
                    photosPerPage = it
                    persistDraft()
                    editorError = null
                }
            },
            onAddBlock = { newBlocks -> changeBlocks(blocks + newBlocks) },
            createBlock = ::newCustomTemplateBlock,
            onUpdateBlock = { updated ->
                val previous = blocks.firstOrNull { it.id == updated.id }
                val textChange = previous != null && (previous.content != updated.content || previous.fieldLabel != updated.fieldLabel)
                changeBlocks(
                    blocks.map { if (it.id == updated.id) updated else it },
                    typingBlock = updated.id.takeIf { textChange },
                )
            },
            onMoveBlock = { id, direction ->
                val index = blocks.indexOfFirst { it.id == id }
                val destination = index + direction
                if (index >= 0 && destination in blocks.indices) {
                    val reordered = blocks.toMutableList()
                    val moved = reordered.removeAt(index)
                    reordered.add(destination, moved)
                    changeBlocks(reordered)
                }
            },
            onRemoveBlock = {
                val remaining = blocks.filterNot { block -> block.id == it }
                changeBlocks(remaining, logo.takeIf { remaining.any { block -> block.kind == CustomTemplateBlockKind.LOGO } })
            },
            onDuplicateBlock = { id ->
                val index = blocks.indexOfFirst { it.id == id }
                if (index >= 0 && blocks[index].kind != CustomTemplateBlockKind.LOGO) {
                    val source = blocks[index]
                    val copyId = UUID.randomUUID().toString()
                    val copy = source.copy(
                        id = copyId,
                        fieldId = if (source.kind == CustomTemplateBlockKind.CUSTOM_FIELD) copyId else source.fieldId,
                        canvasElements = source.canvasElements.map { it.copy(id = UUID.randomUUID().toString()) },
                    )
                    changeBlocks(blocks.toMutableList().apply {
                        add(index + 1, CustomTemplateDocumentFactory.duplicateTableFields(copy, copyId))
                    })
                }
            },
            undoBlockChange = if (undoBlocks.isEmpty()) null else { { restoreBlocks(redo = false) } },
            redoBlockChange = if (redoBlocks.isEmpty()) null else { { restoreBlocks(redo = true) } },
            onChooseLogo = { logoPicker.launch(arrayOf("image/png", "image/jpeg")) },
            onSave = {
                if (!isSaving) {
                    isSaving = true
                    editorError = null
                    limitReached = false
                    val requestedName = templateName.trim()
                    val requestedBlocks = blocks.toList()
                    val requestedTemplateId = editingTemplateId
                    val requestedExpectedRevision = expectedContentRevision
                    val requestedOriginalDocument = originalDocument
                    val requestedLogo = logo
                    val requestedOrientation = orientation
                    val requestedPhotosPerPage = photosPerPage
                    val requestedPalette = documentPalette
                    scope.launch {
                        try {
                            val document = withContext(Dispatchers.IO) {
                                val candidate = CustomTemplateDocumentFactory.create(
                                    requestedBlocks,
                                    requestedLogo,
                                    requestedOrientation,
                                    photosPerPage = requestedPhotosPerPage,
                                    modernDesign = true,
                                    documentPalette = requestedPalette,
                                    originalDocument = requestedOriginalDocument,
                                )
                                if (candidate.companyFooter != null && candidate.canvasPages.isNotEmpty()) {
                                    try {
                                        com.fotolapor.poc.layout.LayoutPlanner.create(
                                            candidate, emptyList(), allowMissingRequiredComparisonSample = true,
                                        )
                                    } catch (failure: com.fotolapor.poc.layout.LayoutException) {
                                        throw IllegalArgumentException(
                                            "Kanvas dan footer tidak muat. Geser elemen yang terlalu dekat ke bawah atau pendekkan footer.",
                                            failure,
                                        )
                                    }
                                }
                                candidate
                            }
                            if (requestedTemplateId == null) {
                                viewModel.saveCustomTemplate(requestedName, document)
                            } else {
                                viewModel.saveCustomTemplateRevision(
                                    requestedTemplateId,
                                    checkNotNull(requestedExpectedRevision),
                                    requestedName,
                                    document,
                                )
                            }
                            viewModel.clearCustomTemplateEditorDraft()
                            customTemplates = viewModel.customTemplates()
                            libraryError = null
                            editingTemplateId = null
                            expectedContentRevision = null
                            originalDocument = null
                            editorError = null
                            editorFromLibrary = false
                            routeName = TemplateFlowRoute.LIBRARY.name
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: TemplateStoreException) {
                            editorError = failure.message
                            limitReached = failure.code == TemplateStoreError.TEMPLATE_LIMIT_REACHED
                        } catch (failure: IllegalArgumentException) {
                            editorError = failure.message ?: "Periksa nama dan susunan blok template."
                        } catch (_: Exception) {
                            editorError = "Template tidak dapat disimpan. Data sebelumnya tetap aman."
                        } finally {
                            isSaving = false
                        }
                    }
                }
            },
            onSaveDraft = {
                scope.launch {
                    try {
                        viewModel.flushTemplateDraft()
                        routeName = TemplateFlowRoute.START.name
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        editorError = "Draf belum tersimpan di perangkat. Coba lagi."
                    }
                }
            },
            onBack = {
                routeName = if (editorFromLibrary) TemplateFlowRoute.LIBRARY.name else TemplateFlowRoute.PICKER.name
                resumedEditor = false
                viewModel.clearCustomTemplateEditorDraft()
                editingTemplateId = null
                expectedContentRevision = null
                originalDocument = null
                editorError = null
                limitReached = false
            },
            onManageTemplates = {
                limitReached = false
                libraryError = null
                libraryReturnToEditor = true
                routeName = TemplateFlowRoute.LIBRARY.name
            },
            onDismissLimit = { limitReached = false },
        )
        TemplateFlowRoute.DOCX_IMPORT -> DocxTemplateImportScreen(
            state = viewModel.docxTemplateImportState,
            templateName = importedDocxName,
            errorMessage = docxSaveError,
            saving = viewModel.savingImportedDocxTemplate,
            limitReached = docxLimitReached,
            onNameChange = {
                importedDocxName = it.take(80)
                docxSaveError = null
            },
            onPickDocx = { docxPicker.launch(arrayOf(DOCX_MIME_TYPE)) },
            onCategoryChange = viewModel::updateDocxPhotoFlowCategory,
            onRepeatChange = viewModel::updateDocxPhotoFlowRepeat,
            onSave = {
                if (!viewModel.savingImportedDocxTemplate) {
                    docxSaveError = null
                    scope.launch {
                        try {
                            viewModel.saveImportedDocxTemplate(importedDocxName.trim())
                            customTemplates = viewModel.customTemplates()
                            libraryReturnToDocx = false
                            routeName = TemplateFlowRoute.LIBRARY.name
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: TemplateStoreException) {
                            docxSaveError = failure.message ?: "Template DOCX belum dapat disimpan."
                            docxLimitReached = failure.code == TemplateStoreError.TEMPLATE_LIMIT_REACHED
                        } catch (failure: IllegalArgumentException) {
                            docxSaveError = failure.message ?: "Periksa nama template."
                        } catch (_: Exception) {
                            docxSaveError = "Template DOCX belum dapat disimpan. Kandidat dan template lama tetap aman."
                        }
                    }
                }
            },
            onManageTemplates = {
                docxLimitReached = false
                docxSaveError = null
                libraryReturnToDocx = true
                libraryReturnToEditor = false
                reloadTemplates()
                routeName = TemplateFlowRoute.LIBRARY.name
            },
            onDismissLimit = { docxLimitReached = false },
            onBack = {
                viewModel.clearDocxTemplateImport()
                docxSaveError = null
                docxLimitReached = false
                routeName = TemplateFlowRoute.PICKER.name
            },
        )
        TemplateFlowRoute.PREVIEW -> TemplateCatalogPreviewScreen(
            selection = previewSelection,
            viewModel = viewModel,
            onBack = {
                previewSelection = null
                if (previewReturnToStudio) {
                    previewReturnToStudio = false
                    routeName = TemplateFlowRoute.STUDIO_PRESETS.name
                } else {
                    routeName = if (previewReturnToLibrary) {
                        previewReturnToLibrary = false
                        TemplateFlowRoute.LIBRARY.name
                    } else {
                        TemplateFlowRoute.PICKER.name
                    }
                }
            },
            onUseBuiltIn = {
                previewSelection = null
                onBuiltInSelected(it)
            },
            onUseCustom = {
                previewSelection = null
                onCustomSelected(it)
            },
            onDuplicate = {
                val selection = previewSelection
                openNewDraft {
                    previewReturnToStudio = false
                    when (selection) {
                        is TemplateCatalogSelection.BuiltIn -> duplicateBuiltInTemplate(selection.template)
                        is TemplateCatalogSelection.Custom -> duplicateCustomTemplate(selection.template)
                        null -> Unit
                    }
                }
            },
        )
    }
    }
            replaceDraftAction?.let { action ->
                AlertDialog(
                    onDismissRequest = { replaceDraftAction = null },
                    title = { Text("Ganti draf lokal?") },
                    text = { Text("Perangkat menyimpan satu draf editor. Membuka draf baru akan menggantikan draf lokal sebelumnya.") },
                    confirmButton = {
                        TextButton(onClick = { replaceDraftAction = null; action() }) { Text("Ganti draf") }
                    },
                    dismissButton = {
                        TextButton(onClick = { replaceDraftAction = null }) { Text("Batal") }
                    },
                )
            }
            if (route == TemplateFlowRoute.PICKER ||
                route == TemplateFlowRoute.LIBRARY ||
                route == TemplateFlowRoute.PREVIEW
            ) {
                mainNavigation?.invoke()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplatePickerScreen(
    contextNote: String? = null,
    viewModel: ReportHomeViewModel,
    templates: List<StoredTemplate>,
    selectedCategoryId: String,
    searchQuery: String,
    errorMessage: String?,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onPreviewBuiltIn: (BuiltInTemplate) -> Unit,
    onPreviewCustom: (StoredTemplate) -> Unit,
    onCreate: () -> Unit,
    onManage: () -> Unit,
    onImportDocx: () -> Unit,
    onBack: () -> Unit,
) {
    var activeLibraryTab by rememberSaveable { mutableStateOf("BUILT_IN") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val query = searchQuery.trim()
    val builtInTemplates = BuiltInTemplates.all.filter { template ->
        val matchesCategory = selectedCategoryId == "all" ||
            templateCategoryOptions.firstOrNull { it.id == selectedCategoryId }?.builtInTemplateId == template.id
        val matchesQuery = query.isEmpty() || listOf(
            template.name,
            template.purpose,
            template.sectionHeadings.joinToString(" "),
            templateCategoryOptions.firstOrNull { it.builtInTemplateId == template.id }?.label.orEmpty(),
        ).any { it.contains(query, ignoreCase = true) }
        matchesCategory && matchesQuery
    }
    val visibleCustomTemplates = templates.filter { template ->
        query.isEmpty() || template.name.contains(query, ignoreCase = true)
    }
    val selectedChipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .testTag("template-library-list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "library-heading") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Template", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Gunakan template siap pakai untuk laporan lapangan",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                ) {
                    IconButton(
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) onSearchQueryChange("")
                        },
                        modifier = Modifier.size(48.dp).testTag("template-gallery-search-toggle"),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Cari template")
                    }
                }
            }
        }
        contextNote?.let { note ->
            item(key = "library-context") {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("template-picker-context"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        note,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (searchExpanded) {
            item(key = "library-search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari nama, kategori, atau isi laporan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("template-gallery-search"),
                    shape = RoundedCornerShape(16.dp),
                )
            }
        }
        item(key = "library-categories") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                templateCategoryOptions.forEach { category ->
                    FilterChip(
                        selected = activeLibraryTab == "BUILT_IN" && selectedCategoryId == category.id,
                        onClick = {
                            activeLibraryTab = "BUILT_IN"
                            onCategorySelected(category.id)
                        },
                        colors = selectedChipColors,
                        shape = CircleShape,
                        label = { Text(category.label, maxLines = 2) },
                        modifier = Modifier.heightIn(min = 44.dp)
                            .testTag("template-category-${category.id}"),
                    )
                }
                FilterChip(
                    selected = activeLibraryTab == "MINE",
                    onClick = { activeLibraryTab = "MINE" },
                    colors = selectedChipColors,
                    shape = CircleShape,
                    label = { Text("Template Saya", maxLines = 2) },
                    modifier = Modifier.heightIn(min = 44.dp)
                        .testTag("template-category-mine"),
                )
            }
        }

        item(key = "library-limit") {
            Text(
                "Kustom disimpan: ${templates.size}/3",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        errorMessage?.let { message ->
            item(key = "library-error") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        message,
                        modifier = Modifier.padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        if (activeLibraryTab == "BUILT_IN") {
            if (builtInTemplates.isEmpty()) {
                item(key = "built-in-empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(
                            "Tidak ada template bawaan yang cocok.",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(items = builtInTemplates.chunked(2), key = { row -> row.first().id }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .testTag("built-in-gallery-row-${row.first().id}"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        row.forEach { template ->
                            BuiltInDesignCard(template, "select-builtin-template-${template.id}",
                                Modifier.weight(1f)) { onPreviewBuiltIn(template) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (visibleCustomTemplates.isNotEmpty()) {
                items(
                    items = visibleCustomTemplates.chunked(2),
                    key = { row -> "builtin-custom-row-${row.first().id}-${row.first().contentRevision}" },
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        row.forEach { template ->
                            TemplateDocumentCard(
                                name = template.name,
                                description = "Template kustom · revisi ${template.contentRevision}",
                                badgeLabel = "Template Saya",
                                badgeIcon = Icons.Filled.Person,
                                previewKey = "custom-${template.id}-${template.contentRevision}",
                                thumbnailTag = "template-document-thumbnail-${template.id}",
                                testTag = "select-custom-template-${template.id}",
                                modifier = Modifier.weight(1f),
                                onClick = { onPreviewCustom(template) },
                            ) {
                                val revision = viewModel.loadCustomTemplateRevision(template)
                                DocxTemplateCandidatePreviewBuilder.create(revision.document).layoutPlan
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            if (templates.isEmpty()) {
                item(key = "custom-empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(
                            "Belum ada template kustom. Buat satu untuk digunakan kembali.",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (visibleCustomTemplates.isEmpty()) {
                item(key = "custom-no-search-results") { Text("Tidak ada template kustom yang cocok.") }
            } else {
                items(
                    items = visibleCustomTemplates.chunked(2),
                    key = { row -> "custom-row-${row.first().id}-${row.first().contentRevision}" },
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        row.forEach { template ->
                            TemplateDocumentCard(
                                name = template.name,
                                description = "Template kustom · revisi ${template.contentRevision}",
                                badgeLabel = "Template Saya",
                                badgeIcon = Icons.Filled.Person,
                                previewKey = "custom-${template.id}-${template.contentRevision}",
                                thumbnailTag = "template-document-thumbnail-${template.id}",
                                testTag = "select-custom-template-${template.id}",
                                modifier = Modifier.weight(1f),
                                onClick = { onPreviewCustom(template) },
                            ) {
                                val revision = viewModel.loadCustomTemplateRevision(template)
                                DocxTemplateCandidatePreviewBuilder.create(revision.document).layoutPlan
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item(key = "manage-custom") {
            TextButton(
                onClick = onManage,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("manage-custom-templates"),
            ) { Text("Kelola template tersimpan (${templates.size}/3)") }
        }
        item(key = "import-docx") {
            OutlinedButton(
                onClick = onImportDocx,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("import-docx-template"),
            ) { Text("Impor template DOCX") }
        }
    }
        // At large font scales the extended label covers the chip row, so it collapses to an icon.
        val largeFontScale = LocalDensity.current.fontScale >= 1.5f
        if (largeFontScale) {
            FloatingActionButton(
                onClick = onCreate,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 96.dp)
                    .testTag("create-custom-template"),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Buat Template")
            }
        } else {
            Button(
                onClick = onCreate,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                    .heightIn(min = 52.dp)
                    .testTag("create-custom-template"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Buat Template", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun BuiltInDesignCard(
    template: BuiltInTemplate,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val (badgeLabel, badgeIcon) = categoryBadge(template.id)
    TemplateDocumentCard(
        name = template.name,
        description = template.purpose,
        badgeLabel = badgeLabel,
        badgeIcon = badgeIcon,
        previewKey = "builtin-${template.id}-${template.contentRevision}",
        thumbnailTag = "template-document-thumbnail-${template.id}",
        testTag = tag,
        modifier = modifier,
        onClick = onClick,
    ) {
        val sampleValues = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template)
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = sampleValues,
            sampleData = false,
        )
        DocxTemplateCandidatePreviewBuilder.create(document, scalarValuesOverrides = sampleValues).layoutPlan
    }
}

@Composable
private fun TemplateDocumentCard(
    name: String,
    description: String,
    badgeLabel: String,
    badgeIcon: ImageVector,
    previewKey: String,
    thumbnailTag: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    buildPlan: suspend () -> LayoutPlan,
) {
    Card(
        modifier = modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(12.dp),
            ) {
                TemplateDocumentPageThumbnail(
                    previewKey = previewKey,
                    testTag = thumbnailTag,
                    modifier = Modifier.fillMaxWidth(),
                    cropTop = true,
                    cropAspect = 1.4f,
                    buildPlan = buildPlan,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(
                    description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                )
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            badgeLabel,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateDocumentPageThumbnail(
    previewKey: String,
    testTag: String,
    modifier: Modifier = Modifier,
    cropTop: Boolean = false,
    cropAspect: Float = 1.15f,
    buildPlan: suspend () -> LayoutPlan,
) {
    val appContext = LocalContext.current.applicationContext
    var page by remember(previewKey) { mutableStateOf<LayoutPage?>(null) }
    var photoBitmaps by remember(previewKey) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var previewImages by remember(previewKey) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var failed by remember(previewKey) { mutableStateOf(false) }

    DisposableEffect(previewKey) {
        onDispose {
            previewImages.values.distinct().forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    LaunchedEffect(previewKey) {
        try {
            val plan = withContext(Dispatchers.Default) { buildPlan() }
            val firstPage = plan.pages.firstOrNull()
            if (firstPage == null) {
                failed = true
            } else {
                previewImages = withContext(Dispatchers.Default) {
                    TemplateImageRenderer.decodePreviewImages(plan)
                }
                photoBitmaps = withContext(Dispatchers.IO) {
                    TemplatePreviewPhotoCache.decodeForPage(appContext, firstPage)
                }
                page = firstPage
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    val renderedPage = page
    if (renderedPage == null) {
        Box(
            modifier = modifier.fillMaxWidth()
                .then(if (cropTop) Modifier.aspectRatio(1.15f) else Modifier)
                .aspectRatio(0.72f)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Text("Preview tidak tersedia", style = MaterialTheme.typography.labelSmall)
            } else {
                CircularProgressIndicator()
            }
        }
    } else if (cropTop) {
        Box(
            modifier = modifier.fillMaxWidth()
                .aspectRatio(cropAspect)
                .clipToBounds(),
        ) {
            DocumentPageCanvas(
                page = renderedPage,
                photoBitmaps = photoBitmaps,
                previewImages = previewImages,
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(renderedPage.widthPoints / renderedPage.heightPoints)
                    .align(Alignment.TopCenter)
                    .testTag(testTag),
            )
        }
    } else {
        DocumentPageCanvas(
            page = renderedPage,
            photoBitmaps = photoBitmaps,
            previewImages = previewImages,
            modifier = modifier.fillMaxWidth()
                .aspectRatio(renderedPage.widthPoints / renderedPage.heightPoints)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .testTag(testTag),
        )
    }
}

@Composable
private fun DocumentPageCanvas(
    page: LayoutPage,
    photoBitmaps: Map<String, Bitmap>,
    previewImages: Map<String, Bitmap>,
    modifier: Modifier,
) {
    Canvas(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
        drawIntoCanvas { composeCanvas ->
            TemplatePagePreviewRenderer.draw(
                canvas = composeCanvas.nativeCanvas,
                page = page,
                scaleX = size.width / page.widthPoints,
                scaleY = size.height / page.heightPoints,
                previewImages = previewImages,
                photoBitmaps = photoBitmaps,
            )
        }
    }
}

@Composable
internal fun DocxTemplateImportScreen(
    state: DocxTemplateImportState,
    templateName: String,
    errorMessage: String?,
    saving: Boolean,
    limitReached: Boolean,
    onNameChange: (String) -> Unit,
    onPickDocx: () -> Unit,
    onCategoryChange: (Int, String?) -> Unit,
    onRepeatChange: (Int, Boolean) -> Unit,
    onSave: () -> Unit,
    onManageTemplates: () -> Unit,
    onDismissLimit: () -> Unit,
    onBack: () -> Unit,
) {
    val previewStateHolder = remember { mutableStateOf(DocxImportPreviewUiState()) }
    val previewState = previewStateHolder.value
    val ready = state as? DocxTemplateImportState.Ready
    val mappingIssue = ready?.let { photoFlowMappingIssue(it.document, it.photoFlowDrafts) }

    DisposableEffect(previewStateHolder) {
        onDispose { recyclePreviewBitmaps(previewStateHolder.value.images) }
    }
    LaunchedEffect(ready?.document, ready?.photoFlowDrafts, mappingIssue) {
        val previousImages = previewStateHolder.value.images
        previewStateHolder.value = DocxImportPreviewUiState(
            loading = ready != null && mappingIssue == null,
        )
        recyclePreviewBitmaps(previousImages)
        if (ready == null || mappingIssue != null) return@LaunchedEffect

        val decodedImagesHolder = AtomicReference<Map<String, Bitmap>?>(null)
        try {
            val normalized = withContext(Dispatchers.Default) {
                normalizePhotoFlowMappings(ready.document, ready.photoFlowDrafts)
            }
            val preview = withContext(Dispatchers.Default) {
                DocxTemplateCandidatePreviewBuilder.create(normalized)
            }
            val decodedImages = withContext(Dispatchers.IO) {
                TemplateImageRenderer.decodePreviewImages(preview.layoutPlan)
                    .also(decodedImagesHolder::set)
            }
            currentCoroutineContext().ensureActive()
            previewStateHolder.value = DocxImportPreviewUiState(
                preview = preview,
                images = decodedImages,
            )
            decodedImagesHolder.compareAndSet(decodedImages, null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            previewStateHolder.value = DocxImportPreviewUiState(
                error = docxPreviewFailureMessage(failure),
            )
        } finally {
            decodedImagesHolder.getAndSet(null)?.let(::recyclePreviewBitmaps)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Impor template DOCX", style = MaterialTheme.typography.headlineSmall)
        OutlinedButton(
            onClick = onPickDocx,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("choose-docx-file"),
        ) { Text("Pilih file DOCX") }

        when (state) {
            DocxTemplateImportState.Idle -> Text("Pilih dokumen .docx dari penyimpanan perangkat.")
            is DocxTemplateImportState.Importing -> {
                CircularProgressIndicator()
                Text("Memeriksa ${state.documentName}…")
                Text("Dokumen diproses di perangkat. Tunggu sampai validasi selesai.")
            }
            is DocxTemplateImportState.Rejected -> {
                Text("Dokumen: ${state.documentName}", style = MaterialTheme.typography.titleSmall)
                Text(
                    state.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
                if (state.unknownTokens.isNotEmpty()) {
                    Text("Placeholder tidak dikenal: ${state.unknownTokens.joinToString(", ")}")
                }
            }
            is DocxTemplateImportState.Ready -> {
                val placeholders = state.document.photoFlowPlaceholders()
                Text("Dokumen: ${state.documentName}", style = MaterialTheme.typography.titleSmall)
                Text("Placeholder FotoLapor terdeteksi")
                if (state.detectedPlaceholders.isEmpty()) {
                    Text("Tidak ada placeholder FotoLapor yang dikenali.")
                } else {
                    state.detectedPlaceholders.forEach { token ->
                        Text(token, modifier = Modifier.testTag("docx-detected-placeholder-$token"))
                    }
                }
                Text("Preview struktur dokumen", style = MaterialTheme.typography.titleMedium)
                val previewLines = buildList {
                    addAll(state.document.headerText)
                    addAll(state.document.bodyText)
                    addAll(state.document.tableCells)
                }.filter(String::isNotBlank).take(12)
                if (previewLines.isEmpty()) {
                    Text("Dokumen tidak memiliki teks yang dapat ditampilkan pada preview struktur.")
                } else {
                    previewLines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (state.document.images.isNotEmpty()) {
                    Text("Gambar sebaris yang dibaca: ${state.document.images.size}")
                }
                Text(
                    "Tata letak hasil ekspor dapat berbeda dari Microsoft Word; hanya profil DOCX FotoLapor yang didukung.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = templateName,
                    onValueChange = onNameChange,
                    label = { Text("Nama template") },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().testTag("docx-template-name"),
                )

                if (placeholders.isEmpty()) {
                    Text("Dokumen tidak memiliki placeholder foto; foto contoh tidak akan ditempatkan.")
                } else {
                    Text("Pemetaan placeholder foto", style = MaterialTheme.typography.titleMedium)
                    placeholders.forEachIndexed { index, placeholder ->
                        val draft = state.photoFlowDrafts.getOrNull(index)
                        DocxPhotoFlowMappingField(
                            index = index,
                            placeholder = placeholder,
                            categoryId = draft?.categoryId,
                            allowRepeat = draft?.allowRepeat == true,
                            enabled = !saving && draft != null,
                            onCategoryChange = { onCategoryChange(index, it) },
                            onRepeatChange = { onRepeatChange(index, it) },
                        )
                    }
                }
                if (previewState.loading) {
                    CircularProgressIndicator()
                    Text("Menyusun preview kandidat secara offline…")
                }
                previewState.error?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
                previewState.preview?.let { preview ->
                    Text("Preview kandidat", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${preview.samplePhotoCount} foto contoh portrait/landscape · " +
                            "${preview.displayedPhotoCount} penempatan · " +
                            "${preview.layoutPlan.pages.size} halaman",
                    )
                    if (preview.repeatedPhotoIds.isNotEmpty()) {
                        Text(
                            "Foto contoh yang berulang: ${preview.repeatedPhotoIds.sorted().joinToString(", ")}",
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    preview.layoutPlan.pages.forEachIndexed { pageIndex, page ->
                        Text("Halaman ${pageIndex + 1} dari ${preview.layoutPlan.pages.size}")
                        DocxCandidatePagePreview(
                            page = page,
                            previewImages = previewState.images,
                            pageIndex = pageIndex,
                        )
                    }
                }
            }
        }

        val saveBlocker = when {
            ready == null -> "Pilih file DOCX yang valid untuk melanjutkan."
            mappingIssue != null -> mappingIssue
            previewState.loading -> "Menyusun pratinjau…"
            previewState.error != null -> previewState.error
            previewState.preview == null -> "Pratinjau belum siap; periksa dokumen lalu coba lagi."
            templateName.isBlank() -> "Isi nama template untuk menyimpan."
            else -> null
        }
        if (saveBlocker != null) {
            Text(
                saveBlocker,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().testTag("docx-save-blocker")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        errorMessage?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        Button(
            onClick = onSave,
            enabled = ready != null && mappingIssue == null &&
                previewState.preview != null && previewState.error == null &&
                !previewState.loading && templateName.isNotBlank() && !saving,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save-docx-template"),
        ) {
            if (saving) CircularProgressIndicator()
            else Text("Simpan template")
        }
        OutlinedButton(
            onClick = onBack,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text("Kembali") }
    }

    if (limitReached) {
        AlertDialog(
            onDismissRequest = onDismissLimit,
            title = { Text("Batas template tercapai") },
            text = {
                Text(
                    "Maksimal tiga template kustom dapat disimpan. Template bawaan tidak dihitung. " +
                        "Kelola template lama atau batalkan; tidak ada template yang dihapus otomatis.",
                )
            },
            confirmButton = {
                TextButton(onClick = onManageTemplates) { Text("Kelola template lama") }
            },
            dismissButton = {
                TextButton(onClick = onDismissLimit) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun DocxPhotoFlowMappingField(
    index: Int,
    placeholder: com.fotolapor.poc.docx.DocxPhotoPlaceholder,
    categoryId: String?,
    allowRepeat: Boolean,
    enabled: Boolean,
    onCategoryChange: (String?) -> Unit,
    onRepeatChange: (Boolean) -> Unit,
) {
    var expanded by remember(index) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${placeholder.label} · ${placeholder.location}", style = MaterialTheme.typography.titleSmall)
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .testTag("docx-photo-flow-category-$index"),
        ) {
            Text(categoryId?.let(PhotoFlowCategories::label) ?: "Pilih kategori")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PhotoFlowCategories.supportedIds.forEach { option ->
                DropdownMenuItem(
                    text = { Text(PhotoFlowCategories.label(option)) },
                    onClick = {
                        expanded = false
                        onCategoryChange(option)
                    },
                    modifier = Modifier.testTag("docx-photo-flow-option-$index-$option"),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Izinkan foto berulang")
                Text(
                    "Aktifkan hanya bila foto yang sama memang harus muncul lagi pada blok ini.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = allowRepeat,
                onCheckedChange = onRepeatChange,
                enabled = enabled && categoryId != null,
                modifier = Modifier.testTag("docx-photo-flow-repeat-$index"),
            )
        }
    }
}

@Composable
private fun DocxCandidatePagePreview(
    page: LayoutPage,
    previewImages: Map<String, Bitmap>,
    pageIndex: Int,
) {
    Canvas(
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(page.widthPoints / page.heightPoints)
            .border(1.dp, MaterialTheme.colorScheme.outline)
            .testTag("docx-candidate-preview-page-$pageIndex"),
    ) {
        drawIntoCanvas { composeCanvas ->
            TemplatePagePreviewRenderer.draw(
                canvas = composeCanvas.nativeCanvas,
                page = page,
                scaleX = size.width / page.widthPoints,
                scaleY = size.height / page.heightPoints,
                previewImages = previewImages,
            )
        }
    }
}

private data class DocxImportPreviewUiState(
    val preview: DocxTemplateCandidatePreview? = null,
    val images: Map<String, Bitmap> = emptyMap(),
    val loading: Boolean = false,
    val error: String? = null,
)

private fun docxPreviewFailureMessage(failure: Exception): String = when {
    failure is LayoutException && failure.message == "Photo grids inside table cells are not supported" ->
        "Grid foto di dalam sel tabel belum didukung. Pindahkan {{FOTO_GRID:n}} ke paragraf di luar tabel."
    failure is LayoutException ->
        "Tata letak DOCX belum dapat dipratinjau: ${failure.message ?: "struktur halaman tidak didukung"}."
    else ->
        "Gambar atau tata letak template tidak dapat dipratinjau. Gunakan PNG/JPEG yang valid dan profil DOCX FotoLapor."
}


private fun recyclePreviewBitmaps(images: Map<String, Bitmap>) {
    images.values.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
}

private fun CustomTemplateEditorDraft.hasWork(): Boolean =
    name.isNotBlank() || blocks.isNotEmpty() || logo != null || templateId != null ||
        orientation != CustomTemplatePageOrientation.PORTRAIT || photosPerPage != null ||
        documentPalette != DocumentPalette.DEFAULT

private fun newCustomTemplateBlock(kind: CustomTemplateBlockKind): CustomTemplateBlock {
    val id = UUID.randomUUID().toString()
    return CustomTemplateBlock(
        id = id,
        kind = kind,
        content = when (kind) {
            CustomTemplateBlockKind.HEADER -> "Judul laporan"
            CustomTemplateBlockKind.TEXT -> "Ringkasan pekerjaan"
            CustomTemplateBlockKind.SIGNATURE -> "Tanda tangan"
            CustomTemplateBlockKind.COMPANY_FOOTER -> "Informasi perusahaan"
            else -> ""
        },
        fieldName = if (kind == CustomTemplateBlockKind.NOTES) "CATATAN" else "JUDUL",
        fieldLabel = when (kind) {
            CustomTemplateBlockKind.NOTES -> "Catatan"
            CustomTemplateBlockKind.TABLE -> "Judul"
            CustomTemplateBlockKind.CUSTOM_FIELD -> "Keterangan kondisi"
            else -> ""
        },
        columns = 2,
        fieldId = if (kind == CustomTemplateBlockKind.CUSTOM_FIELD) id else "",
        pairStudioRules = kind == CustomTemplateBlockKind.PHOTO_PAIR,
        headingRole = com.fotolapor.poc.docx.PageHeadingRole.TITLE.takeIf { kind == CustomTemplateBlockKind.HEADER },
        canvasElements = if (kind == CustomTemplateBlockKind.CANVAS) listOf(
            com.fotolapor.poc.docx.CanvasElement(
                id = "$id-title",
                kind = com.fotolapor.poc.docx.CanvasElementKind.TEXT,
                leftPt = 48f,
                topPt = 56f,
                widthPt = 400f,
                heightPt = 44f,
                text = "JUDUL LAPORAN",
                textRole = com.fotolapor.poc.docx.CanvasTextRole.TITLE,
            ),
            com.fotolapor.poc.docx.CanvasElement(
                id = "$id-body",
                kind = com.fotolapor.poc.docx.CanvasElementKind.TEXT,
                leftPt = 48f,
                topPt = 120f,
                widthPt = 300f,
                heightPt = 60f,
                text = "Ringkasan pekerjaan",
                textRole = com.fotolapor.poc.docx.CanvasTextRole.BODY,
            ),
        ) else emptyList(),
    )
}

private fun readTemplateLogo(uri: Uri, resolver: ContentResolver): TemplateImage {
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            require(total <= MAX_LOGO_BYTES) { "Logo terlalu besar (maksimal 8 MiB)." }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    } ?: throw IOException("Logo tidak dapat dibaca.")

    val extension = when {
        bytes.size >= PNG_SIGNATURE.size && bytes.copyOfRange(0, PNG_SIGNATURE.size).contentEquals(PNG_SIGNATURE) -> "png"
        bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() -> "jpg"
        else -> throw IllegalArgumentException("Logo harus berupa PNG atau JPEG yang valid.")
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth in 1..MAX_LOGO_DIMENSION && bounds.outHeight in 1..MAX_LOGO_DIMENSION &&
        bounds.outWidth.toLong() * bounds.outHeight <= MAX_LOGO_PIXELS
    ) { "Dimensi logo melebihi batas aman." }
    return TemplateImage("word/media/logo.$extension", bytes)
}

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
private const val DOCX_MIME_TYPE =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private const val MAX_LOGO_BYTES = 8 * 1024 * 1024
private const val MAX_LOGO_DIMENSION = 8192
private const val MAX_LOGO_PIXELS = 16_000_000L
