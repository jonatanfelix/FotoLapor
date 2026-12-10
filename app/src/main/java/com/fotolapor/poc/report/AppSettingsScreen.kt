package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun AppSettingsScreen(
    defaultStaffName: String,
    defaultPdfImageQuality: PdfImageQuality,
    themeMode: AppThemeMode,
    defaultWatermarkPreferences: DefaultPhotoWatermarkPreferences,
    activeReportTitle: String?,
    saving: Boolean,
    saveStatus: String?,
    saveError: String?,
    onDefaultStaffEdited: () -> Unit,
    onSaveDefaultStaffName: (String) -> Unit,
    onSavePdfImageQuality: (PdfImageQuality) -> Unit,
    onSaveAppThemeMode: (AppThemeMode) -> Unit,
    onSaveDefaultPhotoWatermarkPreferences: (DefaultPhotoWatermarkPreferences) -> Unit,
    onOpenActiveWatermarkSettings: () -> Unit,
    onBack: () -> Unit,
) {
    var staffName by rememberSaveable { mutableStateOf(defaultStaffName) }
    LaunchedEffect(defaultStaffName) { staffName = defaultStaffName }
    var applyWatermarkDefaults by rememberSaveable {
        mutableStateOf(defaultWatermarkPreferences.applyToNewReports)
    }
    var watermarkEnabled by rememberSaveable { mutableStateOf(defaultWatermarkPreferences.enabled) }
    var watermarkDate by rememberSaveable { mutableStateOf(defaultWatermarkPreferences.includeDate) }
    var watermarkTime by rememberSaveable { mutableStateOf(defaultWatermarkPreferences.includeTime) }
    var watermarkLocation by rememberSaveable {
        mutableStateOf(defaultWatermarkPreferences.includeLocation)
    }
    LaunchedEffect(defaultWatermarkPreferences) {
        applyWatermarkDefaults = defaultWatermarkPreferences.applyToNewReports
        watermarkEnabled = defaultWatermarkPreferences.enabled
        watermarkDate = defaultWatermarkPreferences.includeDate
        watermarkTime = defaultWatermarkPreferences.includeTime
        watermarkLocation = defaultWatermarkPreferences.includeLocation
    }
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .testTag("app-settings-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings-back"),
        ) { Text("Kembali") }
        Text("Pengaturan", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nama petugas default", style = MaterialTheme.typography.titleMedium)
                Text("Dipakai untuk mengisi laporan baru dan tetap dapat diubah pada setiap laporan.")
                OutlinedTextField(
                    value = staffName,
                    onValueChange = {
                        staffName = it
                        onDefaultStaffEdited()
                    },
                    label = { Text("Nama petugas") },
                    enabled = !saving,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("default-staff-name"),
                )
                saveError?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                saveStatus?.let { message ->
                    Text(
                        message,
                        modifier = Modifier.testTag("settings-save-status")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Button(
                    onClick = { onSaveDefaultStaffName(staffName) },
                    enabled = !saving && staffName.trim() != defaultStaffName,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("save-default-staff"),
                ) { Text(if (saving) "Menyimpan…" else "Simpan nama petugas") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kualitas gambar PDF", style = MaterialTheme.typography.titleMedium)
                Text("Mengatur batas sisi panjang foto pada ekspor baru. Foto asli tidak diubah; ekspor yang sudah antre memakai kualitas saat dijadwalkan.")
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PdfImageQuality.values().forEach { quality ->
                        val selected = defaultPdfImageQuality == quality
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .selectable(
                                    selected = selected,
                                    enabled = !saving,
                                    role = Role.RadioButton,
                                    onClick = { onSavePdfImageQuality(quality) },
                                )
                                .testTag("pdf-image-quality-${quality.preferenceValue}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null, enabled = !saving)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(quality.title, style = MaterialTheme.typography.bodyLarge)
                                Text(quality.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tampilan", style = MaterialTheme.typography.titleMedium)
                Text("Pilih tema yang nyaman digunakan. Tema perangkat mengikuti pengaturan sistem.")
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppThemeMode.values().forEach { mode ->
                        val selected = themeMode == mode
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .selectable(
                                    selected = selected,
                                    enabled = !saving,
                                    role = Role.RadioButton,
                                    onClick = { onSaveAppThemeMode(mode) },
                                )
                                .testTag("app-theme-${mode.preferenceValue}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null, enabled = !saving)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(mode.title, style = MaterialTheme.typography.bodyLarge)
                                Text(mode.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Watermark default laporan baru", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Berlaku hanya saat laporan baru dibuat; laporan lama tetap memakai setelannya. " +
                        "Lokasi laporan bersifat opsional. GPS perangkat/EXIF tetap memerlukan izin " +
                        "dan persetujuan terpisah per laporan.",
                )
                SettingsSwitch(
                    label = "Gunakan preferensi ini untuk laporan baru",
                    checked = applyWatermarkDefaults,
                    enabled = !saving,
                    testTag = "watermark-default-apply",
                ) { applyWatermarkDefaults = it }
                if (applyWatermarkDefaults) {
                    SettingsSwitch(
                        label = "Watermark metadata foto",
                        checked = watermarkEnabled,
                        enabled = !saving,
                        testTag = "watermark-default-enabled",
                    ) { watermarkEnabled = it }
                    SettingsSwitch(
                        label = "Tanggal",
                        checked = watermarkDate,
                        enabled = !saving,
                        testTag = "watermark-default-date",
                    ) { watermarkDate = it }
                    SettingsSwitch(
                        label = "Waktu",
                        checked = watermarkTime,
                        enabled = !saving,
                        testTag = "watermark-default-time",
                    ) { watermarkTime = it }
                    SettingsSwitch(
                        label = "Lokasi laporan",
                        checked = watermarkLocation,
                        enabled = !saving,
                        testTag = "watermark-default-location",
                    ) { watermarkLocation = it }
                } else {
                    Text("Template menentukan watermark awal masing-masing.")
                }
                Button(
                    onClick = {
                        onSaveDefaultPhotoWatermarkPreferences(
                            DefaultPhotoWatermarkPreferences(
                                applyToNewReports = applyWatermarkDefaults,
                                enabled = watermarkEnabled,
                                includeDate = watermarkDate,
                                includeTime = watermarkTime,
                                includeLocation = watermarkLocation,
                            ),
                        )
                    },
                    enabled = !saving && DefaultPhotoWatermarkPreferences(
                        applyToNewReports = applyWatermarkDefaults,
                        enabled = watermarkEnabled,
                        includeDate = watermarkDate,
                        includeTime = watermarkTime,
                        includeLocation = watermarkLocation,
                    ) != defaultWatermarkPreferences,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("save-default-photo-watermark"),
                ) { Text(if (saving) "Menyimpan…" else "Simpan preferensi watermark") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Watermark foto dan lokasi", style = MaterialTheme.typography.titleMedium)
                Text("Preferensi watermark dan penggunaan lokasi diatur per laporan. Lokasi bersifat opsional.")
                if (activeReportTitle != null) {
                    OutlinedButton(
                        onClick = onOpenActiveWatermarkSettings,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("settings-active-report-watermark"),
                    ) { Text("Atur watermark: $activeReportTitle") }
                } else {
                    Text("Buat atau pilih laporan aktif untuk mengatur watermark fotonya.")
                }
                VerifyPhotoSealButton()
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bantuan penggunaan", style = MaterialTheme.typography.titleMedium)
                Text("Pilih template, buat laporan, ambil foto, periksa pratinjau, lalu ekspor PDF.")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tentang FotoLapor", style = MaterialTheme.typography.titleMedium)
                Text("Kamera dokumentasi kerja dengan laporan yang disimpan secara lokal.")
            }
        }
    }
}
@Composable
private fun SettingsSwitch(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
