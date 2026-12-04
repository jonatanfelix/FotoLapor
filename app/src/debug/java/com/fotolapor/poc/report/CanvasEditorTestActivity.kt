package com.fotolapor.poc.report

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasTextRole

/** Debug-only host so the canvas editor can be tested and screenshotted in isolation. */
class CanvasEditorTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val elements = listOf(
            CanvasElement(
                id = "title",
                kind = CanvasElementKind.TEXT,
                leftPt = 48f,
                topPt = 56f,
                widthPt = 400f,
                heightPt = 44f,
                text = "PROJECT BRIEF",
                textRole = CanvasTextRole.TITLE,
            ),
            CanvasElement(
                id = "chip",
                kind = CanvasElementKind.BOX,
                leftPt = 40f,
                topPt = 140f,
                widthPt = 240f,
                heightPt = 26f,
                fillColor = 0xFF101828.toInt(),
            ),
            CanvasElement(
                id = "photo",
                kind = CanvasElementKind.PHOTO,
                leftPt = 40f,
                topPt = 200f,
                widthPt = 220f,
                heightPt = 150f,
            ),
        )
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                        CanvasEditorDialog(
                            pageWidthPoints = 595f,
                            pageHeightPoints = 842f,
                            initial = elements,
                            onDismiss = {},
                            onApply = {},
                        )
                    }
                }
            }
        }
    }
}
