package io.github.zyrouge.symphony.ui.view

import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.ui.theme.bento.BentoWindowClass
import io.github.zyrouge.symphony.ui.view.player.bentoCapsuleSpace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CapsuleSpaceTest {
    @Test
    fun `rescan keeps the same bottom inset while queue and index are republished`() {
        val original = listOf("a", "b", "a")
        val restored = listOf("a", "a")
        for (window in BentoWindowClass.entries) {
            val expected = bentoCapsuleSpace(window)
            assertEquals(expected, capsuleSpaceTarget(window, original, 2, restoringQueue = false))
            assertEquals(expected, capsuleSpaceTarget(window, original, -1, restoringQueue = true))
            assertEquals(expected, capsuleSpaceTarget(window, emptyList(), -1, restoringQueue = true))
            assertEquals(expected, capsuleSpaceTarget(window, restored, -1, restoringQueue = true))
            assertEquals(expected, capsuleSpaceTarget(window, restored, 1, restoringQueue = false))
        }
    }

    @Test
    fun `no inset remains after all tracks disappear or the player stops`() {
        val window = BentoWindowClass.COMPACT
        assertEquals(0.dp, capsuleSpaceTarget(window, emptyList(), -1, restoringQueue = false))
        assertEquals(0.dp, capsuleSpaceTarget(window, listOf("a"), -1, restoringQueue = false))
        assertEquals(0.dp, capsuleSpaceTarget(window, listOf("a"), 1, restoringQueue = false))
    }
}
