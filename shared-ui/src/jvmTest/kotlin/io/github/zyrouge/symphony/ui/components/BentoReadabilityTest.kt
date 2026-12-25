package io.github.zyrouge.symphony.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorMode
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorRoles
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoColors
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BentoReadabilityTest {
    @Test
    fun `welcome text and library empty states stay readable across Bento palettes`() {
        for (scheme in BentoColorScheme.entries) {
            for (mode in BentoColorMode.entries) {
                for (hue in BentoPrimaryHue.entries) {
                    val colors = BentoColorRoles.resolve(scheme, mode, hue)
                    verifyColors("$scheme/$mode/$hue", colors)
                }
            }
        }
    }

    @Test
    fun `wallpaper hues keep buttons and tiles readable`() {
        for (scheme in BentoColorScheme.entries) {
            for (mode in BentoColorMode.entries) {
                for (hue in 0 until 360) {
                    verifyColors("$scheme/$mode/$hue", BentoColorRoles.resolve(scheme, mode, hue.toFloat()))
                }
            }
        }
    }

    private fun verifyColors(name: String, colors: BentoColors) {
        fun checkPair(role: String, foreground: Color, background: Color, minimum: Float = 4.5f) {
            val a = foreground.luminance()
            val b = background.luminance()
            val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            assertTrue(ratio >= minimum, "$name $role = $ratio")
        }
        checkPair("fg/bg", colors.fg, colors.bg)
        checkPair("fg/raised", colors.fg, colors.raised)
        checkPair("fg/float", colors.fg, colors.`float`)
        checkPair("sub/float", colors.sub, colors.`float`)
        checkPair("sub/surface", colors.sub, colors.surface)
        checkPair("accent/surface", colors.accent, colors.surface)
        checkPair("accent/raised", colors.accent, colors.raised)
        checkPair("accent/float", colors.accent, colors.`float`)
        checkPair("mutedText/bg", colors.mutedText, colors.bg)
        checkPair("mutedText/surface", colors.mutedText, colors.surface)
        checkPair("mutedText/raised", colors.mutedText, colors.raised)
        checkPair("mutedText/high", colors.mutedText, colors.high)
        checkPair("mutedText/float", colors.mutedText, colors.`float`)
        val hoveredRail = colors.fg.copy(alpha = 0.07f).compositeOver(colors.bg)
        checkPair("mutedText/hoveredRail", colors.mutedText, hoveredRail)
        val hoveredMenu = colors.fg.copy(alpha = 0.08f).compositeOver(colors.high)
        checkPair("destructive/high", colors.destructive, colors.high)
        checkPair("destructive/hoveredMenu", colors.destructive, hoveredMenu)
        checkPair("trailing icon/hoveredMenu", colors.mutedText, hoveredMenu, 3f)
        checkPair("muted icon/raised", colors.muted, colors.raised, 3f)
        checkPair("muted icon/high", colors.muted, colors.high, 3f)
        checkPair("accent icon/high", colors.accent, colors.high, 3f)

        fun checkTile(tone: String, fill: Color, label: Color, subtitle: Color) {
            val hovered = label.copy(alpha = 0.07f).compositeOver(fill)
            for (background in listOf(fill, hovered)) {
                checkPair("$tone label", label, background)
                checkPair("$tone subtitle", subtitle, background)
                val well = label.copy(alpha = 0.13f).compositeOver(background)
                checkPair("$tone icon", label, well, 3f)
            }
        }
        checkTile("accent", colors.accent, colors.onAccent, colors.onAccentSub)
        checkTile("tonal", colors.tonal, colors.onTonal, colors.tonalSub)
        checkTile("surface", colors.surface, colors.fg, colors.sub)
        checkTile("raised", colors.raised, colors.fg, colors.sub)
    }
}
