package io.github.zyrouge.symphony.ui.components

import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ErrorCompTest {
    @Test
    fun `crash details stay readable on the red error screen`() {
        val ratio = (errorTextColor.luminance() + 0.05f) / (errorBackground.luminance() + 0.05f)
        assertTrue(ratio >= 4.5f, "error screen contrast = $ratio")
    }
}
