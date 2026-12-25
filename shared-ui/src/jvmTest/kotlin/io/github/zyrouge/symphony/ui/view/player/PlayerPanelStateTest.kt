package io.github.zyrouge.symphony.ui.view.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlayerPanelStateTest {
    @Test
    fun `collapsing dismisses lyrics or queue and one click opens it again`() {
        val panel = BentoPlayerPanelState(BentoPlayerLevel.SMALL)
        for (target in listOf(BentoPlayerStage.LYRICS, BentoPlayerStage.QUEUE)) {
            panel.showStage(target)
            assertEquals(BentoPlayerLevel.MEDIUM, panel.level)
            panel.changeLevel(BentoPlayerLevel.SMALL)
            assertEquals(BentoPlayerStage.COVER, panel.stage)
            panel.showStage(target)
            assertEquals(BentoPlayerLevel.MEDIUM, panel.level)
            assertEquals(target, panel.stage)
        }
    }

    @Test
    fun `opening from the queue expands the stage while the capsule resets it`() {
        val panel = BentoPlayerPanelState(BentoPlayerLevel.MEDIUM)
        panel.open(BentoPlayerLevel.SMALL, BentoPlayerStage.QUEUE)
        assertEquals(BentoPlayerLevel.MEDIUM, panel.level)
        panel.open(BentoPlayerLevel.SMALL)
        assertEquals(BentoPlayerLevel.SMALL, panel.level)
        assertEquals(BentoPlayerStage.COVER, panel.stage)
        panel.changeLevel(BentoPlayerLevel.MEDIUM)
        panel.showStage(BentoPlayerStage.LYRICS)
        panel.showStage(BentoPlayerStage.COVER)
        assertEquals(BentoPlayerLevel.MEDIUM, panel.level)
    }
}
