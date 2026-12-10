package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
@Composable
internal fun OnboardingScreen(
    defaultStaffName: String,
    saving: Boolean,
    error: String?,
    onContinue: (String) -> Unit,
    onSkip: () -> Unit,
) {
    var staffName by rememberSaveable { mutableStateOf(defaultStaffName) }
    LaunchedEffect(defaultStaffName) { staffName = defaultStaffName }

    Column(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(20.dp)
            .testTag("first-run-onboarding"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onSkip,
                enabled = !saving,
                modifier = Modifier.heightIn(min = 48.dp).testTag("onboarding-skip"),
            ) { Text("Lewati pengenalan") }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            "FL",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("FotoLapor", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Foto kerja tersusun menjadi laporan siap dibagikan.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cara kerja", style = MaterialTheme.typography.titleMedium)
                    Text("1. Pilih desain laporan yang sesuai pekerjaan.")
                    Text("2. Ambil foto; foto otomatis masuk ke laporan aktif.")
                    Text("3. Tinjau susunan dan ekspor PDF.")
                }
            }

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Privat dan lokal", style = MaterialTheme.typography.titleMedium)
                    Text("Laporan disimpan di perangkat. Tidak perlu akun, internet, atau unggah cloud.")
                    Text(
                        "Laporan, foto, dan template tidak dicadangkan otomatis ke cloud atau dipindahkan otomatis ke perangkat baru. " +
                            "Data lokal dapat hilang jika aplikasi dihapus atau perangkat hilang. Ekspor PDF menyimpan salinan laporan, " +
                            "bukan cadangan foto asli atau template.",
                    )
                    Text("Izin kamera dan lokasi hanya diminta saat fitur dipakai; penggunaan lokasi opsional.")
                }
            }
            OutlinedTextField(
                value = staffName,
                onValueChange = { staffName = it },
                label = { Text("Nama petugas (opsional)") },
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("onboarding-staff-name"),
            )
            error?.let { message ->
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        Button(
            onClick = { onContinue(staffName) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("onboarding-continue"),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        ) { Text(if (saving) "Menyimpan…" else "Mulai menggunakan FotoLapor") }
    }
}
