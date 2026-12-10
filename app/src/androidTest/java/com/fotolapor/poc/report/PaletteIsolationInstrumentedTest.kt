package com.fotolapor.poc.report

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.DocumentDesignTokens
import com.fotolapor.poc.layout.DocumentPalette
import com.fotolapor.poc.layout.LayoutCanvasStyles
import com.fotolapor.poc.layout.LayoutTextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * OpenSpec C01 R01: palettes sharing design-token version 2 must never leak colors
 * into one another through the shared Paint cache, sequentially or concurrently.
 */
@RunWith(AndroidJUnit4::class)
class PaletteIsolationInstrumentedTest {

    @Test fun alternatingPalettesKeepTheirOwnColors() {
        val default = DocumentDesignTokens.forSchema(18, DocumentPalette.DEFAULT)
        val ink = DocumentDesignTokens.forSchema(18, DocumentPalette.INK)
        val ocean = DocumentDesignTokens.forSchema(18, DocumentPalette.OCEAN)

        // Ink first on purpose: with the old version-only cache key every later
        // palette would have inherited ink's section color.
        val inkFirst = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, ink).color
        val defaultAfter = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, default).color
        val oceanAfter = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, ocean).color
        val inkAgain = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, ink).color

        assertEquals(ink.sectionColor, inkFirst)
        assertEquals(default.sectionColor, defaultAfter)
        assertEquals(ocean.sectionColor, oceanAfter)
        assertEquals(inkFirst, inkAgain)

        // Mutating a returned paint must not poison the cache for other renders.
        val mutated = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, default)
        mutated.color = 0
        assertEquals(
            default.sectionColor,
            LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, default).color,
        )
    }

    @Test fun concurrentPaintLookupsDoNotLeakColors() {
        val palettes = listOf(
            DocumentDesignTokens.forSchema(18, DocumentPalette.DEFAULT),
            DocumentDesignTokens.forSchema(18, DocumentPalette.INK),
            DocumentDesignTokens.forSchema(18, DocumentPalette.OCEAN),
        )
        val pool = Executors.newFixedThreadPool(8)
        try {
            val tasks = (0 until 240).map { index ->
                Callable {
                    val tokens = palettes[index % palettes.size]
                    val paint = LayoutCanvasStyles.textPaint(LayoutTextStyle.SECTION, tokens)
                    paint.color == tokens.sectionColor
                }
            }
            val results = pool.invokeAll(tasks)
            assertTrue(results.all { it.get(10, TimeUnit.SECONDS) })
        } finally {
            pool.shutdownNow()
        }
    }
}
