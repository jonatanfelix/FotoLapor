package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class DesignerTab(val tag: String, val title: String) {
    CONTENT("content", "Isi"), PRESETS("presets", "Preset"), APPEARANCE("appearance", "Tampilan"),
    POSITION("position", "Posisi"), LOGO("logo", "Logo"),
}

private val configSaver = Saver<ReportPhotoWatermarkConfigV1, String>(
    save = { ReportPhotoWatermarkConfigJson.encode(it) },
    restore = ReportPhotoWatermarkConfigJson::decode,
)

/** New camera only. The legacy report editor and its stored typography remain intact. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfessionalWatermarkSheet(
    initial: ReportPhotoWatermarkSettings,
    context: CameraStampContext,
    currentLocation: PhotoLocation?,
    timestamp: Long,
    hasLocation: Boolean,
    gps: Boolean,
    allowGps: Boolean,
    onGps: (Boolean) -> Unit,
    previewPhoto: Bitmap?,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (ReportPhotoWatermarkSettings) -> Unit,
) {
    var config by rememberSaveable(stateSaver = configSaver) {
        mutableStateOf(initial.config.let {
            if (it.style.design != StampDesign.LEGACY) it else it.copy(
                style = PhotoWatermarkStyle.FIELD.copy(
                    corner = it.style.corner, includeStage = false, showEvidenceStamp = it.style.showEvidenceStamp,
                )
            )
        })
    }
    var tab by rememberSaveable { mutableStateOf(DesignerTab.CONTENT) }
    var presetId by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    val active = !saving && !importing
    var fullPhoto by rememberSaveable { mutableStateOf(false) }
    var confirmWithdrawal by rememberSaveable { mutableStateOf(false) }
    val edited = initial.copy(config = config, allowDeviceGps = allowGps, watermarkGps = gps)
    val mark = remember(edited, timestamp, currentLocation, context, hasLocation) {
        cameraStampAt(timestamp, edited, currentLocation, hasLocation, context = context)
    }
    // Resolve a trial recipe without changing this sheet, camera settings or GPS permission.
    // Re-read permissions/location on recomposition; a cached sample must never become user data.
    val resolvePreview: (ReportPhotoWatermarkConfigV1) -> CameraStamp = { choice ->
        cameraStampAt(timestamp, edited.copy(config = choice), currentLocation, hasLocation, context = context)
    }
    val withdrawing = (initial.allowDeviceGps && !allowGps) || (initial.watermarkGps && !gps)
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext
    // A modal sheet owns a separate window context. Resolve the host's store once,
    // alongside its logo picker, so both use the same private files scope.
    val presetStore = remember(app) { WatermarkPresetStore(app) }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importError = null
        scope.launch {
            try {
                val pixels = withContext(Dispatchers.IO) {
                    StampLogo.importPngBase64(app.contentResolver, uri).also { StampLogo.decode(it) }
                }
                config = config.copy(style = config.style.copy(logoPngBase64 = pixels, useProfileLogo = false))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                importError = "Pilih PNG atau JPEG yang dapat dibuka, maksimal 8 MB."
            } finally {
                importing = false
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { if (active) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
    ) {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        fun finishTyping() {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }
        fun save(next: ReportPhotoWatermarkConfigV1) {
            finishTyping()
            config = next
            if (withdrawing) confirmWithdrawal = true else onSave(edited.copy(config = next))
        }
        LaunchedEffect(Unit) { finishTyping() }
        if (confirmWithdrawal) {
            AlertDialog(
                onDismissRequest = { confirmWithdrawal = false },
                title = { Text("Hapus GPS lama?") },
                text = { Text("Koordinat lama di tujuan ini akan dihapus. Salinan bukti berkoordinat tidak dapat dipakai lagi.") },
                confirmButton = { TextButton(onClick = {
                    confirmWithdrawal = false
                    onSave(edited)
                }, enabled = active) { Text("Simpan dan hapus GPS lama") } },
                dismissButton = { TextButton({ confirmWithdrawal = false }) { Text("Batal") } },
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(.94f).imePadding()) {
            val short = maxHeight < 430.dp || WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val previewHeight = if (short) 90.dp else minOf(maxHeight * .31f, 232.dp)
            val headerWidth = (maxWidth - 32.dp).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Keep the action pinned even while the keyboard covers the lower half.
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true)
                        .widthIn(min = headerWidth),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Watermark", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ finishTyping(); onDismiss() }, enabled = active) { Text("Batal") }
                        Button(
                            onClick = { save(config) },
                            enabled = active, modifier = Modifier.heightIn(min = 48.dp).testTag("camera-watermark-save"),
                        ) { Text(if (saving) "Menyimpan…" else "Simpan") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Column(
                    Modifier.fillMaxWidth().weight(1f)
                        .then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DesignerPreview(mark, previewPhoto, fullPhoto, Modifier.fillMaxWidth().height(previewHeight)) {
                        finishTyping()
                        fullPhoto = !fullPhoto
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DesignerTab.entries.forEach { item ->
                            FilterChip(tab == item, { finishTyping(); tab = item }, enabled = active,
                                label = { Text(item.title) }, shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("camera-designer-${item.tag}"))
                        }
                    }
                    key(tab) {
                        Column(
                            modifier = Modifier.fillMaxWidth().then(
                                if (short) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState())
                            ).padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when (tab) {
                                DesignerTab.CONTENT -> DesignerContent(config, context, active, gps && allowGps,
                                    mark.location != null, onGps, resolvePreview) {
                                    if (it.style.design != config.style.design) finishTyping()
                                    config = it
                                }
                                DesignerTab.APPEARANCE -> DesignerAppearance(config.style, context, active) {
                                    config = config.copy(style = it)
                                }
                                DesignerTab.POSITION -> DesignerPosition(config.style, active) {
                                    config = config.copy(style = it)
                                }
                                DesignerTab.LOGO -> {
                                    DesignerLogo(config.style, context, active, importing, pick = {
                                        try {
                                            logoPicker.launch(arrayOf("image/png", "image/jpeg"))
                                        } catch (_: Exception) {
                                            importError = "Pemilih gambar tidak tersedia."
                                        }
                                    }) { config = config.copy(style = it) }
                                    importError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                }
                                DesignerTab.PRESETS -> DesignerPresets(
                                    presetStore, config, presetId, active, context, resolvePreview,
                                    select = { presetId = it },
                                    apply = { config = it },
                                    useBuiltIn = { presetId = null; save(it) },
                                    customize = {
                                        finishTyping()
                                        presetId = null
                                        config = it
                                        tab = DesignerTab.CONTENT
                                    },
                                )
                            }
                            HorizontalDivider()
                            val note = if (withdrawing) {
                                "Jika izin GPS disimpan dalam keadaan mati, koordinat lama di tujuan ini dihapus " +
                                    "dan salinan bukti berkoordinat tidak dapat dipakai lagi."
                            } else "Hanya untuk foto berikutnya. Jam mengikuti perangkat."
                            Text(note, style = MaterialTheme.typography.bodySmall, color =
                                if (withdrawing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Detail follows the selected edge of a virtual full frame. Both image and stamp use
 * the same transform: no new layout, font metrics or crop in the evidence renderer.
 * Tap the sample to inspect the original aspect and exact location.
 */
@Composable
private fun DesignerPreview(
    mark: CameraStamp, photo: Bitmap?, full: Boolean, modifier: Modifier, toggle: () -> Unit,
) {
    val style = mark.config.style.forEvidencePreview(mark.config.enabled)
    val isTop = style.center == StampCenter.TOP || (style.center == StampCenter.NONE && style.corner.isTop)
    val empty = mark.lines.isEmpty() && style.logoPngBase64 == null && style.evidenceCode == null
    Box(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xff567565), Color(0xff132824))))
            .clickable(onClickLabel = if (full) "Lihat detail cap" else "Lihat foto utuh", onClick = toggle)
            .testTag("camera-watermark-sample"),
    ) {
        Canvas(Modifier.fillMaxSize().semantics {
            contentDescription = "Pratinjau: " + mark.lines.joinToString(", ") +
                if (style.evidenceCode != null) ". Cap bukti foto aktif" else ""
        }) {
            val image = photo?.takeUnless { it.isRecycled }
            val ratio = image?.let { it.width.toFloat() / it.height } ?: (3f / 4f)
            val w = if (full) minOf(size.width, size.height * ratio) else size.width
            val h = w / ratio
            val x = (size.width - w) / 2f
            val y = when {
                full || style.center == StampCenter.MIDDLE || h <= size.height -> (size.height - h) / 2f
                isTop -> 0f
                else -> size.height - h
            }
            val canvas = drawContext.canvas.nativeCanvas
            val saved = canvas.save()
            try {
                canvas.translate(x, y)
                image?.let { canvas.drawBitmap(it, null, android.graphics.RectF(0f, 0f, w, h), null) }
                if (!empty) PhotoWatermarkRenderer.draw(canvas, LayoutRect(0f, 0f, w, h), mark.lines, style)
            } finally {
                canvas.restoreToCount(saved)
            }
        }
        if (empty) Text(if (mark.config.enabled) "Tidak ada isi yang tersedia" else "Tanpa watermark",
            color = Color.White, modifier = Modifier.align(Alignment.Center)
                .background(Color(0xc0122221), RoundedCornerShape(12.dp)).padding(8.dp))
        Text(if (full) "Foto utuh  ›  Lihat detail" else "Detail cap  ›  Lihat foto utuh",
            color = Color.White, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(if (isTop) Alignment.BottomEnd else Alignment.TopEnd)
                .padding(6.dp).background(Color(0xc0122221), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

private fun String?.hasField() = !this.isNullOrBlank() && this != "-"

@Composable
private fun DesignerContent(
    c: ReportPhotoWatermarkConfigV1,
    identity: CameraStampContext,
    active: Boolean,
    gps: Boolean,
    coordinates: Boolean,
    onGps: (Boolean) -> Unit,
    resolvePreview: (ReportPhotoWatermarkConfigV1) -> CameraStamp,
    change: (ReportPhotoWatermarkConfigV1) -> Unit,
) {
    val s = c.style
    val enabled = active && c.enabled
    CameraSettingSwitch("Watermark foto", c.enabled, active, "camera-watermark-enabled") {
        change(c.copy(enabled = it))
    }
    WatermarkDesignChooser(c, enabled, change, actualPreview = resolvePreview)
    if (s.design == StampDesign.SPLIT) resolvePreview(c).splitFallbackHint()?.let { Hint(it) }
    CameraSettingSwitch("Cap bukti foto", s.showEvidenceStamp, enabled, "camera-evidence-stamp") {
        change(c.copy(style = s.copy(showEvidenceStamp = it, evidenceCode = null)))
    }
    Hint("Kode singkat ini merujuk ke file asli. Kode muncul setelah memotret. Pemeriksaan file tetap aktif tanpa cap.")
    if (s.design == StampDesign.COORDINATES && !gps) {
        Hint("Contoh memakai koordinat simulasi. Aktifkan GPS di bawah untuk menyertakan koordinat perangkat.")
    }
    OutlinedTextField(
        value = if (c.includeNote) c.customNote else "",
        onValueChange = { change(c.copy(customNote = it.take(240), includeNote = it.isNotEmpty())) },
        label = { Text("Teks sendiri") }, placeholder = { Text("Misalnya: Panel A") },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), singleLine = true,
        enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("camera-watermark-note"),
    )
    CameraSettingSwitch("Tanggal", c.includeDate, enabled, "camera-watermark-date") {
        change(c.copy(includeDate = it))
    }
    if (c.includeDate) {
        Options(StampDate.entries, s.datePattern, enabled, "camera-date-format",
            { it.pattern.replace("yyyy", "YYYY").replace("dd", "DD") }) {
            change(c.copy(style = s.copy(datePattern = it)))
        }
    }
    CameraSettingSwitch("Waktu", c.includeTime, enabled, "camera-watermark-time") {
        change(c.copy(includeTime = it))
    }
    if (c.includeTime) {
        Options(listOf(false, true), s.clock12, enabled, "camera-clock", { if (it) "12 jam" else "24 jam" }) {
            change(c.copy(style = s.copy(clock12 = it)))
        }
    }
    CameraSettingSwitch("Koordinat GPS perangkat", gps, enabled, "camera-watermark-gps", onGps)
    if (gps && !coordinates) Hint("Belum ada koordinat terbaru. Foto tetap bisa diambil tanpa GPS.")
    Label("Profil dan pekerjaan")
    if (!identity.company.hasField() && !identity.job.hasField()) {
        Hint("Isi profil atau mulai AutoLapor untuk menampilkan data pekerjaan. Kolom kosong akan dilewati.")
    }
    CameraSettingSwitch("Nama perusahaan", s.includeCompany, enabled, "camera-watermark-company") {
        change(c.copy(style = s.copy(includeCompany = it)))
    }
    CameraSettingSwitch("Petugas", c.includeStaff, enabled, "camera-watermark-staff") {
        change(c.copy(includeStaff = it))
    }
    CameraSettingSwitch("Judul pekerjaan", c.includeJob, enabled, "camera-watermark-job") {
        change(c.copy(includeJob = it))
    }
    CameraSettingSwitch("Tahap pekerjaan", s.includeStage, enabled, "camera-watermark-stage") {
        change(c.copy(style = s.copy(includeStage = it)))
    }
    CameraSettingSwitch("Nama pelanggan", s.includeCustomer, enabled, "camera-watermark-customer") {
        change(c.copy(style = s.copy(includeCustomer = it)))
    }
    CameraSettingSwitch("Lokasi manual pekerjaan", c.includeLocation, enabled, "camera-watermark-location") {
        change(c.copy(includeLocation = it))
    }
    if (listOf(identity.phone, identity.email, identity.address).any { it.hasField() } || s.includeContact) {
        CameraSettingSwitch("Kontak dan alamat dari profil", s.includeContact, enabled, "camera-watermark-contact") {
            change(c.copy(style = s.copy(includeContact = it)))
        }
    }
    // Shortcuts keep common corner changes next to content. All seven are in Posisi.
    Label("Posisi cepat")
    CornerChoices(s, enabled) { change(c.copy(style = it)) }
}

@Composable
private fun DesignerAppearance(
    s: PhotoWatermarkStyle, identity: CameraStampContext, enabled: Boolean, change: (PhotoWatermarkStyle) -> Unit,
) {
    Label("Huruf")
    Options(StampFont.entries, s.font, enabled, "camera-font", { it.label }) { change(s.copy(font = it)) }
    CameraSettingSwitch("Tebal", s.bold, enabled, "camera-bold") { change(s.copy(bold = it)) }
    ValueSlider("Ukuran teks", s.textScale, 70..145, enabled, "camera-font-size") { change(s.copy(textScale = it)) }
    val brand = identity.accentHex?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)
    val palette = listOfNotNull(0xffffff to "Putih", 0x132638 to "Biru tua", 0x0e392d to "Hijau tua",
        0xabecca to "Mint", 0xffdb86 to "Emas", brand?.let { it to "Profil" }).distinctBy { it.first }
    Label("Warna teks")
    Swatches(palette, s.textRgb, enabled, "camera-ink") { change(s.copy(textRgb = it)) }
    ValueSlider("Opasitas teks", s.opacityPercent, 20..100, enabled, "camera-watermark-opacity") {
        change(s.copy(opacityPercent = it))
    }
    Label("Warna panel")
    Swatches(palette + listOf(0x102321 to "Arang", 0xf2faf7 to "Gading"), s.panelRgb,
        enabled, "camera-panel") { change(s.copy(panelRgb = it)) }
    ValueSlider("Opasitas panel", s.backgroundOpacity, 0..100, enabled, "camera-panel-opacity") {
        change(s.copy(backgroundOpacity = it))
    }
    if (s.backgroundOpacity < 65 || s.opacityPercent < 70 ||
        (android.graphics.Color.luminance(s.textRgb or android.graphics.Color.BLACK) -
            android.graphics.Color.luminance(s.panelRgb or android.graphics.Color.BLACK)).let { kotlin.math.abs(it) } < .28f
    ) {
        Text("Kontras rendah. Periksa keterbacaan di foto terang dan gelap.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    ValueSlider("Ruang dalam", s.padding, 15..100, enabled, "camera-padding") { change(s.copy(padding = it)) }
    ValueSlider("Jarak baris", s.spacing, 0..50, enabled, "camera-spacing") { change(s.copy(spacing = it)) }
}

@Composable
private fun DesignerPosition(s: PhotoWatermarkStyle, enabled: Boolean, change: (PhotoWatermarkStyle) -> Unit) {
    Label("Sudut")
    CornerChoices(s, enabled, change)
    Label("Tengah")
    listOf(StampCenter.TOP to "Tengah atas", StampCenter.MIDDLE to "Tengah",
        StampCenter.BOTTOM to "Tengah bawah").forEach { (anchor, label) ->
        FilterChip(s.center == anchor, { change(s.copy(center = anchor, alignment = StampAlignment.CENTER)) },
            enabled = enabled, label = { Text(label) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("camera-watermark-center-${anchor.name.lowercase(java.util.Locale.ROOT)}"))
    }
    Label("Perataan teks")
    Options(StampAlignment.entries, s.alignment, enabled, "camera-alignment", { it.label }) {
        change(s.copy(alignment = it))
    }
    ValueSlider("Jarak tepi", s.margin, 1..12, enabled, "camera-stamp-margin") { change(s.copy(margin = it)) }
}

@Composable
private fun CornerChoices(s: PhotoWatermarkStyle, enabled: Boolean, change: (PhotoWatermarkStyle) -> Unit) {
    listOf(
        PhotoWatermarkCorner.TOP_LEFT to "Kiri atas", PhotoWatermarkCorner.TOP_RIGHT to "Kanan atas",
        PhotoWatermarkCorner.BOTTOM_LEFT to "Kiri bawah", PhotoWatermarkCorner.BOTTOM_RIGHT to "Kanan bawah",
    ).chunked(2).forEach { choices ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (corner, label) ->
                FilterChip(s.center == StampCenter.NONE && s.corner == corner, {
                    change(s.copy(corner = corner, center = StampCenter.NONE,
                        alignment = if (corner.isRight) StampAlignment.RIGHT else StampAlignment.LEFT))
                }, enabled = enabled, label = { Text(label) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .testTag("camera-watermark-corner-${corner.name.lowercase(java.util.Locale.ROOT)}"))
            }
        }
    }
}

@Composable
private fun DesignerLogo(
    style: PhotoWatermarkStyle, identity: CameraStampContext, enabled: Boolean, importing: Boolean,
    pick: () -> Unit, change: (PhotoWatermarkStyle) -> Unit,
) {
    val exists = style.logoPngBase64 != null || style.useProfileLogo
    Label("Identitas pada foto")
    if (identity.logoPngBase64.hasField() || style.useProfileLogo) {
        CameraSettingSwitch("Gunakan logo profil", style.useProfileLogo, enabled, "camera-profile-logo") {
            change(style.copy(useProfileLogo = it, logoPngBase64 = null))
        }
        if (!identity.logoPngBase64.hasField()) Hint("Belum ada logo yang diizinkan untuk watermark.")
    }
    OutlinedButton(onClick = pick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .testTag("camera-logo-import")) {
        Text(if (importing) "Membaca gambar…" else if (exists) "Ganti logo" else "Pilih logo")
    }
    Hint("PNG transparan atau JPEG, maksimal 8 MB. Proporsi gambar dipertahankan.")
    if (exists) {
        Options(listOf(false, true), style.logoRight, enabled, "camera-logo-side",
            { if (it) "Kanan teks" else "Kiri teks" }) { change(style.copy(logoRight = it)) }
        ValueSlider("Ukuran logo", style.logoSize, 6..28, enabled, "camera-logo-size") { change(style.copy(logoSize = it)) }
        ValueSlider("Jarak logo", style.logoGap, 1..8, enabled, "camera-logo-gap") { change(style.copy(logoGap = it)) }
        ValueSlider("Opasitas logo", style.logoOpacity, 10..100, enabled, "camera-logo-opacity") {
            change(style.copy(logoOpacity = it))
        }
        TextButton({ change(style.copy(logoPngBase64 = null, useProfileLogo = false)) }, enabled = enabled,
            modifier = Modifier.testTag("camera-logo-remove")) { Text("Lepas logo") }
    }
}

@Composable
private fun DesignerPresets(
    store: WatermarkPresetStore,
    config: ReportPhotoWatermarkConfigV1,
    presetId: String?,
    enabled: Boolean,
    identity: CameraStampContext,
    resolvePreview: (ReportPhotoWatermarkConfigV1) -> CameraStamp,
    select: (String?) -> Unit,
    apply: (ReportPhotoWatermarkConfigV1) -> Unit,
    useBuiltIn: (ReportPhotoWatermarkConfigV1) -> Unit,
    customize: (ReportPhotoWatermarkConfigV1) -> Unit,
) {
    var entries by remember { mutableStateOf<List<WatermarkPreset>>(emptyList()) }
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf<String?>(null) }
    var deletion by remember { mutableStateOf<WatermarkPreset?>(null) }
    val scope = rememberCoroutineScope()
    val active = enabled && !busy
    val chosen = entries.firstOrNull { it.id == presetId }
    fun refresh(message: String, block: () -> WatermarkPreset?) {
        if (!active) return
        busy = true
        scope.launch {
            try {
                val (value, records) = withContext(Dispatchers.IO) { block() to store.list() }
                entries = records
                name = value?.name.orEmpty()
                select(value?.id)
                value?.let { apply(it.config) }
                notice = message
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                notice = if (failure is IllegalArgumentException) "Periksa nama. Gunakan nama baru, 1–64 karakter."
                    else "Preset belum dapat disimpan. Coba lagi."
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(store) {
        try {
            entries = withContext(Dispatchers.IO) { store.list() }
            name = entries.firstOrNull { it.id == presetId }?.name.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            notice = "Preset belum dapat dibaca. Data lama tidak dihapus."
        } finally {
            busy = false
        }
    }
    WatermarkDesignChooser(config, active, onApply = customize, onUsePreset = useBuiltIn,
        actualPreview = resolvePreview)
    HorizontalDivider()
    Label("Preset saya")
    Hint("Simpan salinan dengan nama sendiri. Data pekerjaan dan izin GPS tidak disalin.")
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    entries.forEach { entry ->
        FilterChip(
            selected = chosen?.id == entry.id,
            onClick = {
                select(entry.id)
                name = entry.name
                apply(entry.config)
                notice = "Periksa pratinjau lalu simpan watermark."
            },
            enabled = active,
            label = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StampScenePreview(
                        entry.config, identity,
                        Modifier.width(92.dp).padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp)).aspectRatio(16f / 9f),
                    )
                    Text(entry.name + if (entry.isDefault) "  ·  Utama" else "", modifier = Modifier.weight(1f))
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("camera-preset-${entry.id}"),
        )
    }
    if (!busy && entries.isEmpty()) Hint("Belum ada preset pribadi.")
    OutlinedTextField(
        value = name, onValueChange = { name = it.take(64) }, enabled = active,
        label = { Text("Nama preset") }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().testTag("camera-preset-name"),
    )
    OutlinedButton(onClick = { refresh("Preset baru tersimpan.") { store.save(name, config) } },
        enabled = active && name.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("camera-preset-new")) { Text("Simpan sebagai preset baru") }
    if (chosen != null) {
        OutlinedButton(onClick = {
            refresh("Nama dan tampilan preset diperbarui.") { store.save(name, config, chosen.id) }
        }, enabled = active && name.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("camera-preset-update")) { Text("Perbarui nama dan tampilan") }
        OutlinedButton(onClick = {
            refresh(if (chosen.isDefault) "Preset utama dilepas." else "Preset utama untuk Foto biasa berikutnya.") {
                store.setDefault(if (chosen.isDefault) null else chosen.id)
                chosen
            }
        }, enabled = active, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("camera-preset-default")) {
            Text(if (chosen.isDefault) "Lepas preset utama" else "Jadikan utama untuk Foto biasa")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = {
                val base = chosen.name.take(47)
                val duplicateName = generateSequence(1) { it + 1 }.map { "$base · Salinan $it" }
                    .first { proposed -> entries.none { it.name.equals(proposed, true) } }
                refresh("Salinan preset tersimpan.") { store.save(duplicateName, chosen.config) }
            }, enabled = active, modifier = Modifier.heightIn(min = 48.dp).testTag("camera-preset-duplicate")) {
                Text("Gandakan")
            }
            TextButton(onClick = { deletion = chosen }, enabled = active,
                modifier = Modifier.heightIn(min = 48.dp).testTag("camera-preset-delete")) {
                Text("Hapus", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    deletion?.let { old ->
        AlertDialog(
            onDismissRequest = { deletion = null },
            title = { Text("Hapus preset “${old.name}”?") },
            text = { Text("Foto lama dan laporan tidak berubah.") },
            confirmButton = { TextButton(onClick = {
                deletion = null
                refresh("Preset dihapus.") { store.delete(old.id); null }
            }, modifier = Modifier.testTag("camera-preset-confirm-delete")) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { deletion = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T> Options(
    options: List<T>, selected: T, enabled: Boolean, tag: String, label: (T) -> String, onChange: (T) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { entry ->
            FilterChip(entry == selected, { onChange(entry) }, enabled = enabled, label = { Text(label(entry)) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("$tag-$entry"))
        }
    }
}

@Composable
private fun Swatches(
    colors: List<Pair<Int,String>>, selected: Int, enabled: Boolean, tag: String, onChange: (Int) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.distinctBy { it.first }.forEach { (value, label) ->
            FilterChip(selected == value, { onChange(value) }, enabled = enabled, label = { Text(label) },
                leadingIcon = {
                    Box(Modifier.size(20.dp).background(Color(value or 0xff000000.toInt()), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("$tag-${value.toString(16)}"))
        }
    }
}

@Composable
private fun ValueSlider(
    title: String, value: Int, range: IntRange, enabled: Boolean, tag: String, onChange: (Int) -> Unit,
) {
    Text("$title  ·  $value%", style = MaterialTheme.typography.labelLarge)
    Slider(value.toFloat(), { onChange(it.roundToInt().coerceIn(range)) }, enabled = enabled,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { contentDescription = title }.testTag(tag))
}
