package com.fotolapor.poc.layout

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class DesignTokensContrastTest {
    private fun luminance(color: Int): Double {
        fun channel(value: Int): Double {
            val srgb = value / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((color shr 16) and 0xFF)
        val g = channel((color shr 8) and 0xFF)
        val b = channel(color and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(foreground: Int, background: Int): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    @Test fun modernTokensKeepReadableTextContrastOnWhite() {
        val tokens = DocumentDesignTokens.V2
        val pairs = mapOf(
            "title" to tokens.titleColor,
            "section" to tokens.sectionColor,
            "body" to tokens.bodyColor,
            "metadata" to tokens.metadataColor,
            "caption" to tokens.captionColor,
        )
        pairs.forEach { (role, color) ->
            val ratio = contrast(color, 0xFFFFFFFF.toInt())
            assertTrue("$role contrast on white must be >= 4.5, was $ratio", ratio >= 4.5)
        }
    }

    @Test fun tableHeaderTextContrastsWithItsFill() {
        val tokens = DocumentDesignTokens.V2
        val ratio = contrast(tokens.tableHeaderColor, tokens.tableHeaderFill)
        assertTrue("table header contrast must be >= 4.5, was $ratio", ratio >= 4.5)
    }

    @Test fun legacyTokensAlsoMeetMinimumContrast() {
        val tokens = DocumentDesignTokens.V1
        listOf(
            "body" to tokens.bodyColor,
            "caption" to tokens.captionColor,
            "section" to tokens.sectionColor,
        ).forEach { (role, color) ->
            val ratio = contrast(color, 0xFFFFFFFF.toInt())
            assertTrue("$role legacy contrast must be >= 4.5, was $ratio", ratio >= 4.5)
        }
    }
}
