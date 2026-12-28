package com.deynbook.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PaletteTest {

    private val palette: Map<String, Color> = mapOf(
        "PaperLight" to PaperLight,
        "PaperRaisedLight" to PaperRaisedLight,
        "RuleLight" to RuleLight,
        "InkLight" to InkLight,
        "MutedInkLight" to MutedInkLight,
        "BrandLight" to BrandLight,
        "OwedLight" to OwedLight,
        "CreditLight" to CreditLight,
        "PaperDark" to PaperDark,
        "PaperRaisedDark" to PaperRaisedDark,
        "RuleDark" to RuleDark,
        "InkDark" to InkDark,
        "MutedInkDark" to MutedInkDark,
        "BrandDark" to BrandDark,
        "OwedDark" to OwedDark,
        "CreditDark" to CreditDark,
    )

    /** Hue in degrees, the same definition a colour picker uses. */
    private fun hue(color: Color): Float {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (abs(max - min) < 0.0001f) return 0f
        val degrees = when (max) {
            r -> 60f * (((g - b) / (max - min)) % 6f)
            g -> 60f * (((b - r) / (max - min)) + 2f)
            else -> 60f * (((r - g) / (max - min)) + 4f)
        }
        return (degrees + 360f) % 360f
    }

    private fun saturation(color: Color): Float {
        val max = maxOf(color.red, color.green, color.blue)
        val min = minOf(color.red, color.green, color.blue)
        return if (max == 0f) 0f else (max - min) / max
    }

    @Test
    fun `nothing in the palette is black`() {
        palette.forEach { (name, color) ->
            assertFalse(name + " is black", color == Color.Black)
            assertTrue(
                name + " is too close to black",
                maxOf(color.red, color.green, color.blue) > 0.08f,
            )
        }
    }

    @Test
    fun `nothing in the palette is purple or teal`() {
        palette.forEach { (name, color) ->
            if (saturation(color) < 0.15f) return@forEach // a near grey has no hue worth judging
            val hue = hue(color)
            assertFalse(name + " is purple, hue " + hue, hue in 260f..310f)
            assertFalse(name + " is teal, hue " + hue, hue in 160f..200f)
        }
    }

    @Test
    fun `every colour is fully opaque`() {
        palette.forEach { (name, color) -> assertTrue(name, color.alpha == 1f) }
    }

    @Test
    fun `owed reads red and credit reads green`() {
        listOf("OwedLight" to OwedLight, "OwedDark" to OwedDark).forEach { (name, color) ->
            val hue = hue(color)
            assertTrue(name + " should be red, hue " + hue, hue < 25f || hue > 335f)
        }
        listOf("CreditLight" to CreditLight, "CreditDark" to CreditDark).forEach { (name, color) ->
            assertTrue(name + " should be green, hue " + hue(color), hue(color) in 90f..160f)
        }
    }
}
