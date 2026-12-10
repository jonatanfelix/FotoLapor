package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.template.CustomTemplateBlock

@Composable
internal fun TemplateEditorPagesDialog(
    pages: List<CustomTemplateBlock>,
    onAdd: () -> Unit,
    onShow: (String) -> Unit,
    onEdit: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit,
) {
    var deleteId by remember { mutableStateOf<String?>(null) }
    val deleteIndex = pages.indexOfFirst { it.id == deleteId }
    val compactPadding = PaddingValues(horizontal = 4.dp)
    AlertDialog(
        onDismissRequest = { if (deleteIndex >= 0) deleteId = null else onClose() },
        title = { Text(if (deleteIndex >= 0) "Hapus kanvas ${deleteIndex + 1}?" else "Kelola halaman") },
        text = {
            if (deleteIndex >= 0) {
                Text("Elemen pada kanvas ini ikut dihapus. Kamu bisa memakai Urungkan untuk mengembalikannya.")
            } else {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Kanvas manual adalah halaman tetap. Lanjutan otomatis muncul saat isi tidak muat dan tidak bisa dihapus satu per satu.")
                    if (pages.isEmpty()) Text("Belum ada halaman manual.")
                    pages.forEachIndexed { index, block ->
                        val name = "Kanvas ${index + 1}"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp)) {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                Text("${block.canvasElements.size} elemen", style = MaterialTheme.typography.bodySmall)
                                Row(Modifier.fillMaxWidth()) {
                                    TextButton(
                                        onClick = { onShow(block.id) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            .testTag("template-editor-show-manual-page-$index")
                                            .semantics { contentDescription = "Lihat $name" },
                                        contentPadding = compactPadding,
                                    ) { Text("Lihat") }
                                    TextButton(
                                        onClick = { onEdit(block.id) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            .testTag("template-editor-open-manual-page-$index")
                                            .semantics { contentDescription = "Edit $name" },
                                        contentPadding = compactPadding,
                                    ) { Text("Edit") }
                                    TextButton(
                                        onClick = { deleteId = block.id },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            .testTag("template-editor-delete-manual-page-$index")
                                            .semantics { contentDescription = "Hapus $name" },
                                        contentPadding = compactPadding,
                                    ) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                                }
                                if (pages.size > 1) Row(Modifier.fillMaxWidth()) {
                                    val previous = pages.getOrNull(index - 1)
                                    val next = pages.getOrNull(index + 1)
                                    TextButton(
                                        onClick = { previous?.let { onMove(block.id, it.id) } },
                                        enabled = previous != null,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            .semantics { contentDescription = "Pindahkan $name ke atas" },
                                        contentPadding = compactPadding,
                                    ) { Text("Naik") }
                                    TextButton(
                                        onClick = { next?.let { onMove(block.id, it.id) } },
                                        enabled = next != null,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            .semantics { contentDescription = "Pindahkan $name ke bawah" },
                                        contentPadding = compactPadding,
                                    ) { Text("Turun") }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (deleteIndex >= 0) deleteId = null else onClose() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-close-pages"),
            ) { Text(if (deleteIndex >= 0) "Batal" else "Tutup") }
        },
        confirmButton = {
            if (deleteIndex >= 0) {
                TextButton(
                    onClick = { onDelete(pages[deleteIndex].id); deleteId = null },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-confirm-delete-manual-page"),
                ) { Text("Hapus kanvas", color = MaterialTheme.colorScheme.error) }
            } else {
                Button(
                    onClick = onAdd,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("template-editor-add-manual-page"),
                ) { Text("Tambah kanvas") }
            }
        },
    )
}
