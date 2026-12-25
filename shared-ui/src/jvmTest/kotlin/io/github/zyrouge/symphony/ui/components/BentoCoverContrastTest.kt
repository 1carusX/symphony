package io.github.zyrouge.symphony.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.zyrouge.symphony.ui.view.detail.detailGenreGradients
import io.github.zyrouge.symphony.ui.view.detail.detailGenreLabel
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BentoCoverContrastTest {
    @Test
    fun `now playing badge stays readable over white artwork`() {
        checkContrast(nowPlayingLabelColor, nowPlayingBadgeScrim.compositeOver(Color.White))
    }

    @Test
    fun `now playing title and translucent artist stay readable over white artwork`() {
        val background = nowPlayingTextScrim.compositeOver(Color.White)
        checkContrast(nowPlayingLabelColor, background)
        checkContrast(nowPlayingArtistColor, background)
        checkContrast(nowPlayingLabelColor, Color.White.copy(alpha = 0.1f).compositeOver(background), 3f)
    }

    @Test
    fun `every genre cover gradient stays readable at both ends`() {
        for (gradient in detailGenreGradients) {
            for (background in gradient) checkContrast(detailGenreLabel, background)
        }
    }

    private fun checkContrast(label: Color, background: Color, minimum: Float = 4.5f) {
        val foreground = label.compositeOver(background)
        val ratio = (foreground.luminance() + 0.05f) / (background.luminance() + 0.05f)
        assertTrue(ratio >= minimum, "$label / $background = $ratio")
    }
}
