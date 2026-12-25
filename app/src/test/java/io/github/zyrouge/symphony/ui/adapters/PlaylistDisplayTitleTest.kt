package io.github.zyrouge.symphony.ui.adapters

import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.services.groove.Playlist
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlaylistDisplayTitleTest {
    private val chinese = Strings(mapOf("Favorites" to "收藏"), "zh-CN")
    private val english = Strings(mapOf("Favorites" to "Favorites"), "en")
    private val favorites = Playlist("favorites", "Favorites", emptyList(), null, null)

    @Test
    fun `default favorites follow the current locale without changing the stored title`() {
        assertEquals("收藏", favorites.displayTitle(chinese))
        assertEquals("Favorites", favorites.displayTitle(english))
        assertEquals("Favorites", favorites.title)
    }

    @Test
    fun `user playlists keep their names even when identical to the built-in title`() {
        val personal = favorites.copy(id = "user-created")
        assertEquals("Favorites", personal.displayTitle(chinese))
        assertEquals("收藏", personal.withTitle("收藏").displayTitle(english))
    }

    @Test
    fun `explicitly renamed favorites keep the user title`() {
        val renamed = favorites.withTitle("My mix")
        assertEquals("My mix", renamed.displayTitle(chinese))
        assertEquals("My mix", renamed.displayTitle(english))
    }
}
