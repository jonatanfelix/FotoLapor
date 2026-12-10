package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateLogoAlignment
import com.fotolapor.poc.docx.TemplateLogoSettings
import com.fotolapor.poc.docx.TemplateLogoSize
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTOS_PER_PAGE
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.template.TemplateStoreException
import com.fotolapor.poc.template.validateTemplateName
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.template.QuickTemplatePhotoMode
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.layout.DocumentPalette
import kotlinx.coroutines.launch

private val quickTemplateFieldDraftListSaver =
    androidx.compose.runtime.saveable.listSaver<
        List<com.fotolapor.poc.template.QuickTemplateFieldDraft>,
        String,
    >(
        save = { fields ->
            fields.flatMap { field ->
                listOf(
                    field.id,
                    field.label,
                    field.type.name,
                    field.required.toString(),
                    field.options.size.toString(),
                ) + field.options
            }
        },
        restore = { saved ->
            runCatching {
                val fields = mutableListOf<com.fotolapor.poc.template.QuickTemplateFieldDraft>()
                var index = 0
                while (index < saved.size) {
                    require(index + 5 <= saved.size)
                    val optionCount = saved[index + 4].toInt()
                    require(optionCount >= 0 && index + 5 + optionCount <= saved.size)
                    fields += com.fotolapor.poc.template.QuickTemplateFieldDraft(
                        id = saved[index],
                        label = saved[index + 1],
                        type = ReportFieldType.valueOf(saved[index + 2]),
                        required = saved[index + 3].toBooleanStrict(),
                        options = saved.subList(index + 5, index + 5 + optionCount),
                    )
                    index += 5 + optionCount
                }
                fields
            }.getOrDefault(emptyList())
        },
    )
private val quickTemplatePhotoAreaListSaver =
    androidx.compose.runtime.saveable.listSaver<
        List<com.fotolapor.poc.template.QuickTemplatePhotoArea>,
        String,
    >(
        save = { areas -> areas.flatMap { listOf(it.categoryId, it.label) } },
        restore = { saved ->
            runCatching {
                require(saved.size % 2 == 0)
                saved.chunked(2).map { pair ->
                    com.fotolapor.poc.template.QuickTemplatePhotoArea(
                        categoryId = pair[0],
                        label = pair[1],
                    )
                }
            }.getOrDefault(emptyList())
        },
    )

private data class CustomBlockPickerOption(
    val kind: CustomTemplateBlockKind,
    val label: String,
    val glyph: String,
    val description: String = "",
    val build: (CustomTemplateBlock) -> List<CustomTemplateBlock> = { listOf(it) },
) {
    val tileTag: String
        get() = label.lowercase()
            .replace("/", "-")
            .replace(" ", "-")
}

private fun blockOption(
    kind: CustomTemplateBlockKind,
    label: String,
    description: String,
    glyph: String,
): CustomBlockPickerOption = CustomBlockPickerOption(
    kind = kind,
    label = label,
    glyph = glyph,
    description = description,
)

private val repeatableTableOption = CustomBlockPickerOption(
    CustomTemplateBlockKind.TABLE, "Tabel", "D", "Susun kolom; isi baris saat membuat laporan.",
) { block ->
    listOf(block.copy(
        kind = CustomTemplateBlockKind.CUSTOM_FIELD,
        fieldId = block.id,
        fieldLabel = "Tabel",
        fieldType = com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW,
        fieldOptions = listOf(
            com.fotolapor.poc.docx.TemplateFieldOption("col-1", "Kolom 1"),
            com.fotolapor.poc.docx.TemplateFieldOption("col-2", "Kolom 2"),
        ),
    ))
}

internal fun CustomTemplateBlockKind.isPageFurniture() =
    this == CustomTemplateBlockKind.LOGO || this == CustomTemplateBlockKind.COMPANY_FOOTER

private val noteBlockOption = CustomBlockPickerOption(
    CustomTemplateBlockKind.NOTES, "Catatan", "C", "Kolom catatan terpisah yang diisi saat membuat laporan.",
) { block ->
    listOf(block.copy(
        kind = CustomTemplateBlockKind.CUSTOM_FIELD,
        fieldId = block.id,
        fieldLabel = "Catatan",
        fieldType = ReportFieldType.LONG_TEXT,
        noteAppearance = com.fotolapor.poc.docx.TemplateNoteAppearance(),
    ))
}

private val customBlockPickerOptions: List<CustomBlockPickerOption> = listOf(
    CustomBlockPickerOption(CustomTemplateBlockKind.HEADER, "Judul", "A"),
    CustomBlockPickerOption(CustomTemplateBlockKind.FIELD, "Info Petugas", "P") { block ->
        listOf(block.copy(fieldName = "PETUGAS", fieldLabel = "Petugas"))
    },
    CustomBlockPickerOption(CustomTemplateBlockKind.FIELD, "Tanggal", "T") { block ->
        listOf(block.copy(fieldName = "TANGGAL", fieldLabel = "Tanggal"))
    },
    CustomBlockPickerOption(CustomTemplateBlockKind.FIELD, "Lokasi", "L") { block ->
        listOf(block.copy(fieldName = "LOKASI", fieldLabel = "Lokasi"))
    },
    CustomBlockPickerOption(CustomTemplateBlockKind.PHOTO_GRID, "Photo Grid", "G"),
    CustomBlockPickerOption(
        CustomTemplateBlockKind.PHOTO_TIMELINE,
        "Timeline Foto",
        "K",
        description = "Foto dikelompokkan otomatis per tanggal capture.",
    ),
    CustomBlockPickerOption(
        CustomTemplateBlockKind.PHOTO_PAIR,
        "Sebelum/Sesudah",
        "B",
        description = "Dua panel sejajar memakai foto berkategori Sebelum dan Sesudah.",
    ) { block -> listOf(block.copy(pairStudioRules = true)) },
    noteBlockOption,
    CustomBlockPickerOption(CustomTemplateBlockKind.CUSTOM_FIELD, "Checklist", "V") { block ->
        listOf(
            block.copy(
                fieldLabel = "Checklist",
                fieldType = com.fotolapor.poc.docx.ReportFieldType.CHECKLIST,
                fieldOptions = listOf(
                    com.fotolapor.poc.docx.TemplateFieldOption("check-1", "Item 1"),
                ),
            ),
        )
    },
    CustomBlockPickerOption(CustomTemplateBlockKind.SIGNATURE, "Tanda Tangan", "S"),
    CustomBlockPickerOption(CustomTemplateBlockKind.LOGO, "Logo", "L"),
    CustomBlockPickerOption(CustomTemplateBlockKind.TEXT, "Teks", "T"),
    repeatableTableOption,
    CustomBlockPickerOption(CustomTemplateBlockKind.COMPANY_FOOTER, "Footer", "F"),
    CustomBlockPickerOption(CustomTemplateBlockKind.CANVAS, "Kanvas", "◻"),
)

@Composable
internal fun CustomTemplateLibraryScreen(
    templates: List<StoredTemplate>,
    errorMessage: String?,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onUse: (String) -> Unit,
    onPreview: (StoredTemplate) -> Unit,
    onEdit: (StoredTemplate) -> Unit,
    onDuplicate: (StoredTemplate) -> Unit,
    onRename: (StoredTemplate, String) -> Unit,
    onDelete: (String) -> Unit,
    backLabel: String = "Kembali ke pilihan template",
) {
    var renameTarget by remember { mutableStateOf<StoredTemplate?>(null) }
    var renameName by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StoredTemplate?>(null) }
    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "DESAIN TEMPLATE  /  OFFLINE",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                ),
            )
            Text("Template kustom", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Simpan format buatanmu dan gunakan kembali di laporan lain.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Disimpan: ${templates.size}/3 · Tersedia offline")
                    Text(
                        "Template bawaan selalu tersedia dan tidak memakai slot kustom.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "${templates.size}/3",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        if (templates.isNotEmpty()) {
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .testTag("create-custom-template"),
            ) { Text("Buat template baru") }
        }
        errorMessage?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (templates.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Belum ada template kustom", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tambahkan blok satu per satu untuk membuat format laporanmu sendiri.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onCreate,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("create-custom-template"),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Buat template") }
                }
            }
        } else {
            templates.forEach { template ->
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("custom-template-${template.id}"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(template.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Kustom · schema ${template.schemaVersion} · revisi ${template.contentRevision}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onPreview(template) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("preview-custom-template-${template.id}"),
                            ) { Text("Preview") }
                            Button(
                                onClick = { onUse(template.id) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("use-custom-template-${template.id}"),
                            ) { Text("Gunakan") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (template.sourceKind == "IN_APP") {
                                OutlinedButton(
                                    onClick = { onEdit(template) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        .testTag("edit-custom-template-${template.id}"),
                                ) { Text("Edit") }
                                OutlinedButton(
                                    onClick = { onDuplicate(template) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        .testTag("duplicate-custom-template-${template.id}"),
                                ) { Text("Duplikasi") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    renameName = template.name
                                    renameTarget = template
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("rename-custom-template-${template.id}"),
                            ) { Text("Ubah nama") }
                            OutlinedButton(
                                onClick = { deleteTarget = template },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .semantics {
                                        contentDescription = "Hapus template ${template.name}"
                                        role = Role.Button
                                    },
                            ) { Text("Hapus") }
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(backLabel) }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ubah nama template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hanya nama di galeri yang berubah. Desain dan laporan yang sudah dibuat tetap sama.")
                    OutlinedTextField(
                        value = renameName,
                        onValueChange = { renameName = it },
                        label = { Text("Nama template") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rename-custom-template-name"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = renameName
                        renameTarget = null
                        onRename(target, newName)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm-rename-custom-template"),
                ) { Text("Simpan nama") }
            },
            dismissButton = {
                TextButton(
                    onClick = { renameTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Batal") }
            },
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus template kustom?") },
            text = {
                Text("${target.name} akan hilang dari pilihan template dan slotnya dapat dipakai kembali. Laporan yang sudah memakai definisi ini tetap tersimpan.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDelete(target.id)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm-delete-custom-template"),
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
internal fun CustomTemplateStartScreen(
    onStartReady: () -> Unit,
    onStartQuick: () -> Unit,
    onStartBlank: () -> Unit,
    onDuplicateBuiltIn: () -> Unit,
    onBack: () -> Unit,
    resumeDraft: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize()
            .background(studioPaper())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("template-studio-start"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali ke template")
            }
            Text("Buat template", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                "TEMPLATE STUDIO",
                color = studioAccent(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
            )
            Text(
                "Mulai dengan caramu.",
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Desain sekali. Pakai ulang untuk laporan lain.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (resumeDraft != null) {
            Button(onClick = resumeDraft, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("resume-template-draft")) { Text("Lanjutkan draf lokal") }
        }
        StudioStartRoute(
            number = "01",
            title = "Desain siap pakai",
            description = "Pakai contoh yang sudah punya susunan.",
            action = "Lihat desain",
            tag = "ready",
            onClick = onStartReady,
            primary = true,
        )
        StudioStartRoute(
            number = "02",
            title = "Mulai kosong",
            description = "Susun isi sendiri. Tidak ada kolom bawaan.",
            action = "Buka halaman kosong",
            tag = "blank",
            onClick = onStartBlank,
            primary = false,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = studioTint(),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Template bukan laporan", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Belum ada proyek atau data pekerjaan yang perlu diisi.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider()
            Text(
                "CARA LAIN",
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
            Box(Modifier.testTag("template-start-quick-card")) {
                TextButton(
                    onClick = onStartQuick,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("start-template-quick"),
                ) { Text("Mulai dengan cara mudah") }
            }
            Box(Modifier.testTag("template-start-duplicate-card")) {
                TextButton(
                    onClick = onDuplicateBuiltIn,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("start-template-duplicate"),
                ) { Text("Pilih template untuk diduplikasi") }
            }
            Text(
                "Impor Word tetap tersedia terpisah di Template Saya.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StudioStartRoute(
    number: String,
    title: String,
    description: String,
    action: String,
    tag: String,
    onClick: () -> Unit,
    primary: Boolean,
) {
    val accent = studioAccent()
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("template-start-$tag-card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    number,
                    modifier = Modifier.background(studioTint(), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = accent,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val actionModifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("start-template-$tag")
            if (primary) {
                Button(
                    onClick = onClick,
                    modifier = actionModifier,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (studioLight()) Color.White else MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(action) }
            } else {
                OutlinedButton(
                    onClick = onClick,
                    modifier = actionModifier,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                ) { Text(action) }
            }
        }
    }
}

@Composable
private fun studioLight(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

@Composable
private fun studioPaper(): Color =
    if (studioLight()) Color(0xFFF5F7F3) else MaterialTheme.colorScheme.background

@Composable
private fun studioTint(): Color =
    if (studioLight()) Color(0xFFE4F2E9) else MaterialTheme.colorScheme.primaryContainer

@Composable
private fun studioAccent(): Color =
    if (studioLight()) Color(0xFF0C694E) else MaterialTheme.colorScheme.primary

@Composable
internal fun QuickTemplateBuilderScreen(
    templateCount: Int,
    isSaving: Boolean,
    limitReached: Boolean,
    errorMessage: String?,
    logo: TemplateImage?,
    onChooseLogo: () -> Unit,
    onRemoveLogo: () -> Unit,
    onSave: (String, com.fotolapor.poc.template.QuickTemplateDraft) -> Unit,
    onOpenAdvanced: (String, com.fotolapor.poc.template.QuickTemplateDraft) -> Unit,
    onBack: () -> Unit,
) {
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Inspeksi Gudang") }
    var title by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("LAPORAN INSPEKSI GUDANG")
    }
    var companyInfo by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("")
    }
    var includeDate by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var includeStaff by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var includeLocation by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var customFields by androidx.compose.runtime.saveable.rememberSaveable(
        stateSaver = quickTemplateFieldDraftListSaver,
    ) {
        mutableStateOf(
            listOf(
                com.fotolapor.poc.template.QuickTemplateFieldDraft(
                    label = "Kondisi Rak",
                    type = ReportFieldType.SHORT_TEXT,
                    options = listOf("Baik", "Perlu tindak lanjut"),
                ),
            ),
        )
    }
    var fieldTypeMenuExpandedFor by remember { mutableStateOf<String?>(null) }
    var includeChecklist by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var checklistFieldId by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(java.util.UUID.randomUUID().toString())
    }
    var checklistLabel by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("Pemeriksaan")
    }
    var checklistItems by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("Kebersihan, Keamanan, Kondisi Rak")
    }
    var checklistResponseModeName by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK.name)
    }
    var photoColumns by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(2) }
    var photoLabel by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("Foto Dokumentasi")
    }
    var showPhotoLabel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var photoModeName by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(QuickTemplatePhotoMode.GENERAL.name)
    }
    var photoAreas by androidx.compose.runtime.saveable.rememberSaveable(
        stateSaver = quickTemplatePhotoAreaListSaver,
    ) {
        mutableStateOf(
            listOf(
                com.fotolapor.poc.template.QuickTemplatePhotoArea(label = "Area Masuk"),
                com.fotolapor.poc.template.QuickTemplatePhotoArea(label = "Rak Penyimpanan"),
            ),
        )
    }
    var orientationName by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(CustomTemplatePageOrientation.PORTRAIT.name)
    }
    var validationError by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var showTryFill by remember { mutableStateOf(false) }
    val orientation = CustomTemplatePageOrientation.valueOf(orientationName)
    val photoMode = QuickTemplatePhotoMode.valueOf(photoModeName)
    val draft = remember(
        title, includeDate, includeStaff, includeLocation, customFields, includeChecklist,
        checklistFieldId, checklistLabel, checklistItems, photoColumns, photoMode, photoAreas,
        checklistResponseModeName,
        photoLabel, showPhotoLabel,
        orientation, logo, companyInfo,
    ) {
        com.fotolapor.poc.template.QuickTemplateDraft(
            documentTitle = title,
            includeDate = includeDate,
            includeStaff = includeStaff,
            includeLocation = includeLocation,
            customFields = customFields,
            includeChecklist = includeChecklist,
            checklistFieldId = checklistFieldId,
            checklistLabel = checklistLabel,
            checklistItems = checklistItems.split(',').map(String::trim).filter(String::isNotEmpty),
            checklistResponseMode = com.fotolapor.poc.docx.ChecklistResponseMode.valueOf(checklistResponseModeName),
            photoColumns = photoColumns,
            photoLabel = photoLabel,
            showPhotoLabel = showPhotoLabel,
            photoMode = photoMode,
            photoAreas = photoAreas,
            orientation = orientation,
            companyInfo = companyInfo,
            logo = logo,
        )
    }

    BackHandler(enabled = showTryFill || step > 0) {
        if (showTryFill) showTryFill = false else step = (step - 1).coerceAtLeast(0)
    }

    val stepLabels = listOf("Identitas", "Informasi", "Foto", "Preview")
    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = if (step == 0) onBack else { { step -= 1 } },
                enabled = !isSaving,
                modifier = Modifier.heightIn(min = 48.dp).testTag("quick-builder-back"),
            ) { Text("‹ Kembali") }
            Text("$templateCount/3", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                "BUAT TEMPLATE · MUDAH",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("Langkah ${step + 1} dari 4", style = MaterialTheme.typography.titleLarge)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stepLabels[step],
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            Text("${step + 1} / 4", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { (step + 1) / 4f },
            modifier = Modifier.fillMaxWidth().testTag("quick-builder-progress"),
        )
        when (step) {
            0 -> {
                Text("Beri nama template dan judul yang akan terlihat pada dokumen.")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Nama template") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick-builder-name"),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Judul dokumen") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth().testTag("quick-builder-title"),
                )
                OutlinedTextField(
                    value = companyInfo,
                    onValueChange = { companyInfo = it },
                    label = { Text("Informasi perusahaan (opsional)") },
                    supportingText = { Text("Nama atau kontak perusahaan yang ingin tampil pada laporan.") },
                    modifier = Modifier.fillMaxWidth().testTag("quick-builder-company-info"),
                )
                Text("Identitas perusahaan (opsional)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onChooseLogo,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag("quick-builder-logo-choose"),
                        enabled = !isSaving,
                    ) { Text(if (logo == null) "Pilih logo" else "Ganti logo") }
                    if (logo != null) {
                        TextButton(
                            onClick = onRemoveLogo,
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("quick-builder-logo-remove"),
                            enabled = !isSaving,
                        ) { Text("Hapus") }
                    }
                }
                Text(
                    if (logo == null) "Logo PNG/JPEG opsional; file disimpan di template ini."
                    else "Logo tersimpan di template lokal (${logo.bytes.size} byte).",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("quick-builder-logo-status"),
                )
            }
            1 -> {
                Text("Pilih informasi yang ingin dikumpulkan. Field laporan dibuat otomatis dari pilihan ini.")
                QuickBuilderToggle("Tanggal", includeDate) { includeDate = it }
                QuickBuilderToggle("Petugas", includeStaff) { includeStaff = it }
                QuickBuilderToggle("Lokasi", includeLocation) { includeLocation = it }
                customFields.forEachIndexed { index, field ->
                    val fieldTagSuffix = if (index == 0) "" else "-$index"
                    val fieldType = field.type
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("quick-builder-custom-field-$index"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Informasi ${index + 1}",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (customFields.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            customFields = customFields.filterNot { it.id == field.id }
                                            validationError = null
                                        },
                                        modifier = Modifier.testTag("quick-builder-remove-field-$index"),
                                    ) { Text("Hapus") }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Urutan ${index + 1}",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                TextButton(
                                    onClick = {
                                        val reordered = customFields.toMutableList()
                                        val moved = reordered.removeAt(index)
                                        reordered.add(index - 1, moved)
                                        customFields = reordered
                                        validationError = null
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                        .testTag("quick-builder-field-move-up-$index")
                                        .semantics {
                                            contentDescription =
                                                "Pindahkan ${field.label.ifBlank { "informasi ${index + 1}" }} ke atas"
                                        },
                                ) { Text("Naik") }
                                TextButton(
                                    onClick = {
                                        val reordered = customFields.toMutableList()
                                        val moved = reordered.removeAt(index)
                                        reordered.add(index + 1, moved)
                                        customFields = reordered
                                        validationError = null
                                    },
                                    enabled = index < customFields.lastIndex,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                        .testTag("quick-builder-field-move-down-$index")
                                        .semantics {
                                            contentDescription =
                                                "Pindahkan ${field.label.ifBlank { "informasi ${index + 1}" }} ke bawah"
                                        },
                                ) { Text("Turun") }
                            }
                            OutlinedTextField(
                                value = field.label,
                                onValueChange = { value ->
                                    customFields = customFields.map {
                                        if (it.id == field.id) it.copy(label = value) else it
                                    }
                                    validationError = null
                                },
                                label = { Text("Nama informasi") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("quick-builder-field-label$fieldTagSuffix"),
                            )
                            Box {
                                OutlinedButton(
                                    onClick = { fieldTypeMenuExpandedFor = field.id },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("quick-builder-field-type$fieldTagSuffix"),
                                ) {
                                    Text("Jenis jawaban: ${quickFieldTypeLabel(fieldType)}")
                                }
                                DropdownMenu(
                                    expanded = fieldTypeMenuExpandedFor == field.id,
                                    onDismissRequest = { fieldTypeMenuExpandedFor = null },
                                ) {
                                    listOf(
                                        ReportFieldType.SHORT_TEXT,
                                        ReportFieldType.LONG_TEXT,
                                        ReportFieldType.NUMBER,
                                        ReportFieldType.DATE,
                                        ReportFieldType.SINGLE_CHOICE,
                                        ReportFieldType.MULTIPLE_CHOICE,
                                        ReportFieldType.REPEATABLE_ROW,
                                        ReportFieldType.BOOLEAN,
                                    ).forEach { type ->
                                        DropdownMenuItem(
                                            text = { Text(quickFieldTypeLabel(type)) },
                                            onClick = {
                                                customFields = customFields.map {
                                                    if (it.id == field.id) {
                                                        it.copy(
                                                            type = type,
                                                            options = if (
                                                                type == ReportFieldType.SINGLE_CHOICE ||
                                                                type == ReportFieldType.MULTIPLE_CHOICE ||
                                                                type == ReportFieldType.REPEATABLE_ROW
                                                            ) it.options else emptyList(),
                                                        )
                                                    } else it
                                                }
                                                fieldTypeMenuExpandedFor = null
                                                validationError = null
                                            },
                                            modifier = Modifier.testTag(
                                                "quick-builder-field-type-${type.name}$fieldTagSuffix",
                                            ),
                                        )
                                    }
                                }
                            }
                            if (fieldType == ReportFieldType.SINGLE_CHOICE ||
                                fieldType == ReportFieldType.MULTIPLE_CHOICE ||
                                fieldType == ReportFieldType.REPEATABLE_ROW
                            ) {
                                OutlinedTextField(
                                    value = field.options.joinToString(", "),
                                    onValueChange = { value ->
                                        customFields = customFields.map {
                                            if (it.id == field.id) {
                                                it.copy(options = value.split(',').map(String::trim))
                                            } else it
                                        }
                                        validationError = null
                                    },
                                    label = {
                                        Text(
                                            if (fieldType == ReportFieldType.REPEATABLE_ROW) {
                                                "Kolom tabel (pisahkan dengan koma)"
                                            } else {
                                                "Pilihan (pisahkan dengan koma)"
                                            },
                                        )
                                    },
                                    supportingText = {
                                        Text(
                                            if (fieldType == ReportFieldType.REPEATABLE_ROW) {
                                                "Gunakan 2–8 kolom, misalnya Item, Status, Catatan."
                                            } else {
                                                "Masukkan minimal 2 pilihan yang berbeda."
                                            },
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("quick-builder-field-options$fieldTagSuffix"),
                                )
                            }
                            QuickBuilderToggle("Wajib diisi", field.required) { required ->
                                customFields = customFields.map {
                                    if (it.id == field.id) it.copy(required = required) else it
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        customFields = customFields + com.fotolapor.poc.template.QuickTemplateFieldDraft(
                            label = "",
                        )
                        validationError = null
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("quick-builder-add-field"),
                ) { Text("Tambah informasi") }
            }
            2 -> {
                Text("Pilih kelompok foto dan tampilan dokumen.")
                QuickBuilderToggle("Tambahkan checklist pemeriksaan", includeChecklist) {
                    includeChecklist = it
                    validationError = null
                }
                if (includeChecklist) {
                    OutlinedTextField(
                        value = checklistLabel,
                        onValueChange = { checklistLabel = it; validationError = null },
                        label = { Text("Nama checklist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick-builder-checklist-label"),
                    )
                    OutlinedTextField(
                        value = checklistItems,
                        onValueChange = { checklistItems = it; validationError = null },
                        label = { Text("Item pemeriksaan") },
                        supportingText = { Text("Pisahkan item dengan koma, misalnya: Kebersihan, Keamanan, Kondisi Rak") },
                        modifier = Modifier.fillMaxWidth().testTag("quick-builder-checklist-items"),
                    )
                    ChecklistResponseModePicker(draft.checklistResponseMode, "quick-builder-checklist-mode") {
                        checklistResponseModeName = it.name
                        validationError = null
                    }
                }
                Text("Kelompok foto")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = photoMode == QuickTemplatePhotoMode.GENERAL,
                        onClick = { photoModeName = QuickTemplatePhotoMode.GENERAL.name },
                        label = { Text("Foto umum") },
                        modifier = Modifier.testTag("quick-builder-photo-mode-all"),
                    )
                    FilterChip(
                        selected = photoMode == QuickTemplatePhotoMode.BEFORE_AFTER,
                        onClick = { photoModeName = QuickTemplatePhotoMode.BEFORE_AFTER.name },
                        label = { Text("Sebelum & sesudah") },
                        modifier = Modifier.testTag("quick-builder-photo-mode-before-after"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = photoMode == QuickTemplatePhotoMode.TIMELINE,
                        onClick = { photoModeName = QuickTemplatePhotoMode.TIMELINE.name },
                        label = { Text("Per tanggal") },
                        modifier = Modifier.testTag("quick-builder-photo-mode-timeline"),
                    )
                    FilterChip(
                        selected = photoMode == QuickTemplatePhotoMode.BY_AREA,
                        onClick = { photoModeName = QuickTemplatePhotoMode.BY_AREA.name; validationError = null },
                        label = { Text("Per area") },
                        modifier = Modifier.testTag("quick-builder-photo-mode-areas"),
                    )
                }
                Text(
                    when (photoMode) {
                        QuickTemplatePhotoMode.GENERAL -> "Semua foto laporan masuk ke satu galeri."
                        QuickTemplatePhotoMode.BEFORE_AFTER ->
                            "Foto laporan dapat ditandai Sebelum atau Sesudah."
                        QuickTemplatePhotoMode.BY_AREA ->
                            "Beri nama area. Saat mengelola foto laporan, foto dapat dimasukkan ke kelompok yang sama."
                        QuickTemplatePhotoMode.TIMELINE ->
                            "Foto dikelompokkan otomatis berdasarkan tanggal capture, tanpa input tambahan."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (photoMode == QuickTemplatePhotoMode.BY_AREA) {
                    photoAreas.forEachIndexed { index, area ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = area.label,
                                onValueChange = { value ->
                                    photoAreas = photoAreas.mapIndexed { areaIndex, current ->
                                        if (areaIndex == index) current.copy(label = value) else current
                                    }
                                    validationError = null
                                },
                                label = { Text("Area ${index + 1}") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                                    .testTag("quick-builder-photo-area-$index"),
                            )
                            TextButton(
                                onClick = {
                                    if (photoAreas.size > 1) {
                                        photoAreas = photoAreas.filterIndexed { areaIndex, _ -> areaIndex != index }
                                        validationError = null
                                    }
                                },
                                enabled = photoAreas.size > 1,
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("quick-builder-remove-photo-area-$index"),
                            ) { Text("Hapus") }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            photoAreas = photoAreas + com.fotolapor.poc.template.QuickTemplatePhotoArea(
                                label = "Area ${photoAreas.size + 1}",
                            )
                            validationError = null
                        },
                        enabled = photoAreas.size < 8,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("quick-builder-add-photo-area"),
                    ) { Text("Tambah area foto") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..4).forEach { count ->
                        FilterChip(
                            selected = photoColumns == count,
                            onClick = { photoColumns = count },
                            label = { Text("$count") },
                            modifier = Modifier.testTag("quick-builder-photo-columns-$count"),
                        )
                    }
                }
                if (photoMode == QuickTemplatePhotoMode.GENERAL) {
                    Card(
                        modifier = Modifier.fillMaxWidth()
                            .testTag("quick-builder-photo-settings"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Pengaturan Photo Grid", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = photoLabel,
                                onValueChange = { photoLabel = it; validationError = null },
                                label = { Text("Label Nama") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("quick-builder-photo-label"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    "Tampilkan Judul",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Switch(
                                    checked = showPhotoLabel,
                                    onCheckedChange = { showPhotoLabel = it; validationError = null },
                                    modifier = Modifier.testTag("quick-builder-photo-title-toggle"),
                                )
                            }
                        }
                    }
                }
                Text("Orientasi halaman")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CustomTemplatePageOrientation.entries.forEach { choice ->
                        FilterChip(
                            selected = orientation == choice,
                            onClick = { orientationName = choice.name },
                            label = { Text(choice.label) },
                        )
                    }
                }
            }
            else -> {
                Text("Preview langsung · DATA CONTOH", color = MaterialTheme.colorScheme.primary)
                CustomTemplateDraftPreview(
                    blocks = com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createBlocks(draft),
                    logo = draft.logo,
                    orientation = orientation,
                    photosPerPage = null,
                    samplePhotoCount = 4,
                    scalarValuesOverrides = mapOf("JUDUL" to title.trim()),
                    previewTagPrefix = "quick-builder",
                )
                OutlinedButton(
                    onClick = {
                        try {
                            onOpenAdvanced(name.trim(), draft)
                            validationError = null
                        } catch (failure: IllegalArgumentException) {
                            validationError = failure.message ?: "Periksa susunan template."
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("quick-builder-advanced"),
                ) { Text("Lanjutkan di editor lanjutan") }
                if (limitReached) {
                    Text("Batas Free 3 template tersimpan telah tercapai. Hapus satu template atau edit template yang ada.")
                }
            }
        }
        validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("quick-builder-error")) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step in 1..2) {
                OutlinedButton(
                    onClick = { step -= 1; validationError = null },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Sebelumnya") }
            }
            if (step < 3) {
                Button(
                    onClick = {
                        val error = when (step) {
                            0 -> when {
                                name.isBlank() -> "Nama template wajib diisi."
                                title.isBlank() -> "Judul dokumen wajib diisi."
                                else -> null
                            }
                            1 -> if (customFields.any { it.label.isBlank() }) {
                                "Nama informasi tambahan wajib diisi."
                            } else null
                            else -> when {
                                includeChecklist && checklistLabel.isBlank() -> "Nama checklist wajib diisi."
                                includeChecklist && checklistItems.split(',').none { it.isNotBlank() } ->
                                    "Tambahkan minimal satu item checklist."
                                else -> null
                            }
                        }
                        if (error == null) {
                            try {
                                com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createBlocks(draft)
                                validationError = null
                                step += 1
                            } catch (failure: IllegalArgumentException) {
                                validationError = failure.message
                            }
                        } else validationError = error
                    },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("quick-builder-next"),
                ) { Text("Lanjut") }
            } else {
                OutlinedButton(
                    onClick = { showTryFill = true },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("quick-builder-try-fill"),
                ) { Text("Coba isi") }
                Button(
                    onClick = { onSave(name.trim(), draft) },
                    enabled = !isSaving && !limitReached && name.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                        .testTag("quick-builder-save"),
                ) { Text(if (isSaving) "Menyimpan…" else "Simpan template") }
            }
        }
    }
    if (showTryFill) {
        val document = runCatching {
            com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createDocument(draft)
        }.getOrNull()
        if (document != null) {
            Dialog(
                onDismissRequest = { showTryFill = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                TemplateTryFillScreen(
                    document = document,
                    blocks = com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createBlocks(draft),
                    logo = draft.logo,
                    orientation = orientation,
                    photosPerPage = null,
                    onBack = { showTryFill = false },
                )
            }
        }
    }
}

@Composable
private fun QuickBuilderToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun quickFieldTypeLabel(type: ReportFieldType): String = when (type) {
    ReportFieldType.SHORT_TEXT -> "Teks singkat"
    ReportFieldType.LONG_TEXT -> "Teks panjang"
    ReportFieldType.NUMBER -> "Angka"
    ReportFieldType.DATE -> "Tanggal"
    ReportFieldType.SINGLE_CHOICE -> "Pilih satu"
    ReportFieldType.MULTIPLE_CHOICE -> "Pilih beberapa"
    ReportFieldType.BOOLEAN -> "Ya/Tidak"
    ReportFieldType.CHECKLIST -> "Checklist"
    ReportFieldType.REPEATABLE_ROW -> "Tabel berulang"
}

@Composable
internal fun BuiltInTemplateDuplicateScreen(
    templates: List<BuiltInTemplate>,
    onSelect: (BuiltInTemplate) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Kembali")
        }
        Text("Duplikasi template bawaan", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Buat salinan yang bisa diedit. Desain bawaan dan laporan yang sudah memakainya tidak berubah.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        templates.forEach { template ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(template.name, style = MaterialTheme.typography.titleMedium)
                    Text(template.purpose, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = { onSelect(template) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("duplicate-template-${template.id}"),
                    ) { Text("Duplikasi dan edit") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomTemplateEditorScreen(
    resumedDraft: Boolean,
    isEditing: Boolean,
    name: String,
    blocks: List<CustomTemplateBlock>,
    logo: TemplateImage?,
    orientation: CustomTemplatePageOrientation,
    photosPerPage: Int?,
    templateCount: Int,
    isSaving: Boolean,
    errorMessage: String?,
    limitReached: Boolean,
    onNameChange: (String) -> Unit,
    onOrientationChange: (CustomTemplatePageOrientation) -> Unit,
    onPhotosPerPageChange: (Int?) -> Unit,
    onAddBlock: (List<CustomTemplateBlock>) -> Unit,
    createBlock: (CustomTemplateBlockKind) -> CustomTemplateBlock = { kind ->
        CustomTemplateBlock(id = "$kind-fallback", kind = kind)
    },
    onUpdateBlock: (CustomTemplateBlock) -> Unit,
    onMoveBlock: (String, Int) -> Unit,
    onRemoveBlock: (String) -> Unit,
    onDuplicateBlock: (String) -> Unit,
    undoBlockChange: (() -> Unit)?,
    redoBlockChange: (() -> Unit)?,
    onChooseLogo: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onManageTemplates: () -> Unit,
    onDismissLimit: () -> Unit,
    documentPalette: DocumentPalette = DocumentPalette.DEFAULT,
    onDocumentPaletteChange: (DocumentPalette) -> Unit,
    onSaveDraft: (() -> Unit)? = null,
    originalDocument: TemplateDocument? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val nameSection = remember { BringIntoViewRequester() }
    val photoSection = remember { BringIntoViewRequester() }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var editorControlsOpen by remember { mutableStateOf(false) }
    var pendingFirstField by remember { mutableStateOf<CustomTemplateBlock?>(null) }
    var firstFieldError by remember { mutableStateOf<String?>(null) }
    val firstFieldEditor = pendingFirstField != null
    var gridSettingsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var canvasEditorBlockId by remember { mutableStateOf<String?>(null) }
    var newCanvas by remember { mutableStateOf<CustomTemplateBlock?>(null) }
    var showPageManager by rememberSaveable { mutableStateOf(false) }
    val manualPageRequest = remember { mutableStateOf<String?>(null) }
    val manualPages = remember(blocks) { blocks.filter { it.kind == CustomTemplateBlockKind.CANVAS } }
    var showPalette by rememberSaveable { mutableStateOf(false) }
    var photoPairBlockId by rememberSaveable { mutableStateOf<String?>(null) }
    var gridLabel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Foto Dokumentasi") }
    var gridColumns by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(2) }
    var gridShowTitle by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var photosPerPageMenuExpanded by remember { mutableStateOf(false) }
    var examplePhotoCount by rememberSaveable { mutableStateOf(if (blocks.any { it.threePhotoGallery }) 3 else 4) }
    var focusBlockOnly by remember { mutableStateOf(false) }
    var selectedBlockId by remember { mutableStateOf<String?>(null) }
    var tryFillDocument by remember { mutableStateOf<TemplateDocument?>(null) }
    var tryFillError by remember { mutableStateOf<String?>(null) }
    var hasUnsavedEdits by rememberSaveable {
        mutableStateOf(
            resumedDraft || !isEditing && (
                blocks.isNotEmpty() || name.isNotEmpty() || logo != null || photosPerPage != null ||
                    orientation != CustomTemplatePageOrientation.PORTRAIT || documentPalette != DocumentPalette.DEFAULT
                ),
        )
    }
    var showSaveReview by remember { mutableStateOf(false) }
    var reviewError by remember { mutableStateOf<String?>(null) }
    val fullPreviewRequest = remember { mutableStateOf(false) }
    val singlePhotoPair = remember(blocks) { blocks.singleOrNull { it.kind == CustomTemplateBlockKind.PHOTO_PAIR } }
    val customPhotoCategories = remember(blocks) {
        blocks.asSequence()
            .filter {
                (it.kind == CustomTemplateBlockKind.PHOTO_LIST ||
                    it.kind == CustomTemplateBlockKind.PHOTO_GRID ||
                    it.kind == CustomTemplateBlockKind.PHOTO_TIMELINE) &&
                    it.photoCategoryId !in PhotoFlowCategories.supportedIds
            }
            .distinctBy(CustomTemplateBlock::photoCategoryId)
            .map { block ->
                TemplatePhotoCategory(
                    categoryId = block.photoCategoryId,
                    label = block.photoCategoryLabel?.takeIf(String::isNotBlank) ?: block.photoCategoryId,
                )
            }
            .toList()
    }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    fun compileDraft(): TemplateDocument = CustomTemplateDocumentFactory.create(
        blocks = blocks,
        logo = logo,
        orientation = orientation,
        photosPerPage = photosPerPage,
        modernDesign = true,
        documentPalette = documentPalette,
        originalDocument = originalDocument,
    )

    fun selectFromPage(id: String) {
        if (blocks.none { it.id == id }) return
        selectedBlockId = id
        focusBlockOnly = true
        editorControlsOpen = true
    }

    fun moveBlockTo(id: String, targetId: String) {
        val from = blocks.indexOfFirst { it.id == id }
        val to = blocks.indexOfFirst { it.id == targetId }
        if (from >= 0 && to >= 0 && from != to) {
            hasUnsavedEdits = true
            onMoveBlock(id, to - from)
        }
    }

    fun closeControls() {
        editorControlsOpen = false
        focusBlockOnly = false
        pendingFirstField = null
        firstFieldError = null
        addMenuExpanded = false
        gridSettingsOpen = false
    }

    fun requestExit() {
        if (isSaving) return
        if (hasUnsavedEdits) showDiscardConfirmation = true else onBack()
    }
    BackHandler(enabled = true) {
        when {
            tryFillDocument != null -> tryFillDocument = null
            editorControlsOpen -> closeControls()
            else -> requestExit()
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
            .background(studioPaper())
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = studioTint(),
            ) {
                IconButton(
                    onClick = ::requestExit,
                    enabled = !isSaving,
                    modifier = Modifier.size(48.dp).testTag("template-editor-back"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "TEMPLATE STUDIO",
                    color = studioAccent(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    if (isEditing) "Edit Template" else "Buat Template",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Mode desain template · perubahan disimpan ke template ini",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedButton(
                enabled = blocks.isNotEmpty() && !isSaving,
                onClick = { fullPreviewRequest.value = true },
                modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("template-editor-full-preview"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("Perbesar", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (undoBlockChange != null || redoBlockChange != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { undoBlockChange?.invoke() },
                    enabled = undoBlockChange != null && !isSaving,
                    modifier = Modifier.testTag("template-editor-undo"),
                ) { Text("Urungkan") }
                TextButton(
                    onClick = { redoBlockChange?.invoke() },
                    enabled = redoBlockChange != null && !isSaving,
                    modifier = Modifier.testTag("template-editor-redo"),
                ) { Text("Ulangi") }
            }
        }

        errorMessage?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 96.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .testTag("template-editor-error")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("template-editor-step-preview"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (blocks.isEmpty()) "DRAF KOSONG  /  ${orientation.label}"
                    else "PRATINJAU  /  DATA CONTOH",
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                    color = studioAccent(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                )
                TextButton(
                    onClick = {
                        keyboardController?.hide()
                        showPageManager = true
                    },
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-manage-pages"),
                ) { Text("Kelola halaman") }
            }
            if (blocks.isEmpty()) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                        .fillMaxWidth(0.83f)
                        .aspectRatio(orientation.pageWidthPoints / orientation.pageHeightPoints)
                        .testTag("template-editor-empty-preview"),
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    ) {
                        Text(
                            "Halaman kosong",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = {
                                newCanvas = createBlock(CustomTemplateBlockKind.CANVAS).copy(canvasElements = emptyList())
                            },
                            enabled = !isSaving,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-open-empty-canvas"),
                        ) { Text("Edit kanvas kosong") }
                        OutlinedButton(
                            onClick = {
                                pendingFirstField = createBlock(CustomTemplateBlockKind.CUSTOM_FIELD).copy(fieldLabel = "")
                                editorControlsOpen = true
                            },
                            enabled = !isSaving,
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("template-editor-add-first-field"),
                        ) { Text("+ Tambah kolom data") }
                    }
                }
            } else {
                CustomTemplateDraftPreview(
                    blocks = blocks,
                    logo = logo,
                    orientation = orientation,
                    photosPerPage = photosPerPage,
                    samplePhotoCount = examplePhotoCount,
                    pageWidthFraction = 1f,
                    compact = true,
                    fullScreenRequest = fullPreviewRequest,
                    documentPalette = documentPalette,
                    originalDocument = originalDocument,
                    selectedBlockId = selectedBlockId,
                    onBlockSelected = { if (!isSaving) selectFromPage(it) },
                    manualPageRequest = manualPageRequest,
                )
                Text(
                    "Ketuk elemen di pratinjau untuk memilihnya. Tekan “Perbesar” untuk membaca detail.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (blocks.any { block ->
                        when (block.kind) {
                            CustomTemplateBlockKind.PHOTO_LIST, CustomTemplateBlockKind.PHOTO_GRID,
                            CustomTemplateBlockKind.PHOTO_PAIR, CustomTemplateBlockKind.PHOTO_TIMELINE -> true
                            CustomTemplateBlockKind.CANVAS -> block.canvasElements.any {
                                it.kind == com.fotolapor.poc.docx.CanvasElementKind.PHOTO
                            }
                            else -> false
                        }
                    }
                ) {
                    Text("Simulasi jumlah foto", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val counts = if (blocks.any { it.threePhotoGallery }) listOf(0, 1, 3, 12) else listOf(0, 4, 12)
                        counts.forEach { count ->
                            FilterChip(
                                selected = examplePhotoCount == count,
                                onClick = { examplePhotoCount = count },
                                label = { Text(if (count == 0) "Tanpa foto" else "$count foto") },
                                modifier = Modifier.testTag("template-preview-sample-photos-$count"),
                            )
                        }
                    }
                    Text(
                        "Simulasi saja. Jumlah halaman alur dapat berubah saat data laporan berbeda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (blocks.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("editor-block-chip-rail"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                blocks.forEach { block ->
                    FilterChip(
                        selected = block.id == selectedBlockId,
                        onClick = { if (!isSaving) selectFromPage(block.id) },
                        label = {
                            Text(
                                block.fieldLabel.ifBlank {
                                    block.content.substringBefore('\n')
                                        .ifBlank { block.kind.displayName() }
                                },
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("editor-block-chip-${block.id}"),
                    )
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(nameSection)
                .testTag("template-editor-step-identity"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TemplateEditorStepHeading("01", "Identitas", "Nama untuk galeri saja; judul dokumen tetap terpisah.")
                OutlinedTextField(
                    value = name,
                    onValueChange = { value ->
                        hasUnsavedEdits = true
                        onNameChange(value)
                    },
                    label = { Text("Nama template") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom-template-name"),
                )
            }
        }


        Card(
            modifier = Modifier.fillMaxWidth().testTag("template-editor-step-layout"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TemplateEditorStepHeading(
                    "02",
                    "Susunan foto",
                    "Atur kelompok foto dan tata letak halaman.",
                    modifier = Modifier.bringIntoViewRequester(photoSection),
                )
                blocks.forEachIndexed { index, block ->
                    if (block.kind == CustomTemplateBlockKind.PHOTO_PAIR) {
                        OutlinedButton(
                            onClick = { photoPairBlockId = block.id },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("template-photo-pair-settings-${block.id}"),
                        ) { Text("Atur foto · ${index + 1}. Sebelum–Sesudah") }
                        Text(block.photoPairSummary(), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Orientasi halaman", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CustomTemplatePageOrientation.entries.forEach { option ->
                        FilterChip(
                            selected = orientation == option,
                            onClick = {
                                hasUnsavedEdits = true
                                onOrientationChange(option)
                            },
                            label = { Text(option.label) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("template-orientation-${option.name.lowercase()}"),
                        )
                    }
                }
                Text("Foto per halaman", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Otomatis mengikuti ruang halaman, atau tetapkan batas jumlah foto.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    onClick = { photosPerPageMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("template-photos-per-page"),
                ) { Text(photosPerPage?.let { "$it foto per halaman" } ?: "Otomatis") }
                DropdownMenu(
                    expanded = photosPerPageMenuExpanded,
                    onDismissRequest = { photosPerPageMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Otomatis") },
                        onClick = {
                            photosPerPageMenuExpanded = false
                            hasUnsavedEdits = true
                            onPhotosPerPageChange(null)
                        },
                        modifier = Modifier.testTag("template-photos-per-page-auto"),
                    )
                    (1..MAX_TEMPLATE_PHOTOS_PER_PAGE).forEach { count ->
                        DropdownMenuItem(
                            text = { Text("$count foto per halaman") },
                            onClick = {
                                photosPerPageMenuExpanded = false
                                hasUnsavedEdits = true
                                onPhotosPerPageChange(count)
                            },
                            modifier = Modifier.testTag("template-photos-per-page-$count"),
                        )
                    }
                }
            }
        }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Urutan blok template", style = MaterialTheme.typography.titleSmall)
                    if (blocks.isEmpty()) {
                        Text("Belum ada blok. Tambahkan blok sebelum menyimpan.")
                    } else {
                        blocks.forEachIndexed { index, block ->
                            TextButton(
                                onClick = { selectFromPage(block.id) },
                                modifier = Modifier.fillMaxWidth().testTag("template-order-${block.id}"),
                            ) {
                                Text("${index + 1}. ${block.kind.displayName()}${if (block.id == selectedBlockId) " · dipilih" else ""}")
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(
                onClick = { scope.launch { nameSection.bringIntoView() } },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("template-editor-name-action"),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) { Text("Nama", color = studioAccent()) }
            TextButton(
                onClick = {
                    keyboardController?.hide()
                    if (singlePhotoPair != null) {
                        photoPairBlockId = singlePhotoPair.id
                    } else {
                        scope.launch { photoSection.bringIntoView() }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("template-editor-photo-action"),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) { Text(if (singlePhotoPair == null) "Foto" else "Atur foto", color = studioAccent()) }
            TextButton(
                onClick = {
                    keyboardController?.hide()
                    showPalette = true
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("template-editor-palette-action"),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) { Text("Palet", color = studioAccent()) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    keyboardController?.hide()
                    editorControlsOpen = true
                    addMenuExpanded = false
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .testTag("template-editor-open-controls"),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Tambah Blok") }
            TextButton(
                onClick = {
                    keyboardController?.hide()
                    try {
                        tryFillDocument = compileDraft()
                        tryFillError = null
                    } catch (failure: IllegalArgumentException) {
                        tryFillError = failure.message ?: "Periksa blok template sebelum mencoba isian."
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .testTag("template-editor-try-fill"),
            ) { Text("Coba Isi") }
        }
        tryFillError?.let { message ->
            AlertDialog(
                onDismissRequest = { tryFillError = null },
                title = { Text("Belum bisa mencoba isian") },
                text = {
                    Text(
                        message,
                        modifier = Modifier.verticalScroll(rememberScrollState()).testTag("template-sandbox-error"),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { tryFillError = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Kembali ke draf")
                    }
                },
            )
        }
        Button(
            onClick = {
                keyboardController?.hide()
                reviewError = try {
                    validateTemplateName(name.trim())
                    compileDraft()
                    null
                } catch (failure: TemplateStoreException) {
                    failure.message ?: "Periksa nama template sebelum menyimpan."
                } catch (failure: IllegalArgumentException) {
                    failure.message ?: "Periksa isi blok template sebelum menyimpan."
                }
                showSaveReview = true
            },
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                .heightIn(min = 56.dp).testTag("template-editor-review"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = studioAccent(),
                contentColor = if (studioLight()) Color.White else MaterialTheme.colorScheme.onPrimary,
            ),
        ) { Text(if (isSaving) "Menyimpan…" else "Periksa & simpan") }

    }
    if (showSaveReview) {
        val failure = reviewError
        AlertDialog(
            onDismissRequest = { showSaveReview = false },
            modifier = Modifier.testTag("template-editor-review-dialog"),
            title = { Text(if (failure == null) "Siap disimpan" else "Draf perlu diperbaiki") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (failure != null) {
                        Text(
                            failure,
                            modifier = Modifier.testTag("template-editor-error")
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text(name.trim(), style = MaterialTheme.typography.titleMedium)
                        Text("${orientation.label} · ${blocks.size} blok")
                        Text("Palet: ${documentPalette.label}")
                        Text("Desain tersimpan di Template Saya. Tidak ada laporan atau data contoh yang disimpan.")
                    }
                }
            },
            dismissButton = if (failure == null) {
                {
                    TextButton(
                        onClick = { showSaveReview = false },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-review-cancel"),
                    ) { Text("Lanjut mengedit") }
                }
            } else null,
            confirmButton = {
                if (failure == null) {
                    Button(
                        onClick = {
                            showSaveReview = false
                            onSave()
                        },
                        enabled = !isSaving,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-save"),
                    ) { Text(if (isEditing) "Simpan revisi" else "Simpan template") }
                } else {
                    TextButton(
                        onClick = { showSaveReview = false },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-review-cancel"),
                    ) { Text("Perbaiki draf") }
                }
            },
        )
    }
    tryFillDocument?.let { document ->
        Dialog(
            onDismissRequest = { tryFillDocument = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            TemplateTryFillScreen(
                document = document,
                blocks = blocks,
                logo = logo,
                orientation = orientation,
                photosPerPage = photosPerPage,
                onBack = { tryFillDocument = null },
            )
        }
    }
    if (editorControlsOpen) {
        ModalBottomSheet(
            onDismissRequest = ::closeControls,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            val sheetScroll = rememberScrollState()
            val sheetViewport = remember { mutableStateOf<LayoutCoordinates?>(null) }
            androidx.compose.runtime.LaunchedEffect(focusBlockOnly) { sheetScroll.scrollTo(0) }
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(
                            min = LocalConfiguration.current.screenHeightDp.dp * 0.40f,
                            max = LocalConfiguration.current.screenHeightDp.dp * 0.42f,
                        )
                        .onGloballyPositioned { sheetViewport.value = it }
                        .verticalScroll(sheetScroll)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .testTag("template-editor-controls-sheet"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        when {
                            firstFieldEditor -> "Tambah kolom data"
                            focusBlockOnly -> "Edit blok"
                            else -> "Blok template"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (focusBlockOnly && !firstFieldEditor) {
                            OutlinedButton(
                                onClick = {
                                    keyboardController?.hide()
                                    focusBlockOnly = false
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("template-editor-show-order"),
                            ) { Text("Urutan blok") }
                        } else if (!firstFieldEditor) {
                            OutlinedButton(
                                onClick = { addMenuExpanded = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("template-add-block"),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text("Blok lainnya") }
                        }
                        TextButton(
                            onClick = ::closeControls,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("template-editor-close-controls"),
                        ) { Text(if (firstFieldEditor) "Batal" else "Selesai") }
                        if (firstFieldEditor) {
                            Button(
                                onClick = {
                                    val field = requireNotNull(pendingFirstField)
                                    try {
                                        CustomTemplateDocumentFactory.create(listOf(field))
                                        hasUnsavedEdits = true
                                        onAddBlock(listOf(field))
                                        closeControls()
                                    } catch (failure: IllegalArgumentException) {
                                        firstFieldError = failure.message ?: "Periksa kolom data."
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("template-editor-confirm-first-field"),
                            ) { Text("Tambah kolom") }
                        }
                    }
                    firstFieldError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (!firstFieldEditor && !focusBlockOnly) {
                        CustomBlockTileGrid(
                            options = customBlockPickerOptions.filterNot { option ->
                                option.kind.isPageFurniture() && blocks.any { it.kind == option.kind }
                            },
                            onPick = { option ->
                                if (option.kind == CustomTemplateBlockKind.PHOTO_GRID) {
                                    gridSettingsOpen = true
                                } else {
                                    hasUnsavedEdits = true
                                    onAddBlock(option.build(createBlock(option.kind)))
                                    closeControls()
                                }
                            },
                        )
                    }
                    if (gridSettingsOpen) {
                        Card(
                            modifier = Modifier.fillMaxWidth()
                                .testTag("template-editor-photo-grid-settings"),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Pengaturan Photo Grid", style = MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value = gridLabel,
                                    onValueChange = { gridLabel = it },
                                    label = { Text("Label Nama") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("template-editor-grid-label"),
                                )
                                Text("Jumlah Kolom Foto", style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (1..4).forEach { columns ->
                                        FilterChip(
                                            selected = gridColumns == columns,
                                            onClick = { gridColumns = columns },
                                            label = { Text("$columns") },
                                            modifier = Modifier
                                                .testTag("template-editor-grid-columns-$columns"),
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        "Tampilkan Judul",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Switch(
                                        checked = gridShowTitle,
                                        onCheckedChange = { gridShowTitle = it },
                                        modifier = Modifier
                                            .testTag("template-editor-grid-title-toggle"),
                                    )
                                }
                                Button(
                                    onClick = {
                                        hasUnsavedEdits = true
                                        onAddBlock(
                                            listOf(
                                                createBlock(CustomTemplateBlockKind.PHOTO_GRID).copy(
                                                    fieldLabel = gridLabel.trim(),
                                                    columns = gridColumns,
                                                    showTitle = gridShowTitle,
                                                ),
                                            ),
                                        )
                                        closeControls()
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .testTag("template-editor-add-grid"),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text("Tambahkan grid foto") }
                            }
                        }
                    }
                Column(
                    modifier = Modifier.fillMaxWidth().testTag("template-editor-step-blocks"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            if (focusBlockOnly) {
                Text("Properti elemen", style = MaterialTheme.typography.titleMedium)
            } else if (!firstFieldEditor) {
                TemplateEditorStepHeading(
                    "03", "Urutan blok", "Seret pegangan untuk mengurutkan, atau pilih blok dan gunakan Naik/Turun.",
                )
                TemplateBlockOutline(
                    blocks = blocks,
                    selectedBlockId = selectedBlockId,
                    scrollState = sheetScroll,
                    viewport = sheetViewport,
                    enabled = !isSaving,
                    labelFor = { block ->
                        block.fieldLabel.ifBlank {
                            block.content.substringBefore('\n').ifBlank { block.kind.displayName() }
                        }
                    },
                    onSelect = ::selectFromPage,
                    onMove = ::moveBlockTo,
                )
            }
            val activeBlock = pendingFirstField ?: blocks.firstOrNull { it.id == selectedBlockId } ?: blocks.singleOrNull()
            if (activeBlock != null && (firstFieldEditor || focusBlockOnly || blocks.size == 1)) {
                val block = activeBlock
                val index = if (firstFieldEditor) 0 else blocks.indexOf(block)
                TemplateEditorBlockCard(
                    index = index,
                    block = block,
                    total = if (firstFieldEditor) 1 else blocks.size,
                    logo = logo,
                    categoryOptions = PhotoFlowCategories.options(customPhotoCategories),
                    selected = firstFieldEditor || block.id == selectedBlockId,
                    onSelect = { selectedBlockId = block.id },
                    onUpdate = { updated ->
                        if (firstFieldEditor) {
                            pendingFirstField = updated
                            firstFieldError = null
                        } else {
                            hasUnsavedEdits = true
                            selectedBlockId = updated.id
                            onUpdateBlock(updated)
                        }
                    },
                    onMove = { id, direction ->
                        hasUnsavedEdits = true
                        selectedBlockId = id
                        onMoveBlock(id, direction)
                    },
                    onRemove = { id ->
                        if (firstFieldEditor) {
                            closeControls()
                            return@TemplateEditorBlockCard
                        }
                        hasUnsavedEdits = true
                        if (selectedBlockId == id) selectedBlockId = blocks.firstOrNull { it.id != id }?.id
                        onRemoveBlock(id)
                        focusBlockOnly = false
                    },
                    onDuplicate = if (firstFieldEditor || block.kind.isPageFurniture()) null else {
                        {
                            hasUnsavedEdits = true
                            onDuplicateBlock(block.id)
                        }
                    },
                    onChooseLogo = {
                        hasUnsavedEdits = true
                        onChooseLogo()
                    },
                    onOpenCanvas = { canvasEditorBlockId = it },
                    onOpenPhotoPair = { photoPairBlockId = it },
                )
            }
            if (addMenuExpanded) {
                AlertDialog(
                    onDismissRequest = { addMenuExpanded = false },
                    title = { Text("Pilih blok dasar") },
                    text = {
                        Column(
                            modifier = Modifier.heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Pilih blok yang ingin ditambahkan.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            listOf(
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.HEADER,
                                    "Header / Judul",
                                    "Identitas laporan dan judul bagian.",
                                    "H",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.LOGO,
                                    "Logo",
                                    "Tambahkan logo perusahaan.",
                                    "L",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.TEXT,
                                    "Teks / Judul",
                                    "Judul, paragraf, dan keterangan",
                                    "T",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.FIELD,
                                    "Field isian",
                                    "Tanggal, lokasi, nama petugas, dan nilai lainnya",
                                    "F",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.CUSTOM_FIELD,
                                    "Kolom data",
                                    "Buat kolom isian baru untuk laporan.",
                                    "+",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.PHOTO_LIST,
                                    "Daftar foto",
                                    "Foto berulang dengan caption.",
                                    "P",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.PHOTO_GRID,
                                    "Grid foto",
                                    "Foto tersusun dalam beberapa kolom.",
                                    "G",
                                ),
                                repeatableTableOption,
                                noteBlockOption,
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.SIGNATURE,
                                    "Tanda tangan",
                                    "Area tanda tangan petugas atau penerima.",
                                    "S",
                                ),
                                CustomBlockPickerOption(
                                    CustomTemplateBlockKind.COMPANY_FOOTER,
                                    "Footer perusahaan",
                                    "Informasi tambahan di bagian bawah.",
                                    "F",
                                ),
                            ).filterNot { option ->
                                option.kind.isPageFurniture() && blocks.any { it.kind == option.kind }
                            }.forEach { option ->
                                Card(
                                    onClick = {
                                        addMenuExpanded = false
                                        hasUnsavedEdits = true
                                        onAddBlock(option.build(createBlock(option.kind)))
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp)
                                        .testTag("add-template-block-${option.kind.name.lowercase()}"),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            option.glyph,
                                            modifier = Modifier.background(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                RoundedCornerShape(12.dp),
                                            ).padding(horizontal = 14.dp, vertical = 10.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(option.label, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                option.description,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                        Text("›", color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = { addMenuExpanded = false },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Batal") }
                    },
                )
            }
        }
                }
            }
        }
    }

    if (showPageManager) {
        TemplateEditorPagesDialog(
            pages = manualPages,
            onAdd = {
                showPageManager = false
                newCanvas = createBlock(CustomTemplateBlockKind.CANVAS).copy(canvasElements = emptyList())
            },
            onShow = { id ->
                showPageManager = false
                manualPageRequest.value = id
            },
            onEdit = { id ->
                showPageManager = false
                canvasEditorBlockId = id
                manualPageRequest.value = id
            },
            onMove = ::moveBlockTo,
            onDelete = { id ->
                hasUnsavedEdits = true
                if (selectedBlockId == id) selectedBlockId = null
                if (manualPageRequest.value == id) manualPageRequest.value = null
                onRemoveBlock(id)
            },
            onClose = { showPageManager = false },
        )
    }

    newCanvas?.let { canvas ->
        CanvasEditorDialog(
            pageWidthPoints = orientation.pageWidthPoints,
            pageHeightPoints = orientation.pageHeightPoints,
            initial = canvas.canvasElements,
            onDismiss = { newCanvas = null },
            onApply = { elements ->
                newCanvas = null
                if (elements.isNotEmpty()) {
                    hasUnsavedEdits = true
                    manualPageRequest.value = canvas.id
                    onAddBlock(listOf(canvas.copy(canvasElements = elements)))
                }
            },
        )
    }

    canvasEditorBlockId?.let { blockId ->
        blocks.firstOrNull { it.id == blockId }?.let { canvasBlock ->
            val canvasSnapshot = remember(blockId) { canvasBlock.canvasElements }
            CanvasEditorDialog(
                pageWidthPoints = orientation.pageWidthPoints,
                pageHeightPoints = orientation.pageHeightPoints,
                initial = canvasSnapshot,
                onDismiss = {
                    canvasEditorBlockId = null
                    onUpdateBlock(canvasBlock.copy(canvasElements = canvasSnapshot))
                },
                onApply = { elements ->
                    canvasEditorBlockId = null
                    if (elements != canvasSnapshot) {
                        hasUnsavedEdits = true
                        onUpdateBlock(canvasBlock.copy(canvasElements = elements))
                    }
                },
                onDraftChanged = { elements ->
                    if (elements != canvasBlock.canvasElements) {
                        hasUnsavedEdits = true
                        onUpdateBlock(canvasBlock.copy(canvasElements = elements))
                    }
                },
            )
        }
    }
    if (showPalette) {
        AlertDialog(
            onDismissRequest = { showPalette = false },
            modifier = Modifier.testTag("template-editor-palette-dialog"),
            title = { Text("Palet dokumen") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Ubah warna dokumen tanpa mengubah nama atau isi laporan.")
                    DocumentPalette.entries.forEach { palette ->
                        FilterChip(
                            selected = palette == documentPalette,
                            onClick = {
                                if (palette != documentPalette) {
                                    hasUnsavedEdits = true
                                    onDocumentPaletteChange(palette)
                                }
                                showPalette = false
                            },
                            label = { Text(palette.label) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("template-document-palette-${palette.name.lowercase()}"),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPalette = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Tutup") }
            },
        )
    }
    photoPairBlockId?.let { blockId ->
        blocks.firstOrNull { it.id == blockId && it.kind == CustomTemplateBlockKind.PHOTO_PAIR }?.let { block ->
            TemplatePhotoPairSettingsDialog(
                block = block,
                onDismiss = { photoPairBlockId = null },
                onApply = { updated ->
                    photoPairBlockId = null
                    if (updated != block) {
                        hasUnsavedEdits = true
                        onUpdateBlock(updated)
                    }
                },
            )
        }
    }
    if (limitReached) {
        AlertDialog(
            onDismissRequest = onDismissLimit,
            title = { Text("Tiga template kustom tersimpan") },
            text = {
                Text("Template keempat tidak disimpan. Kelola template yang ada untuk mengosongkan satu slot; tidak ada template yang dihapus otomatis.")
            },
            confirmButton = {
                TextButton(onClick = onManageTemplates, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Kelola template")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissLimit, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Batal")
                }
            },
        )
    }
    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("Keluar dari editor?") },
            text = { Text("Simpan draf lokal untuk melanjutkan nanti, atau buang perubahan ini.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirmation = false
                        onBack()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-discard-confirm"),
                ) { Text("Buang draf") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardConfirmation = false },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-discard-cancel"),
                ) { Text("Lanjut mengedit") }
                if (onSaveDraft != null) {
                    TextButton(
                        onClick = { showDiscardConfirmation = false; onSaveDraft() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-save-draft"),
                    ) { Text("Simpan draf") }
                }
            },
        )
    }
}

@Composable
private fun TemplateEditorStepHeading(
    number: String,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            number,
            modifier = Modifier.background(
                MaterialTheme.colorScheme.primaryContainer,
                RoundedCornerShape(10.dp),
            ).padding(horizontal = 11.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TemplateEditorBlockCard(
    index: Int,
    block: CustomTemplateBlock,
    total: Int,
    logo: TemplateImage?,
    categoryOptions: List<TemplatePhotoCategory>,
    selected: Boolean,
    onSelect: () -> Unit,
    onUpdate: (CustomTemplateBlock) -> Unit,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onDuplicate: (() -> Unit)?,
    onChooseLogo: () -> Unit,
    onOpenCanvas: (String) -> Unit,
    onOpenPhotoPair: (String) -> Unit,
) {
    var fieldMenuExpanded by remember(block.id) { mutableStateOf(false) }
    var columnsMenuExpanded by remember(block.id) { mutableStateOf(false) }
    var customFieldTypeMenuExpanded by remember(block.id) { mutableStateOf(false) }
    var photoCategoryMenuExpanded by remember(block.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag(if (selected) "template-block-selected-${block.id}" else "template-block-${block.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val blockName = when {
                block.heroGallery -> "Galeri foto utama"
                block.tableRows.isNotEmpty() -> "Tabel"
                else -> block.kind.displayName()
            }
            Text("${index + 1}. $blockName", style = MaterialTheme.typography.titleSmall)
            Text(
                if (selected) "Dipilih · properti blok aktif" else "Ketuk untuk memilih blok",
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            when (block.kind) {
                CustomTemplateBlockKind.PHOTO_PAIR -> {
                    Text(
                        block.photoPairSummary(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        onClick = { onOpenPhotoPair(block.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("template-block-photo-pair-settings-${block.id}"),
                    ) { Text("Atur foto") }
                }
                CustomTemplateBlockKind.CANVAS -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${block.canvasElements.size} elemen · posisi bebas, menempel grid 8 pt",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        onClick = { onOpenCanvas(block.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("open-canvas-${block.id}"),
                    ) { Text("Buka kanvas") }
                }
                CustomTemplateBlockKind.HEADER -> {
                    OutlinedTextField(
                        value = block.content,
                        onValueChange = { onUpdate(block.copy(content = it)) },
                        label = { Text("Teks judul") },
                        modifier = Modifier.fillMaxWidth().testTag("template-block-content-${block.id}"),
                    )
                    Text("Jenjang judul", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.fotolapor.poc.docx.PageHeadingRole.entries.forEach { role ->
                            val label = when (role) {
                                com.fotolapor.poc.docx.PageHeadingRole.TITLE -> "Utama"
                                com.fotolapor.poc.docx.PageHeadingRole.SECTION -> "Bagian"
                                com.fotolapor.poc.docx.PageHeadingRole.PLAIN -> "Teks biasa"
                            }
                            FilterChip(
                                selected = block.headingRole == role,
                                onClick = { onUpdate(block.copy(headingRole = role)) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                CustomTemplateBlockKind.TEXT,
                CustomTemplateBlockKind.SIGNATURE,
                -> OutlinedTextField(
                    value = block.content,
                    onValueChange = { onUpdate(block.copy(content = it)) },
                    label = { Text(block.kind.inputLabel()) },
                    modifier = Modifier.fillMaxWidth().testTag("template-block-content-${block.id}"),
                )
                CustomTemplateBlockKind.COMPANY_FOOTER -> {
                    OutlinedTextField(
                        value = block.content,
                        onValueChange = { onUpdate(block.copy(content = it)) },
                        label = { Text("Nama perusahaan, alamat atau kontak") },
                        supportingText = { Text("Maks. 4 baris · ditampilkan di setiap halaman") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("template-block-content-${block.id}"),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tampilkan nomor halaman", modifier = Modifier.weight(1f))
                        Switch(
                            checked = block.footerShowPageNumbers,
                            onCheckedChange = { onUpdate(block.copy(footerShowPageNumbers = it)) },
                            modifier = Modifier.testTag("template-footer-page-numbers"),
                        )
                    }
                }
                CustomTemplateBlockKind.FIELD,
                CustomTemplateBlockKind.TABLE,
                -> if (block.tableRows.isNotEmpty()) {
                    CatalogTableControls(block, onUpdate)
                } else {
                    OutlinedTextField(
                        value = block.fieldLabel,
                        onValueChange = { onUpdate(block.copy(fieldLabel = it)) },
                        label = { Text(if (block.kind == CustomTemplateBlockKind.TABLE) "Label kolom" else "Label field") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag(
                            if (block.kind == CustomTemplateBlockKind.TABLE) {
                                "template-table-label-${block.id}"
                            } else {
                                "template-field-label-${block.id}"
                            },
                        ),
                    )
                    Column {
                        Text("Data: ${block.fieldName}")
                        OutlinedButton(
                            onClick = { fieldMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("template-field-source-${block.id}"),
                        ) { Text("Pilih data") }
                        DropdownMenu(
                            expanded = fieldMenuExpanded,
                            onDismissRequest = { fieldMenuExpanded = false },
                        ) {
                            listOf("JUDUL", "TANGGAL", "PETUGAS", "LOKASI", "CATATAN").forEach { field ->
                                DropdownMenuItem(
                                    text = { Text(fieldLabel(field)) },
                                    modifier = Modifier.testTag("template-field-source-${block.id}-$field"),
                                    onClick = {
                                        fieldMenuExpanded = false
                                        onUpdate(block.copy(fieldName = field))
                                    },
                                )
                            }
                        }
                    }
                }
                CustomTemplateBlockKind.CUSTOM_FIELD -> {
                    OutlinedTextField(
                        value = block.fieldLabel,
                        onValueChange = { onUpdate(block.copy(fieldLabel = it)) },
                        label = { Text("Nama informasi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom-field-label-${block.id}"),
                    )
                    Text("Jenis: ${block.fieldType.labelForUi()}")
                    OutlinedButton(
                        onClick = { customFieldTypeMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Ubah jenis jawaban") }
                    DropdownMenu(
                        expanded = customFieldTypeMenuExpanded,
                        onDismissRequest = { customFieldTypeMenuExpanded = false },
                    ) {
                        listOf(
                            com.fotolapor.poc.docx.ReportFieldType.SHORT_TEXT,
                            com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT,
                            com.fotolapor.poc.docx.ReportFieldType.NUMBER,
                            com.fotolapor.poc.docx.ReportFieldType.DATE,
                            com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE,
                            com.fotolapor.poc.docx.ReportFieldType.MULTIPLE_CHOICE,
                            com.fotolapor.poc.docx.ReportFieldType.CHECKLIST,
                            com.fotolapor.poc.docx.ReportFieldType.BOOLEAN,
                            com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW,
                        ).forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.labelForUi()) },
                                onClick = {
                                    customFieldTypeMenuExpanded = false
                                    onUpdate(
                                        block.copy(
                                            fieldType = type,
                                            fieldOptions = if (
                                                type == com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE ||
                                                type == com.fotolapor.poc.docx.ReportFieldType.MULTIPLE_CHOICE ||
                                                type == com.fotolapor.poc.docx.ReportFieldType.CHECKLIST ||
                                                type == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW
                                            ) block.fieldOptions else emptyList(),
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    if (block.fieldType == ReportFieldType.LONG_TEXT) {
                        val note = block.noteAppearance ?: com.fotolapor.poc.docx.TemplateNoteAppearance()
                        Text("Tampilan catatan", style = MaterialTheme.typography.titleSmall)
                        QuickBuilderToggle("Garis tepi catatan", note.showBorder) {
                            onUpdate(block.copy(noteAppearance = note.copy(showBorder = it)))
                        }
                        QuickBuilderToggle("Latar belakang catatan", note.showBackground) {
                            onUpdate(block.copy(noteAppearance = note.copy(showBackground = it)))
                        }
                    }
                    if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.CHECKLIST) {
                        ChecklistResponseModePicker(block.checklistResponseMode, "custom-checklist-mode-${block.id}") {
                            onUpdate(block.copy(checklistResponseMode = it))
                        }
                    }
                    if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE ||
                        block.fieldType == com.fotolapor.poc.docx.ReportFieldType.MULTIPLE_CHOICE ||
                        block.fieldType == com.fotolapor.poc.docx.ReportFieldType.CHECKLIST ||
                        block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW
                    ) {
                        Text(
                            if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW) {
                                "Kolom tabel"
                            } else if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.CHECKLIST) {
                                "Item pemeriksaan"
                            } else {
                                "Pilihan jawaban"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                        block.fieldOptions.forEachIndexed { index, option ->
                            OutlinedTextField(
                                value = option.label,
                                onValueChange = { label ->
                                    onUpdate(
                                        block.copy(
                                            fieldOptions = block.fieldOptions.map { current ->
                                                if (current.id == option.id) current.copy(label = label) else current
                                            },
                                        ),
                                    )
                                },
                                label = {
                                    Text(
                                        if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW) {
                                            "Kolom ${index + 1}"
                                        } else {
                                            "Pilihan ${index + 1}"
                                        },
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("custom-field-option-${block.id}-$index"),
                            )
                            if (block.fieldType == ReportFieldType.REPEATABLE_ROW) {
                                val table = block.tableSettings ?: com.fotolapor.poc.docx.RepeatableTableSettings()
                                val types = com.fotolapor.poc.docx.TableColumnType.entries
                                val labels = listOf("Teks", "Angka", "Tanggal", "Ya/Tidak")
                                val selected = table.columnTypes[option.id] ?: types.first()
                                var expanded by remember(option.id) { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { expanded = true }) {
                                        Text("Tipe kolom ${index + 1}: ${labels[selected.ordinal]}")
                                    }
                                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                        types.forEach { type ->
                                            DropdownMenuItem(
                                                text = { Text(labels[type.ordinal]) },
                                                onClick = {
                                                    expanded = false
                                                    onUpdate(block.copy(tableSettings = table.copy(
                                                        columnTypes = table.columnTypes + (option.id to type),
                                                    )))
                                                },
                                            )
                                        }
                                    }
                                }
                                if (selected == com.fotolapor.poc.docx.TableColumnType.DATE) {
                                    Text("Format isian: YYYY-MM-DD", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Normal", "Lebar", "Paling lebar").forEachIndexed { slot, label ->
                                        val weight = slot + 1
                                        FilterChip(
                                            selected = (table.columnWeights[option.id] ?: 1) == weight,
                                            onClick = {
                                                val widths = if (weight == 1) table.columnWeights - option.id
                                                else table.columnWeights + (option.id to weight)
                                                onUpdate(block.copy(tableSettings = table.copy(columnWeights = widths)))
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("table-column-width-$index-$weight"),
                                        )
                                    }
                                }
                                Text("Perataan teks kolom ${index + 1}", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    com.fotolapor.poc.docx.TableColumnAlignment.entries.forEach { alignment ->
                                        val default = com.fotolapor.poc.docx.TableColumnAlignment.LEFT
                                        FilterChip(
                                            selected = (table.columnAlignments[option.id] ?: default) == alignment,
                                            onClick = {
                                                val alignments = if (alignment == default) table.columnAlignments - option.id
                                                else table.columnAlignments + (option.id to alignment)
                                                onUpdate(block.copy(tableSettings = table.copy(columnAlignments = alignments)))
                                            },
                                            label = { Text(alignment.label) },
                                            modifier = Modifier.testTag("table-column-align-$index-${alignment.name}"),
                                        )
                                    }
                                }
                            }
                            if (block.fieldOptions.size > 1) {
                                Row {
                                    listOf(-1 to "Naik", 1 to "Turun").forEach { (delta, label) ->
                                        TextButton(
                                            enabled = index + delta in block.fieldOptions.indices,
                                            onClick = {
                                                val reordered = block.fieldOptions.toMutableList()
                                                reordered.add(index + delta, reordered.removeAt(index))
                                                onUpdate(block.copy(fieldOptions = reordered))
                                            },
                                        ) { Text(label) }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    val table = block.tableSettings
                                    onUpdate(block.copy(
                                        fieldOptions = block.fieldOptions.filterNot { it.id == option.id },
                                        tableSettings = table?.copy(
                                            columnTypes = table.columnTypes - option.id,
                                            columnWeights = table.columnWeights - option.id,
                                            columnAlignments = table.columnAlignments - option.id,
                                            sampleRows = table.sampleRows?.map { it - option.id },
                                        ),
                                    ))
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("custom-field-remove-option-${block.id}-${option.id}"),
                            ) { Text("Hapus ${if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW) "kolom" else "pilihan"} ${index + 1}") }
                        }
                        OutlinedButton(
                            onClick = {
                                onUpdate(
                                    block.copy(
                                        fieldOptions = block.fieldOptions + com.fotolapor.poc.docx.TemplateFieldOption(
                                            id = java.util.UUID.randomUUID().toString(),
                                            label = "",
                                        ),
                                    ),
                                )
                            },
                            enabled = block.fieldOptions.size < 8,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("custom-field-add-option-${block.id}"),
                        ) {
                            Text(
                                if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW) {
                                    "Tambah kolom"
                                } else {
                                    "Tambah pilihan"
                                },
                            )
                        }
                    }
                    if (block.fieldType == com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE ||
                        block.fieldType == com.fotolapor.poc.docx.ReportFieldType.CHECKLIST ||
                        block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW
                    ) {
                        Text(
                            when {
                                block.fieldOptions.isEmpty() -> "Tambahkan kolom atau pilihan sebelum menyimpan."
                                block.fieldType == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW ->
                                    "Gunakan 2–8 kolom. ID kolom tetap saat label diganti."
                                else -> "ID pilihan tetap terjaga saat label diubah."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (block.fieldType == ReportFieldType.REPEATABLE_ROW) {
                        val table = block.tableSettings ?: com.fotolapor.poc.docx.RepeatableTableSettings()
                        QuickBuilderToggle("Header tabel", table.showHeader) {
                            onUpdate(block.copy(tableSettings = table.copy(showHeader = it)))
                        }
                        QuickBuilderToggle("Garis tabel", table.showBorders) {
                            onUpdate(block.copy(tableSettings = table.copy(showBorders = it)))
                        }
                        if (table.showHeader) QuickBuilderToggle("Ulangi header di halaman berikutnya", table.repeatHeader) {
                            onUpdate(block.copy(tableSettings = table.copy(repeatHeader = it)))
                        }
                        RepeatableTableAppearance(block, table) { onUpdate(block.copy(tableSettings = it)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Wajib diisi", modifier = Modifier.weight(1f))
                        Switch(
                            checked = block.fieldRequired,
                            onCheckedChange = { onUpdate(block.copy(fieldRequired = it)) },
                            modifier = Modifier.testTag("custom-field-required-${block.id}"),
                        )
                    }
                }
                CustomTemplateBlockKind.PHOTO_GRID,
                CustomTemplateBlockKind.PHOTO_TIMELINE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = block.fieldLabel,
                            onValueChange = { onUpdate(block.copy(fieldLabel = it)) },
                            label = { Text("Label Nama") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("Jumlah Kolom Foto")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..4).forEach { columns ->
                                FilterChip(
                                    selected = block.columns == columns,
                                    onClick = { onUpdate(block.copy(columns = columns)) },
                                    label = { Text("$columns") },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "Tampilkan Judul",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Switch(
                                checked = block.showTitle,
                                onCheckedChange = { onUpdate(block.copy(showTitle = it)) },
                            )
                        }
                        if (block.heroGallery) {
                            Text(
                                if (block.threePhotoGallery) "Foto utama ditampilkan saat ada tiga foto."
                                else "Foto pertama menjadi foto utama.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else if (block.kind == CustomTemplateBlockKind.PHOTO_GRID) {
                            val style = block.photoGridStyle ?: com.fotolapor.poc.docx.PhotoGridStyle()
                            PhotoGridAppearance(style) { onUpdate(block.copy(photoGridStyle = it)) }
                        }
                        PhotoCategoryEditor(
                            block = block,
                            expanded = photoCategoryMenuExpanded,
                            categoryOptions = categoryOptions,
                            onExpandedChange = { photoCategoryMenuExpanded = it },
                            onUpdate = onUpdate,
                        )
                    }
                }
                CustomTemplateBlockKind.NOTES -> OutlinedTextField(
                    value = block.fieldLabel,
                    onValueChange = { onUpdate(block.copy(fieldLabel = it)) },
                    label = { Text("Label catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CustomTemplateBlockKind.LOGO -> {
                    Text(if (logo == null) "Logo belum dipilih." else "Logo tersimpan di template lokal (${logo.bytes.size} byte).")
                    OutlinedButton(
                        onClick = onChooseLogo,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("choose-template-logo"),
                    ) { Text("Pilih logo PNG/JPEG") }
                    val settings = block.logoSettings ?: TemplateLogoSettings()
                    Text("Ukuran logo", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (size in TemplateLogoSize.entries) {
                            FilterChip(
                                selected = settings.size == size,
                                onClick = {
                                    if (settings.size != size) onUpdate(block.copy(logoSettings = settings.copy(size = size)))
                                },
                                label = {
                                    Text(when (size) {
                                        TemplateLogoSize.SMALL -> "Kecil"
                                        TemplateLogoSize.MEDIUM -> "Sedang"
                                        TemplateLogoSize.LARGE -> "Besar"
                                    })
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("template-logo-size-${size.name.lowercase()}"),
                            )
                        }
                    }
                    Text("Posisi logo", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (alignment in TemplateLogoAlignment.entries) {
                            FilterChip(
                                selected = settings.alignment == alignment,
                                onClick = {
                                    if (settings.alignment != alignment) {
                                        onUpdate(block.copy(logoSettings = settings.copy(alignment = alignment)))
                                    }
                                },
                                label = {
                                    Text(when (alignment) {
                                        TemplateLogoAlignment.LEFT -> "Kiri"
                                        TemplateLogoAlignment.CENTER -> "Tengah"
                                        TemplateLogoAlignment.RIGHT -> "Kanan"
                                    })
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("template-logo-align-${alignment.name.lowercase()}"),
                            )
                        }
                    }
                }
                CustomTemplateBlockKind.PHOTO_LIST -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Foto ditambahkan berurutan dari laporan.")
                    PhotoCategoryEditor(
                        block = block,
                        expanded = photoCategoryMenuExpanded,
                        categoryOptions = categoryOptions,
                        onExpandedChange = { photoCategoryMenuExpanded = it },
                        onUpdate = onUpdate,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onMove(block.id, -1) },
                    enabled = !block.kind.isPageFurniture() && index > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = "Pindahkan ${block.kind.displayName()} ke atas"
                            role = Role.Button
                        },
                ) { Text("Naik") }
                OutlinedButton(
                    onClick = { onMove(block.id, 1) },
                    enabled = !block.kind.isPageFurniture() && index < total - 1,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = "Pindahkan ${block.kind.displayName()} ke bawah"
                            role = Role.Button
                        },
                ) { Text("Turun") }
                TextButton(
                    onClick = { onRemove(block.id) },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .semantics {
                            contentDescription = "Hapus blok ${block.kind.displayName()}"
                            role = Role.Button
                        },
                ) { Text("Hapus") }
            }
            if (onDuplicate != null) {
                TextButton(
                    onClick = onDuplicate,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
                        .testTag("template-block-duplicate-${block.id}"),
                ) { Text("Duplikasi blok") }
            }
        }
    }
}

@Composable
private fun CatalogTableControls(block: CustomTemplateBlock, onUpdate: (CustomTemplateBlock) -> Unit) {
    var selectedRow by rememberSaveable(block.id) { mutableStateOf(0) }
    val rowIndex = selectedRow.coerceIn(block.tableRows.indices)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = { selectedRow = rowIndex - 1 }, enabled = rowIndex > 0) { Text("Sebelumnya") }
        Text("${rowIndex + 1}/${block.tableRows.size}", modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        TextButton(onClick = { selectedRow = rowIndex + 1 }, enabled = rowIndex < block.tableRows.lastIndex) {
            Text("Berikutnya")
        }
    }
    val row = block.tableRows[rowIndex]
    row.forEachIndexed { columnIndex, cell ->
        val field = block.tableFields.firstOrNull { cell == "{{FIELD:${it.fieldId}}}" }
        if (field == null) {
            OutlinedTextField(
                value = cell,
                onValueChange = { text ->
                    val updatedRow = row.toMutableList().apply { set(columnIndex, text) }
                    onUpdate(block.copy(tableRows = block.tableRows.toMutableList().apply { set(rowIndex, updatedRow) }))
                },
                label = { Text("Kolom ${columnIndex + 1}") },
                modifier = Modifier.fillMaxWidth().testTag("catalog-table-cell-${block.id}-$rowIndex-$columnIndex"),
            )
        } else {
            fun updateField(updated: com.fotolapor.poc.docx.TemplateFieldDefinition) {
                onUpdate(block.copy(tableFields = block.tableFields.map { if (it.fieldId == field.fieldId) updated else it }))
            }
            OutlinedTextField(
                value = field.label,
                onValueChange = { updateField(field.copy(label = it)) },
                label = { Text("Nama informasi · ${field.type.labelForUi()}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("catalog-table-field-${field.fieldId}"),
            )
            field.options.forEachIndexed { index, option ->
                OutlinedTextField(
                    value = option.label,
                    onValueChange = { label ->
                        updateField(field.copy(options = field.options.toMutableList().apply {
                            set(index, option.copy(label = label))
                        }))
                    },
                    label = { Text("Pilihan ${index + 1}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            QuickBuilderToggle("Wajib diisi", field.required) { updateField(field.copy(required = it)) }
        }
    }
}

@Composable
private fun RepeatableTableAppearance(
    block: CustomTemplateBlock,
    table: com.fotolapor.poc.docx.RepeatableTableSettings,
    onChange: (com.fotolapor.poc.docx.RepeatableTableSettings) -> Unit,
) {
    if (table.showHeader) {
        val colors = listOf(
            "Tema" to null,
            "Hijau" to 0xFFDCEFE3.toInt(),
            "Biru" to 0xFFE1EDFA.toInt(),
            "Kuning" to 0xFFF8EDC8.toInt(),
            "Abu-abu" to 0xFFEBEDF0.toInt(),
        )
        var expanded by remember(block.id) { mutableStateOf(false) }
        val current = colors.firstOrNull { it.second == table.headerFillColor }?.first ?: "Kustom"
        Box {
            TextButton(
                onClick = { expanded = true },
                modifier = Modifier.testTag("table-header-color-${block.id}"),
            ) { Text("Warna header: $current") }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                colors.forEach { (label, color) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            expanded = false
                            onChange(table.copy(headerFillColor = color))
                        },
                    )
                }
            }
        }
    }
    Text("Tinggi minimum baris: ${table.minimumRowHeightPoints} pt")
    androidx.compose.material3.Slider(
        value = table.minimumRowHeightPoints.toFloat(),
        onValueChange = { onChange(table.copy(minimumRowHeightPoints = it.toInt())) },
        valueRange = com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS.toFloat()..
            com.fotolapor.poc.docx.MAX_TABLE_ROW_HEIGHT_POINTS.toFloat(),
        steps = 16,
        modifier = Modifier.testTag("table-minimum-row-height-${block.id}"),
    )
    QuickBuilderToggle("Izinkan tambah baris di laporan", table.allowReportAddRows) {
        onChange(table.copy(allowReportAddRows = it))
    }

    var editSamples by rememberSaveable(block.id) { mutableStateOf(false) }
    TextButton(
        onClick = { editSamples = !editSamples },
        modifier = Modifier.testTag("table-edit-samples-${block.id}"),
    ) { Text(if (editSamples) "Tutup baris contoh" else "Edit baris contoh") }
    if (!editSamples) return
    Text("Baris contoh hanya tampil di pratinjau dan Coba Isi.", style = MaterialTheme.typography.bodySmall)
    val options = block.fieldOptions
    if (options.size !in 2..8) return
    val rows = table.sampleRows ?: listOf(
        options.map { it.id }.zip(
            com.fotolapor.poc.docx.TemplateFieldDefinition(
                block.id, ReportFieldType.REPEATABLE_ROW, block.fieldLabel, options = options, table = table,
            ).sampleTableRow(),
        ).toMap(),
    )
    rows.forEachIndexed { index, row ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Contoh ${index + 1}", modifier = Modifier.weight(1f))
            TextButton(
                onClick = { onChange(table.copy(sampleRows = rows.filterIndexed { i, _ -> i != index })) },
                modifier = Modifier.testTag("table-remove-sample-$index"),
            ) { Text("Hapus") }
        }
        options.forEachIndexed { column, option ->
            OutlinedTextField(
                value = row[option.id].orEmpty(),
                onValueChange = { value ->
                    if (value.length <= com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_CELL_CHARACTERS) {
                        val updated = rows.toMutableList()
                        updated[index] = row + (option.id to value)
                        onChange(table.copy(sampleRows = updated))
                    }
                },
                label = { Text(option.label.ifBlank { "Kolom ${column + 1}" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("table-sample-$index-$column"),
            )
        }
    }
    OutlinedButton(
        onClick = { onChange(table.copy(sampleRows = rows + listOf(emptyMap()))) },
        enabled = rows.size < com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_ROWS,
        modifier = Modifier.testTag("table-add-sample-${block.id}"),
    ) { Text("Tambah baris contoh") }
    if (table.sampleRows != null) TextButton(onClick = { onChange(table.copy(sampleRows = null)) }) {
        Text("Pulihkan contoh bawaan")
    }
}

@Composable
private fun PhotoGridAppearance(
    style: com.fotolapor.poc.docx.PhotoGridStyle,
    onChange: (com.fotolapor.poc.docx.PhotoGridStyle) -> Unit,
) {
    Text("Rasio bingkai", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        com.fotolapor.poc.docx.PhotoGridAspectRatio.entries.forEach { ratio ->
            val label = when (ratio) {
                com.fotolapor.poc.docx.PhotoGridAspectRatio.LANDSCAPE -> "4:3"
                com.fotolapor.poc.docx.PhotoGridAspectRatio.SQUARE -> "1:1"
                com.fotolapor.poc.docx.PhotoGridAspectRatio.PORTRAIT -> "3:4"
                com.fotolapor.poc.docx.PhotoGridAspectRatio.WIDE -> "16:9"
            }
            FilterChip(style.aspectRatio == ratio, { onChange(style.copy(aspectRatio = ratio)) }, { Text(label) })
        }
    }
    Text("Ukuran bingkai", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        com.fotolapor.poc.docx.PhotoGridSize.entries.forEach { size ->
            val label = when (size) {
                com.fotolapor.poc.docx.PhotoGridSize.COMPACT -> "Kecil"
                com.fotolapor.poc.docx.PhotoGridSize.STANDARD -> "Sedang"
                com.fotolapor.poc.docx.PhotoGridSize.LARGE -> "Besar"
            }
            FilterChip(style.size == size, { onChange(style.copy(size = size)) }, { Text(label) })
        }
    }
    Text("Jarak: ${style.gapPoints} pt", style = MaterialTheme.typography.titleSmall)
    androidx.compose.material3.Slider(
        value = style.gapPoints.toFloat(),
        onValueChange = { onChange(style.copy(gapPoints = it.toInt())) },
        valueRange = 0f..24f,
        steps = 23,
    )
    @Composable
    fun Toggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked, onCheckedChange)
        }
    }
    Toggle("Keterangan di bawah foto", style.showCaption) { onChange(style.copy(showCaption = it)) }
    Toggle("Nomor foto", style.showNumber) { onChange(style.copy(showNumber = it)) }
    Toggle("Garis bingkai", style.showBorder) { onChange(style.copy(showBorder = it)) }
}

private fun CustomTemplateBlock.photoPairSummary(): String {
    if (!pairStudioRules) return "Aturan lama · boleh kosong"
    val count = if (pairRepeat) "Kelompok berulang" else "Satu pasangan"
    val rule = if (pairRequired) "Wajib lengkap" else "Boleh kosong"
    return "$count · $rule"
}

@Composable
private fun TemplatePhotoPairSettingsDialog(
    block: CustomTemplateBlock,
    onDismiss: () -> Unit,
    onApply: (CustomTemplateBlock) -> Unit,
) {
    var repeat by rememberSaveable(block.id) { mutableStateOf(block.pairRepeat) }
    var required by rememberSaveable(block.id) { mutableStateOf(block.pairRequired) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("template-photo-pair-dialog-${block.id}"),
        title = { Text("Atur foto") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("01 / Jumlah foto", style = MaterialTheme.typography.titleSmall)
                FilterChip(
                    selected = !repeat,
                    onClick = { repeat = false },
                    label = { Text("Satu pasangan") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("template-photo-pair-single-${block.id}"),
                )
                FilterChip(
                    selected = repeat,
                    onClick = { repeat = true },
                    label = { Text("Kelompok berulang") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("template-photo-pair-repeat-${block.id}"),
                )
                Text(
                    if (repeat) "Tampilkan semua foto dari masing-masing kelompok; jumlahnya boleh berbeda."
                    else "Tampilkan satu foto dari setiap kelompok. Jika ada beberapa pilihan, tautkan satu pasangan di laporan.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "02 / Sumber tetap",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text("Kiri — Kelompok Sebelum")
                Text("Kanan — Kelompok Sesudah")
                Text(
                    "03 / Jika kelompok kosong",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                FilterChip(
                    selected = !required,
                    onClick = { required = false },
                    label = { Text("Boleh kosong") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("template-photo-pair-optional-${block.id}"),
                )
                FilterChip(
                    selected = required,
                    onClick = { required = true },
                    label = { Text("Wajib lengkap") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("template-photo-pair-required-${block.id}"),
                )
                Text(
                    if (required) "Kedua kelompok harus berisi foto sebelum laporan bisa diekspor."
                    else "Sisi tanpa foto ditampilkan sebagai “Belum tersedia”.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(block.copy(pairRepeat = repeat, pairRequired = required, pairStudioRules = true))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("template-photo-pair-apply-${block.id}"),
            ) { Text("Terapkan ke draf") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Batal") }
        },
    )
}

@Composable
private fun PhotoCategoryEditor(
    block: CustomTemplateBlock,
    categoryOptions: List<TemplatePhotoCategory>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onUpdate: (CustomTemplateBlock) -> Unit,
) {
    Column {
        Text("Kelompok foto: ${PhotoFlowCategories.label(block.photoCategoryId, categoryOptions)}")
        OutlinedButton(
            onClick = { onExpandedChange(true) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("photo-block-category-${block.id}"),
        ) { Text("Pilih kelompok foto") }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            categoryOptions.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.label) },
                    onClick = {
                        onExpandedChange(false)
                        onUpdate(block.copy(photoCategoryId = category.categoryId))
                    },
                    modifier = Modifier.testTag("photo-block-category-${block.id}-${category.categoryId}"),
                )
            }
        }
    }
}

@Composable
private fun CustomBlockTileGrid(
    options: List<CustomBlockPickerOption>,
    onPick: (CustomBlockPickerOption) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("template-block-tiles"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.chunked(5).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowOptions.forEach { option ->
                    Card(
                        onClick = { onPick(option) },
                        modifier = Modifier.weight(1f).heightIn(min = 92.dp)
                            .testTag("block-tile-${option.tileTag}"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                option.glyph,
                                modifier = Modifier.background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    RoundedCornerShape(12.dp),
                                ).padding(horizontal = 10.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                option.label,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                    }
                }
                repeat(5 - rowOptions.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun CustomTemplateBlockKind.displayName(): String = when (this) {
    CustomTemplateBlockKind.HEADER -> "Header"
    CustomTemplateBlockKind.LOGO -> "Logo"
    CustomTemplateBlockKind.TEXT -> "Teks"
    CustomTemplateBlockKind.FIELD -> "Field"
    CustomTemplateBlockKind.CUSTOM_FIELD -> "Informasi tambahan"
    CustomTemplateBlockKind.PHOTO_LIST -> "Daftar foto"
    CustomTemplateBlockKind.PHOTO_GRID -> "Grid foto"
    CustomTemplateBlockKind.PHOTO_TIMELINE -> "Timeline foto"
    CustomTemplateBlockKind.PHOTO_PAIR -> "Sebelum/Sesudah"
    CustomTemplateBlockKind.CANVAS -> "Kanvas bebas"
    CustomTemplateBlockKind.TABLE -> "Tabel sederhana"
    CustomTemplateBlockKind.NOTES -> "Catatan"
    CustomTemplateBlockKind.SIGNATURE -> "Tanda tangan"
    CustomTemplateBlockKind.COMPANY_FOOTER -> "Footer perusahaan"
}

private fun com.fotolapor.poc.docx.ReportFieldType.labelForUi(): String = when (this) {
    com.fotolapor.poc.docx.ReportFieldType.SHORT_TEXT -> "Teks singkat"
    com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT -> "Teks panjang"
    com.fotolapor.poc.docx.ReportFieldType.NUMBER -> "Angka"
    com.fotolapor.poc.docx.ReportFieldType.DATE -> "Tanggal"
    com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE -> "Pilihan"
    com.fotolapor.poc.docx.ReportFieldType.CHECKLIST -> "Checklist"
    com.fotolapor.poc.docx.ReportFieldType.MULTIPLE_CHOICE -> "Pilih beberapa"
    com.fotolapor.poc.docx.ReportFieldType.BOOLEAN -> "Ya/Tidak"
    com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW -> "Tabel berulang"
}

private fun CustomTemplateBlockKind.inputLabel(): String = when (this) {
    CustomTemplateBlockKind.HEADER -> "Teks header atau placeholder"
    CustomTemplateBlockKind.TEXT -> "Teks"
    CustomTemplateBlockKind.SIGNATURE -> "Label tanda tangan"
    CustomTemplateBlockKind.COMPANY_FOOTER -> "Konten footer perusahaan"
    else -> "Isi"
}

private fun fieldLabel(field: String): String = when (field) {
    "JUDUL" -> "Judul laporan"
    "TANGGAL" -> "Tanggal"
    "PETUGAS" -> "Nama petugas"
    "LOKASI" -> "Lokasi"
    else -> "Catatan"
}
