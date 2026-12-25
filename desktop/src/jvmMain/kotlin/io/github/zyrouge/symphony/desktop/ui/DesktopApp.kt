package io.github.zyrouge.symphony.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.desktop.library.DesktopPlaylistStore
import io.github.zyrouge.symphony.desktop.ui.DesktopSettingsStore
import io.github.zyrouge.symphony.desktop.player.PlaybackFailure
import io.github.zyrouge.symphony.desktop.ui.adapters.DesktopUiApp
import io.github.zyrouge.symphony.desktop.ui.adapters.availableSongs
import io.github.zyrouge.symphony.desktop.ui.adapters.desktopSummary
import io.github.zyrouge.symphony.desktop.ui.adapters.toUiAlbums
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.services.groove.playlistSourceIndex
import io.github.zyrouge.symphony.i18n.rememberStrings
import io.github.zyrouge.symphony.services.locales.localeNativeName
import io.github.zyrouge.symphony.services.locales.localeTag
import io.github.zyrouge.symphony.ui.components.BentoAppearanceSettingsSheet
import io.github.zyrouge.symphony.ui.components.BentoGroupedTileColumns
import io.github.zyrouge.symphony.ui.components.BentoArtworkPlaceholder
import io.github.zyrouge.symphony.ui.components.BentoMediaCard
import io.github.zyrouge.symphony.ui.components.BentoMenu
import io.github.zyrouge.symphony.ui.components.BentoPlayerIconButton
import io.github.zyrouge.symphony.ui.components.BentoRemoveFromPlaylistMenuItem
import io.github.zyrouge.symphony.ui.components.BentoSheetButton
import io.github.zyrouge.symphony.ui.components.BentoSheetDialog
import io.github.zyrouge.symphony.ui.components.BentoSongsPage
import io.github.zyrouge.symphony.ui.components.BentoTile
import io.github.zyrouge.symphony.ui.components.BentoTilePlacement
import io.github.zyrouge.symphony.ui.components.BentoTileTone
import io.github.zyrouge.symphony.ui.components.ForYouLibraryStatTile
import io.github.zyrouge.symphony.ui.components.ForYouMix
import io.github.zyrouge.symphony.ui.components.ForYouNowPlayingLabels
import io.github.zyrouge.symphony.ui.components.ForYouNowPlayingTile
import io.github.zyrouge.symphony.ui.components.ForYouPage
import io.github.zyrouge.symphony.ui.components.ForYouPageData
import io.github.zyrouge.symphony.ui.components.ForYouUpNextEntry
import io.github.zyrouge.symphony.ui.components.HomeNavItem
import io.github.zyrouge.symphony.ui.components.HomePageHeader
import io.github.zyrouge.symphony.ui.components.HomeRailLabeled
import io.github.zyrouge.symphony.ui.components.HomeRailWide
import io.github.zyrouge.symphony.ui.components.HomeTab
import io.github.zyrouge.symphony.ui.components.HomeTabsRow
import io.github.zyrouge.symphony.ui.components.QueueEntry
import io.github.zyrouge.symphony.ui.components.SearchPage
import io.github.zyrouge.symphony.ui.components.SettingsRootPage
import io.github.zyrouge.symphony.ui.components.SettingsShortcut
import io.github.zyrouge.symphony.ui.components.SongList
import io.github.zyrouge.symphony.ui.components.appearanceLanguageOptions
import io.github.zyrouge.symphony.ui.components.bentoAlbumMatchesQuery
import io.github.zyrouge.symphony.ui.components.bentoArtistNameMatchesQuery
import io.github.zyrouge.symphony.ui.components.bentoSongMatchesQuery
import io.github.zyrouge.symphony.ui.components.formatBentoDurationMinutes
import io.github.zyrouge.symphony.ui.components.isShuffle
import io.github.zyrouge.symphony.ui.components.matches
import io.github.zyrouge.symphony.ui.components.nextPlayerMode
import io.github.zyrouge.symphony.ui.components.resolvePlayerMode
import io.github.zyrouge.symphony.ui.components.sortedBento
import io.github.zyrouge.symphony.ui.components.toQueueLoopMode
import io.github.zyrouge.symphony.ui.model.BentoSearchFilter
import io.github.zyrouge.symphony.ui.model.SearchHit
import io.github.zyrouge.symphony.ui.model.UiMusicFolder
import io.github.zyrouge.symphony.ui.model.UiPlaybackPosition
import io.github.zyrouge.symphony.ui.model.UiPlaylist
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.model.UiSongSort
import io.github.zyrouge.symphony.ui.theme.LocalBentoAppDensity
import io.github.zyrouge.symphony.ui.theme.LocalStrings
import io.github.zyrouge.symphony.ui.theme.bento.BentoColorScheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoGridClass
import io.github.zyrouge.symphony.ui.theme.bento.BentoPrimaryHue
import io.github.zyrouge.symphony.ui.theme.bento.BentoSizes
import io.github.zyrouge.symphony.ui.theme.bento.BentoTheme
import io.github.zyrouge.symphony.ui.theme.bento.BentoThemeMode
import io.github.zyrouge.symphony.ui.theme.bento.BentoTypography
import io.github.zyrouge.symphony.ui.theme.bento.BentoWindowClass
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors
import io.github.zyrouge.symphony.ui.theme.bento.rememberBentoWindowClass
import io.github.zyrouge.symphony.ui.view.BentoCollectionPage
import io.github.zyrouge.symphony.ui.view.DetailSideTile
import io.github.zyrouge.symphony.ui.view.detail.DetailChip
import io.github.zyrouge.symphony.ui.view.detail.DetailChipsTile
import io.github.zyrouge.symphony.ui.view.detail.DetailIconCoverTile
import io.github.zyrouge.symphony.ui.view.detail.DetailImageCoverTile
import io.github.zyrouge.symphony.ui.view.detail.DetailMosaicCoverTile
import io.github.zyrouge.symphony.ui.view.detail.DetailPeopleTile
import io.github.zyrouge.symphony.ui.view.detail.DetailPerson
import io.github.zyrouge.symphony.ui.view.player.BentoPlayerLevel
import io.github.zyrouge.symphony.ui.view.player.BentoPlayerPanelState
import io.github.zyrouge.symphony.ui.view.player.BentoPlayerStage
import io.github.zyrouge.symphony.utils.DurationUtils
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.delay

private enum class DesktopTab {
    FOR_YOU,
    SONGS,
    ALBUMS,
    ARTISTS,
    GENRES,
    PLAYLISTS,
    FOLDERS,
}

private sealed interface DesktopDetail {
    data class Album(val name: String) : DesktopDetail
    data class Artist(val name: String) : DesktopDetail
    data class Genre(val name: String) : DesktopDetail
    data class Folder(val path: String, val name: String) : DesktopDetail
    data class Playlist(val id: String, val title: String) : DesktopDetail
}

@Composable
internal fun DesktopApp(
    initialDirectory: Path? = null,
    displayScale: DesktopDisplayScale = rememberDesktopScale(),
    onExit: () -> Unit = {},
    systemLocale: Locale = Locale.getDefault(),
    onShortcutsAvailable: (((KeyEvent) -> Boolean)?) -> Unit = {},
) {
    val settingsStore = remember { DesktopSettingsStore() }
    val initialSettings = remember { settingsStore.load() }
    var language by remember { mutableStateOf(initialSettings.language) }
    val strings = rememberStrings(language ?: systemLocale.language)
    val scope = rememberCoroutineScope()
    val playlistStore = remember { DesktopPlaylistStore() }
    val uiApp = remember {
        DesktopUiApp(
            scope = scope,
            initialStrings = strings,
            onExit = onExit,
            initialPlaylists = playlistStore.load(),
            onPlaylistsChanged = playlistStore::save,
            initialSettings = initialSettings,
            onSettingsChanged = settingsStore::save,
        )
    }
    LaunchedEffect(strings) { uiApp.updateStrings(strings) }
    DisposableEffect(uiApp) {
        onDispose { uiApp.close() }
    }

    val songs by uiApp.library.songs.collectAsState()
    val albums by uiApp.library.albums.collectAsState()
    val artists by uiApp.library.artists.collectAsState()
    val genres by uiApp.library.genres.collectAsState()
    val folders by uiApp.library.musicFolders.collectAsState()
    val playlists by uiApp.library.playlists.collectAsState()
    val themeMode by uiApp.settings.themeMode.collectAsState()
    val colorScheme by uiApp.settings.colorScheme.collectAsState()
    val primaryHue by uiApp.settings.primaryHue.collectAsState()
    val fontScale by uiApp.settings.fontScale.collectAsState()
    val contentScale by uiApp.settings.contentScale.collectAsState()
    val queue by uiApp.playback.queue.collectAsState()
    val queueIndex by uiApp.playback.queueIndex.collectAsState()
    val isPlaying by uiApp.playback.isPlaying.collectAsState()
    val positionMs by uiApp.playback.positionMillis.collectAsState()
    val durationMs by uiApp.playback.durationMillis.collectAsState()
    val loopMode by uiApp.playback.loopMode.collectAsState()
    val shuffleEnabled by uiApp.playback.shuffleEnabled.collectAsState()

    val playbackFailure by uiApp.playback.failure.collectAsState()
    val favorites by uiApp.library.favorites.collectAsState()
    val libraryRoot by uiApp.session.root.collectAsState()
    val unavailable by uiApp.session.unavailable.collectAsState()
    val scanning by uiApp.library.isScanning.collectAsState()
    var showFolders by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(UiSongSort.TITLE) }
    var sortReverse by remember { mutableStateOf(false) }
    var terms by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<BentoSearchFilter?>(null) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var browseTab by remember { mutableStateOf(DesktopTab.SONGS) }
    var detail by remember { mutableStateOf<DesktopDetail?>(null) }
    val volume by uiApp.playback.volume.collectAsState()
    var playlistAction by remember { mutableStateOf<PlaylistAction?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var playerOpen by remember { mutableStateOf(false) }
    val panel = remember { BentoPlayerPanelState(BentoPlayerLevel.SMALL) }
    var searchExpanded by remember { mutableStateOf(false) }
    var showSettingsPage by remember { mutableStateOf(false) }
    var forYouNowPlayingVisible by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    // Refreshed hourly so the Recently added filter and the "days ago" labels
    // stay current while the window is left open.
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60 * 60 * 1000L)
            value = System.currentTimeMillis()
        }
    }
    val songsById = remember(songs) { songs.associateBy { it.id } }
    val currentSong = queue.getOrNull(queueIndex)?.let(songsById::get)
    val playingSongId = currentSong?.id
    val queueEntries = remember(queue, queueIndex, songs) {
        queue.mapIndexedNotNull { index, id ->
            if (index > queueIndex) {
                songsById[id]?.let { QueueEntry(index, it) }
            } else {
                null
            }
        }
    }

    LaunchedEffect(initialDirectory) { uiApp.session.start(initialDirectory) }
    LaunchedEffect(currentSong) {
        if (currentSong == null) playerOpen = false
    }

    fun playQueue(entries: List<UiSong>, startIndex: Int = 0, shuffle: Boolean = false) {
        // 空歌单或全部失联时保留原队列，底层收到空列表会停止播放。
        if (entries.isEmpty()) return
        uiApp.playback.playQueue(entries.map { it.id }, startIndex = startIndex, shuffle = shuffle)
    }

    val playerMode = resolvePlayerMode(loopMode, shuffleEnabled)
    fun cycleMode() {
        val next = nextPlayerMode(playerMode)
        uiApp.playback.setShuffleEnabled(next.isShuffle())
        uiApp.playback.setLoopMode(next.toQueueLoopMode())
    }

    fun rescan() {
        val root = libraryRoot
        if (root == null) showFolders = true else uiApp.session.load(root)
    }

    // 不抢占输入框内的组合快捷键，例如按词选择。
    val shortcuts: (KeyEvent) -> Boolean = { event ->
        when {
            event.type != KeyEventType.KeyDown || !event.isCtrlPressed -> false
            event.isShiftPressed || event.isAltPressed || event.isMetaPressed -> false
            event.key == Key.Spacebar -> {
                uiApp.playback.togglePlayPause()
                true
            }

            event.key == Key.DirectionLeft -> {
                uiApp.playback.seekTo((positionMs - 5_000L).coerceAtLeast(0L))
                true
            }

            event.key == Key.DirectionRight -> {
                uiApp.playback.seekTo(positionMs + 5_000L)
                true
            }

            event.key == Key.DirectionUp -> {
                uiApp.playback.setVolume(volume + 5)
                true
            }

            event.key == Key.DirectionDown -> {
                uiApp.playback.setVolume(volume - 5)
                true
            }

            else -> false
        }
    }
    LaunchedEffect(shortcuts) { onShortcutsAvailable(shortcuts) }

    DesktopAppTheme(strings, themeMode, colorScheme, primaryHue, displayScale, fontScale, contentScale) {
        Box(modifier = Modifier.fillMaxSize().background(LocalBentoColors.current.bg)) {
            val windowClass = rememberBentoWindowClass()
            val showRail = detail == null && windowClass != BentoWindowClass.COMPACT &&
                windowClass != BentoWindowClass.SHORT_HEIGHT
            LaunchedEffect(searchExpanded) {
                if (searchExpanded) searchFocusRequester.requestFocus()
            }
            val openPlayer: (BentoPlayerStage) -> Unit = { target ->
                val initial = when (windowClass) {
                    BentoWindowClass.COMPACT, BentoWindowClass.SHORT_HEIGHT -> BentoPlayerLevel.SMALL
                    else -> BentoPlayerLevel.MEDIUM
                }
                panel.open(initial, target)
                playerOpen = true
            }
            Row(modifier = Modifier.fillMaxSize()) {
                if (showRail) {
                    val railItems = DesktopTab.entries.map { tab ->
                        HomeNavItem(
                            key = tab.name,
                            label = tab.label(strings),
                            icon = tab.icon,
                        )
                    }
                    val onSelect: (String) -> Unit = { key ->
                        browseTab = DesktopTab.valueOf(key)
                        detail = null
                        searchExpanded = false
                    }
                    val onSearch = { searchExpanded = true }
                    when (windowClass) {
                        BentoWindowClass.EXTRA_LARGE -> HomeRailWide(
                            items = railItems,
                            selectedKey = browseTab.name,
                            onSelect = onSelect,
                            onSearch = onSearch,
                            onSettings = { showSettingsPage = true },
                            searchLabel = strings.SearchYourMusic,
                            settingsLabel = strings.Settings,
                            appName = strings.SymphonyDesktop,
                        )

                        else -> HomeRailLabeled(
                            items = railItems,
                            selectedKey = browseTab.name,
                            onSelect = onSelect,
                            onSearch = onSearch,
                            onSettings = { showSettingsPage = true },
                            searchLabel = strings.SearchYourMusic,
                            settingsLabel = strings.Settings,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    if (detail == null && !searchExpanded) {
                        HomePageHeader(
                            title = browseTab.label(strings),
                            windowClass = windowClass,
                            showActions = !showRail,
                            onSearch = { searchExpanded = true },
                            onSettings = { showSettingsPage = true },
                            searchLabel = strings.SearchYourMusic,
                            settingsLabel = strings.Settings,
                            trailing = {
                                if (currentSong != null) {
                                    DesktopHeaderButton(Icons.AutoMirrored.Rounded.QueueMusic, strings.Queue) {
                                        openPlayer(BentoPlayerStage.QUEUE)
                                    }
                                }
                                DesktopHeaderButton(Icons.Rounded.Folder, strings.OpenFolder) {
                                    showFolders = true
                                }
                            },
                        )
                        if (!showRail) {
                            HomeTabsRow(
                                items = DesktopTab.entries.map { tab ->
                                    HomeTab(key = tab.name, label = tab.label(strings))
                                },
                                selectedKey = browseTab.name,
                                onSelect = { key ->
                                    browseTab = DesktopTab.valueOf(key)
                                    detail = null
                                },
                            )
                        }
                    }
                    if (scanning) {
                        Text(
                            text = strings.Loading,
                            style = BentoTypography.secondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            detail != null -> DesktopCollectionDetail(
                                detail = detail!!,
                                songsById = songsById,
                                playlists = playlists,
                                strings = strings,
                                playingQueue = uiApp.playback.originalQueue.collectAsState().value,
                                playingIndex = uiApp.playback.originalIndex.collectAsState().value,
                                isPlaying = isPlaying,
                                onBack = { detail = null },
                                onPlayAll = { entries -> playQueue(entries) },
                                onShuffleAll = { entries -> playQueue(entries, shuffle = true) },
                                onQueue = { entries -> uiApp.playback.enqueue(entries.map { it.id }) },
                                onSongClick = { index, entries -> playQueue(entries, startIndex = index) },
                                onArtistClick = { name -> detail = DesktopDetail.Artist(name) },
                                onGenreClick = { name -> detail = DesktopDetail.Genre(name) },
                                onPlaylistAction = { playlistAction = it },
                                onRemoveSong = { playlist, index ->
                                    val updated = playlist.trackIds.toMutableList().apply { removeAt(index) }
                                    if (!uiApp.library.updatePlaylistSongs(playlist.id, updated)) {
                                        playlistAction = PlaylistAction.Result(
                                            title = playlist.title,
                                            detail = strings.PlaylistSaveFailed,
                                        )
                                    }
                                },
                            )

                            searchExpanded -> DesktopSearchResults(
                                strings = strings,
                                terms = terms,
                                onTermsChange = { terms = it },
                                focusRequester = searchFocusRequester,
                                sortBy = sortBy,
                                sortReverse = sortReverse,
                                onSortByChange = { sortBy = it },
                                onSortReverseChange = { sortReverse = it },
                                selectedFilter = selectedFilter,
                                onFilterChange = { selectedFilter = it },
                                selectedGenre = selectedGenre,
                                onGenreChange = { selectedGenre = it },
                                allSongs = songs,
                                favorites = favorites,
                                nowMs = nowMs,
                                playingSongId = playingSongId,
                                isPlaying = isPlaying,
                                onBack = { searchExpanded = false },
                                onPlayAll = { entries -> playQueue(entries) },
                                onShuffleAll = { entries -> playQueue(entries, shuffle = true) },
                                onSongClick = { song, entries ->
                                    playQueue(
                                        entries,
                                        startIndex = entries.indexOfFirst { it.id == song.id }
                                            .coerceAtLeast(0),
                                    )
                                },
                                onHitClick = { hit ->
                                    terms = ""
                                    searchExpanded = false
                                    detail = when {
                                        hit.key.startsWith("artist:") ->
                                            DesktopDetail.Artist(hit.title)

                                        else -> DesktopDetail.Album(hit.title)
                                    }
                                },
                            )

                            else -> when (browseTab) {
                                DesktopTab.FOR_YOU -> ForYouPage(
                                    data = ForYouPageData(
                                        songCount = songs.size,
                                        albumCount = albums.size,
                                        genreNames = genres.map { it.name },
                                        playlistCount = playlists.size,
                                        folderCount = folders.size,
                                        totalDurationMs = songs.sumOf { it.durationMillis },
                                        recentlyAddedAlbums = songs
                                            .sortedByDescending { it.dateModifiedMillis }
                                            .mapNotNull { song ->
                                                song.album?.let { name ->
                                                    albums.firstOrNull { it.name == name }
                                                }
                                            }
                                            .distinctBy { it.id }
                                            .take(9),
                                        suggestedAlbums = albums.take(6),
                                        suggestedArtists = artists.map { it.name }.take(6),
                                        upNext = remember(queueEntries) {
                                            queueEntries.map { (position, song) ->
                                                ForYouUpNextEntry(
                                                    position = position,
                                                    song = song,
                                                    durationText = DurationUtils.formatMs(song.durationMillis),
                                                )
                                            }
                                        },
                                        mix = playlists.firstOrNull()?.let { playlist ->
                                            val summary = playlist.rememberSummary(songsById)
                                            ForYouMix(
                                                title = playlist.title,
                                                sub = strings.Playlist + " · " + strings.XSongs(summary.countValue),
                                            )
                                        },
                                        songsEnabled = true,
                                    ),
                                    strings = strings,
                                    appFontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                                    nowPlaying = { geometry ->
                                        ForYouNowPlayingTile(
                                            geometry = geometry,
                                            song = currentSong,
                                            isPlaying = isPlaying,
                                            position = UiPlaybackPosition(positionMs, durationMs),
                                            seekable = true,
                                            labels = ForYouNowPlayingLabels(
                                                nowPlaying = strings.NowPlaying,
                                                nothingPlaying =
                                                    strings.NothingIsBeingPlayedRightNow,
                                                previous = strings.Previous,
                                                play = strings.Play,
                                                pause = strings.Pause,
                                                next = strings.Next,
                                            ),
                                            artwork = { modifier ->
                                                currentSong?.let {
                                                    DesktopArtwork(Path.of(it.path), modifier)
                                                }
                                            },
                                            timeText = { DurationUtils.formatMs(it) },
                                            onOpenPlayer = { openPlayer(BentoPlayerStage.COVER) },
                                            onSeek = { uiApp.playback.seekTo(it) },
                                            onPrevious = { uiApp.playback.skipToPrevious() },
                                            onPlayPause = { uiApp.playback.togglePlayPause() },
                                            onNext = { uiApp.playback.skipToNext() },
                                            onVisibilityChanged = {
                                                forYouNowPlayingVisible = it
                                            },
                                        )
                                    },
                                    artworkAlbum = { album, modifier ->
                                        val path = songs
                                            .firstOrNull {
                                                it.album != null && "album:${it.album}" == album.id
                                            }
                                            ?.let { Path.of(it.path) }
                                        if (path != null) DesktopArtwork(path, modifier)
                                    },
                                    artworkArtist = { name, modifier ->
                                        val path = songs.firstOrNull { name in it.artists }
                                            ?.let { Path.of(it.path) }
                                        if (path != null) DesktopArtwork(path, modifier)
                                    },
                                    artworkSong = { song, modifier ->
                                        DesktopArtwork(Path.of(song.path), modifier)
                                    },
                                    onShuffle = { playQueue(songs, shuffle = true) },
                                    onRescan = ::rescan,
                                    onOpenGenres = {
                                        browseTab = DesktopTab.GENRES
                                        detail = null
                                    },
                                    onOpenPlaylists = {
                                        browseTab = DesktopTab.PLAYLISTS
                                        detail = null
                                    },
                                    onOpenFolders = {
                                        browseTab = DesktopTab.FOLDERS
                                        detail = null
                                    },
                                    onOpenAlbums = {
                                        browseTab = DesktopTab.ALBUMS
                                        detail = null
                                    },
                                    onOpenArtists = {
                                        browseTab = DesktopTab.ARTISTS
                                        detail = null
                                    },
                                    onOpenSongs = {
                                        browseTab = DesktopTab.SONGS
                                        detail = null
                                    },
                                    onOpenSettings = { showSettings = true },
                                    onOpenAlbum = { album ->
                                        detail = DesktopDetail.Album(album.name)
                                    },
                                    onOpenArtist = { name ->
                                        detail = DesktopDetail.Artist(name)
                                    },
                                    onOpenMix = {
                                        playlists.firstOrNull()?.let {
                                            detail = DesktopDetail.Playlist(it.id, it.title)
                                        }
                                    },
                                    onJumpQueue = { position ->
                                        uiApp.playback.playAt(position)
                                    },
                                )

                                DesktopTab.SONGS -> BentoSongsPage(
                                    strings = strings,
                                    sort = sortBy,
                                    sortReverse = sortReverse,
                                    songCount = songs.size,
                                    totalDurationText = formatBentoDurationMinutes(
                                        songs.sumOf { it.durationMillis },
                                        strings,
                                    ),
                                    onSortChange = { sortBy = it },
                                    onReverseChange = { sortReverse = it },
                                    onPlayAll = {
                                        playQueue(songs.sortedBento(sortBy, sortReverse))
                                    },
                                    onShuffle = {
                                        playQueue(
                                            songs.sortedBento(sortBy, sortReverse),
                                            shuffle = true,
                                        )
                                    },
                                ) { listModifier ->
                                    Box(modifier = listModifier) {
                                        DesktopSongsList(
                                            songs = songs,
                                            sortBy = sortBy,
                                            sortReverse = sortReverse,
                                            playingSongId = playingSongId,
                                            isPlaying = isPlaying,
                                            strings = strings,
                                            onSongClick = { song, entries ->
                                                playQueue(
                                                    entries,
                                                    startIndex = entries
                                                        .indexOfFirst { it.id == song.id }
                                                        .coerceAtLeast(0),
                                                )
                                            },
                                        )
                                    }
                                }

                                DesktopTab.ALBUMS -> DesktopBrowseGrid(
                                    albums = albums,
                                    songs = songs,
                                    strings = strings,
                                    onOpen = { detail = DesktopDetail.Album(it) },
                                )

                                DesktopTab.ARTISTS -> DesktopArtistsGrid(
                                    artists = artists,
                                    songs = songs,
                                    strings = strings,
                                    onOpen = { detail = DesktopDetail.Artist(it) },
                                )

                                DesktopTab.GENRES -> DesktopGenresGrid(
                                    genres = genres,
                                    songs = songs,
                                    strings = strings,
                                    onOpen = { detail = DesktopDetail.Genre(it) },
                                )

                                DesktopTab.PLAYLISTS -> DesktopPlaylistsGrid(
                                    playlists = playlists,
                                    songsById = songsById,
                                    strings = strings,
                                    onCreate = { playlistAction = PlaylistAction.Create(emptyList()) },
                                    onImport = { playlistAction = PlaylistAction.Import },
                                    onOpen = {
                                        detail = DesktopDetail.Playlist(it.id, it.title)
                                    },
                                )

                                DesktopTab.FOLDERS -> DesktopFoldersGrid(
                                    folders = folders,
                                    songs = songs,
                                    strings = strings,
                                    onOpen = {
                                        detail = DesktopDetail.Folder(it.path.orEmpty(), it.name)
                                    },
                                )
                            }
                        }
                    }
                    val capsuleHidden = playerOpen || (browseTab == DesktopTab.FOR_YOU &&
                        !searchExpanded && detail == null && forYouNowPlayingVisible)
                    if (currentSong != null && !capsuleHidden) {
                        NowPlayingBar(
                            strings = strings,
                            song = currentSong,
                            isPlaying = isPlaying,
                            mode = playerMode,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            volume = volume,
                            artwork = { song, modifier ->
                                DesktopArtwork(Path.of(song.path), modifier)
                            },
                            onOpen = { openPlayer(BentoPlayerStage.COVER) },
                            onTogglePlay = { uiApp.playback.togglePlayPause() },
                            onCycleMode = ::cycleMode,
                            onPrevious = { uiApp.playback.skipToPrevious() },
                            onNext = { uiApp.playback.skipToNext() },
                            onVolume = uiApp.playback::setVolume,
                        )
                    }
                }
            }
            if (playerOpen && currentSong != null) {
                DesktopPlayerHost(
                    strings = strings,
                    song = currentSong,
                    source = "${strings.Queue} · ${queueIndex + 1} / ${queue.size}",
                    favorite = currentSong.id in favorites,
                    loadLyrics = uiApp.library::lyrics,
                    onToggleFavorite = { uiApp.library.toggleFavorite(currentSong.id) },
                    isPlaying = isPlaying,
                    mode = playerMode,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    volume = volume,
                    level = panel.level,
                    stage = panel.stage,
                    queueEntries = queueEntries,
                    onLevelChange = panel::changeLevel,
                    onStageChange = panel::showStage,
                    onClose = { playerOpen = false },
                    onCycleMode = ::cycleMode,
                    onPrevious = { uiApp.playback.skipToPrevious() },
                    onTogglePlay = { uiApp.playback.togglePlayPause() },
                    onNext = { uiApp.playback.skipToNext() },
                    onSeek = { uiApp.playback.seekTo(it) },
                    onVolume = uiApp.playback::setVolume,
                    onQueueEntryClick = { entry -> uiApp.playback.playAt(entry.position) },
                    onQueueEntryRemove = { entry ->
                        uiApp.playback.removeQueueItem(entry.position)
                    },
                    onClearUpNext = uiApp.playback::clearUpNext,
                    onSaveQueue = { playlistAction = PlaylistAction.Create(queue) },
                    timer = uiApp.playback.sleepTimer,
                )
            }
            if (showSettingsPage) {
                DesktopSettingsPage(
                    strings = strings,
                    themeMode = themeMode,
                    songCount = songs.size,
                    albumCount = albums.size,
                    totalDurationMs = songs.sumOf { it.durationMillis },
                    onBack = { showSettingsPage = false },
                    onOpenAppearance = { showSettings = true },
                    onOpenFolders = { showFolders = true },
                    onRescan = ::rescan,
                )
            }
            playlistAction?.let { action ->
                DesktopPlaylistDialogs(
                    action = action,
                    strings = strings,
                    library = uiApp.library,
                    root = libraryRoot,
                    songs = songsById,
                    onChange = { playlistAction = it },
                    onDeleted = { detail = null },
                )
            }
            if (showFolders) {
                DesktopFolderDialog(
                    strings = strings,
                    initial = libraryRoot,
                    onOpen = {
                        showFolders = false
                        detail = null
                        showSettingsPage = false
                        uiApp.session.load(it)
                    },
                    onDismiss = { showFolders = false },
                )
            }
            playbackFailure?.let { failure ->
                val message = when (failure.reason) {
                    PlaybackFailure.BackendUnavailable -> strings.LibVLCIsNotInstalled
                    PlaybackFailure.FileNotFound -> strings.FileNotFound
                    PlaybackFailure.Unreadable -> strings.FileIsNotReadable
                    PlaybackFailure.UnsupportedFormat -> strings.UnsupportedFormat
                    PlaybackFailure.PlaybackError -> strings.PlaybackFailed
                }
                BentoSheetDialog(
                    title = message,
                    onDismissRequest = uiApp.playback::dismissFailure,
                    actions = {
                        BentoSheetButton(strings.Done, uiApp.playback::dismissFailure, primary = true)
                    },
                ) {
                    failure.path?.let { Text(it.fileName.toString(), style = BentoTypography.body) }
                }
            }
            unavailable?.let { path ->
                BentoSheetDialog(
                    title = strings.FileIsNotReadable,
                    onDismissRequest = uiApp.session::dismissError,
                    actions = {
                        BentoSheetButton(strings.Cancel, uiApp.session::dismissError)
                        BentoSheetButton(strings.OpenFolder, {
                            uiApp.session.dismissError()
                            showFolders = true
                        }, primary = true)
                    },
                ) {
                    Text(path.toString(), style = BentoTypography.body)
                }
            }
            if (showSettings) {
                DesktopSettingsDialog(
                    strings = strings,
                    themeMode = themeMode,
                    colorScheme = colorScheme,
                    primaryHue = primaryHue,
                    onThemeMode = { uiApp.settings.setThemeMode(it) },
                    onColorScheme = { uiApp.settings.setColorScheme(it) },
                    onPrimaryHue = { uiApp.settings.setPrimaryHue(it) },
                    fontScale = fontScale,
                    contentScale = contentScale,
                    onFontScale = { uiApp.settings.setFontScale(it) },
                    onContentScale = { uiApp.settings.setContentScale(it) },
                    language = language,
                    systemLanguage = systemLocale.language,
                    onLanguage = { code ->
                        language = code
                        uiApp.settings.setLanguage(code)
                        Locale.setDefault(
                            when {
                                code == null -> systemLocale
                                else -> Locale.forLanguageTag(localeTag(code))
                            },
                        )
                    },
                    onDismiss = { showSettings = false },
                )
            }
        }
    }
}

@Composable
private fun DesktopAppTheme(
    strings: Strings,
    themeMode: BentoThemeMode,
    colorScheme: BentoColorScheme,
    primaryHue: BentoPrimaryHue,
    displayScale: DesktopDisplayScale,
    fontScale: Float,
    contentScale: Float,
    content: @Composable () -> Unit,
) {
    BentoTheme(
        mode = themeMode,
        scheme = colorScheme,
        hue = primaryHue,
    ) {
        val bentoColors = LocalBentoColors.current
        val baseDensity = LocalDensity.current
        val scaledDensity = remember(baseDensity, displayScale, fontScale, contentScale) {
            displayScale.density(baseDensity, contentScale, fontScale)
        }
        CompositionLocalProvider(
            LocalStrings provides strings,
            LocalContentColor provides bentoColors.fg,
            LocalDensity provides scaledDensity,
            LocalWindowInfo provides rememberScaledWindowInfo(scaledDensity),
            LocalBentoAppDensity provides scaledDensity,
        ) {
            // 基础文本和图标也从当前 Bento 配色取值。
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    primary = bentoColors.accent,
                    onPrimary = bentoColors.onAccent,
                    secondary = bentoColors.tonal,
                    onSecondary = bentoColors.onTonal,
                    background = bentoColors.bg,
                    onBackground = bentoColors.fg,
                    surface = bentoColors.surface,
                    onSurface = bentoColors.fg,
                    surfaceVariant = bentoColors.raised,
                    onSurfaceVariant = bentoColors.sub,
                    outline = bentoColors.line,
                ),
                content = content,
            )
        }
    }
}

@Composable
private fun DesktopSettingsDialog(
    strings: Strings,
    themeMode: BentoThemeMode,
    colorScheme: BentoColorScheme,
    primaryHue: BentoPrimaryHue,
    onThemeMode: (BentoThemeMode) -> Unit,
    onColorScheme: (BentoColorScheme) -> Unit,
    onPrimaryHue: (BentoPrimaryHue) -> Unit,
    fontScale: Float,
    contentScale: Float,
    onFontScale: (Float) -> Unit,
    onContentScale: (Float) -> Unit,
    language: String?,
    systemLanguage: String,
    onLanguage: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val languages = appearanceLanguageOptions(
        systemLanguageName = strings.SystemX(localeNativeName(systemLanguage)),
    ) { code ->
        Locale.forLanguageTag(localeTag(code)).getDisplayName(Locale.ENGLISH)
    }
    CompositionLocalProvider(LocalStrings provides strings) {
        BentoAppearanceSettingsSheet(
            strings = strings,
            onDismissRequest = onDismiss,
            languages = languages,
            selectedLanguage = language,
            onLanguageChange = onLanguage,
            fonts = emptyList(),
            selectedFont = null,
            onFontChange = {},
            fontScale = fontScale,
            onFontScaleChange = onFontScale,
            contentScale = contentScale,
            onContentScaleChange = onContentScale,
            themeMode = themeMode,
            onThemeModeChange = onThemeMode,
            colorScheme = colorScheme,
            onColorSchemeChange = onColorScheme,
            primaryHue = primaryHue,
            onPrimaryHueChange = onPrimaryHue,
        )
    }
}

private fun desktopSettingsPlacements(gridClass: BentoGridClass) = when (gridClass) {
    BentoGridClass.C4 -> listOf(
        BentoTilePlacement("theme", 1, 1, 4, 2),
        BentoTilePlacement("lib", 1, 3, 4, 1),
        BentoTilePlacement("appearance", 1, 4, 2, 1),
        BentoTilePlacement("folders", 3, 4, 2, 1),
        BentoTilePlacement("about", 1, 5, 4, 1),
    )

    BentoGridClass.C6 -> listOf(
        BentoTilePlacement("theme", 1, 1, 4, 2),
        BentoTilePlacement("lib", 5, 1, 2, 2),
        BentoTilePlacement("appearance", 1, 3, 2, 1),
        BentoTilePlacement("folders", 3, 3, 2, 1),
        BentoTilePlacement("about", 5, 3, 2, 1),
    )

    BentoGridClass.C8, BentoGridClass.SHORT -> listOf(
        BentoTilePlacement("theme", 1, 1, 4, 2),
        BentoTilePlacement("lib", 5, 1, 4, 2),
        BentoTilePlacement("appearance", 1, 3, 2, 1),
        BentoTilePlacement("folders", 3, 3, 2, 1),
        BentoTilePlacement("about", 5, 3, 4, 1),
    )

    BentoGridClass.C12 -> listOf(
        BentoTilePlacement("theme", 1, 1, 5, 2),
        BentoTilePlacement("lib", 6, 1, 7, 2),
        BentoTilePlacement("appearance", 1, 3, 3, 1),
        BentoTilePlacement("folders", 4, 3, 3, 1),
        BentoTilePlacement("about", 7, 3, 6, 1),
    )
}

private fun themeModeLabel(strings: Strings, mode: BentoThemeMode) = when (mode) {
    BentoThemeMode.SYSTEM -> strings.System
    BentoThemeMode.LIGHT -> strings.Light
    BentoThemeMode.DARK -> strings.Dark
    BentoThemeMode.BLACK -> strings.Black
}

@Composable
private fun DesktopSettingsPage(
    strings: Strings,
    themeMode: BentoThemeMode,
    songCount: Int,
    albumCount: Int,
    totalDurationMs: Long,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenFolders: () -> Unit,
    onRescan: () -> Unit,
) {
    val colors = LocalBentoColors.current
    CompositionLocalProvider(LocalStrings provides strings) {
        SettingsRootPage(
            windowClass = rememberBentoWindowClass(),
            strings = strings,
            shortcuts = listOf(
                SettingsShortcut(
                    key = "appearance",
                    icon = Icons.Rounded.Palette,
                    label = strings.Appearance,
                    summary = strings.AppearanceSettingsSummary,
                    onClick = onOpenAppearance,
                ),
                SettingsShortcut(
                    key = "folders",
                    icon = Icons.Rounded.Folder,
                    label = strings.LibraryFolders,
                    summary = strings.OpenFolder,
                    onClick = onOpenFolders,
                ),
            ),
            onBack = onBack,
            themeTile = { geometry ->
                BentoTile(
                    tone = BentoTileTone.PLAIN,
                    sizeClass = geometry.sizeClass,
                    onClick = onOpenAppearance,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            strings.Theme,
                            style = BentoTypography.secondary,
                            color = colors.sub,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            themeModeLabel(strings, themeMode),
                            style = BentoTypography.title,
                            color = colors.fg,
                        )
                        Text(
                            strings.Appearance,
                            style = BentoTypography.secondary,
                            color = colors.mutedText,
                        )
                    }
                }
            },
            libraryTile = { geometry ->
                ForYouLibraryStatTile(
                    geometry = geometry,
                    appFontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                    totalDurationMs = totalDurationMs,
                    songCount = songCount,
                    albumCount = albumCount,
                    strings = strings,
                    onRescan = onRescan,
                )
            },
            aboutTile = { geometry ->
                BentoTile(tone = BentoTileTone.PLAIN, sizeClass = geometry.sizeClass) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            strings.SymphonyDesktop,
                            style = BentoTypography.title,
                            color = colors.fg,
                        )
                        Text(
                            "Compose Desktop · VLCJ",
                            style = BentoTypography.secondary,
                            color = colors.sub,
                        )
                    }
                }
            },
            contributing = {},
            links = {},
            placements = ::desktopSettingsPlacements,
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg),
        )
    }
}

private val DesktopTab.icon: ImageVector
    get() = when (this) {
        DesktopTab.FOR_YOU -> Icons.Rounded.AutoAwesome
        DesktopTab.SONGS -> Icons.Rounded.MusicNote
        DesktopTab.ALBUMS -> Icons.Rounded.Album
        DesktopTab.ARTISTS -> Icons.Rounded.Person
        DesktopTab.GENRES -> Icons.Rounded.Sell
        DesktopTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
        DesktopTab.FOLDERS -> Icons.Rounded.Folder
    }

private fun DesktopTab.label(strings: Strings) = when (this) {
    DesktopTab.FOR_YOU -> strings.ForYou
    DesktopTab.SONGS -> strings.Songs
    DesktopTab.ALBUMS -> strings.Albums
    DesktopTab.ARTISTS -> strings.Artists
    DesktopTab.GENRES -> strings.Genres
    DesktopTab.PLAYLISTS -> strings.Playlists
    DesktopTab.FOLDERS -> strings.Folders
}

@Composable
private fun DesktopSongsList(
    songs: List<UiSong>,
    sortBy: UiSongSort,
    sortReverse: Boolean,
    playingSongId: String?,
    isPlaying: Boolean,
    strings: Strings,
    onSongClick: (UiSong, List<UiSong>) -> Unit,
) {
    val sorted = remember(songs, sortBy, sortReverse) { songs.sortedBento(sortBy, sortReverse) }
    val lettered = sortBy == UiSongSort.TITLE ||
        sortBy == UiSongSort.ARTIST ||
        sortBy == UiSongSort.ALBUM
    SongList(
        songs = sorted,
        playingSongId = playingSongId,
        isPlaying = isPlaying,
        durationText = { DurationUtils.formatMs(it.durationMillis) },
        moreContentDescription = strings.More,
        artwork = { song, modifier -> DesktopArtwork(Path.of(song.path), modifier) },
        lettered = lettered,
        showScrubber = lettered,
        sortKeyOf = { song ->
            when (sortBy) {
                UiSongSort.ARTIST -> song.artists.joinToString()
                UiSongSort.ALBUM -> song.album ?: ""
                else -> song.title
            }
        },
        onSongClick = { song -> onSongClick(song, sorted) },
    )
}

@Composable
private fun DesktopBrowseGrid(
    albums: List<io.github.zyrouge.symphony.ui.model.UiAlbum>,
    songs: List<UiSong>,
    strings: Strings,
    onOpen: (String) -> Unit,
) {
    val sorted = remember(albums) { albums.sortedBy { it.name.lowercase() } }
    BentoGroupedTileColumns(
        entries = sorted,
        entryHeightDp = { 260f },
        modifier = Modifier.fillMaxSize(),
    ) { album, _ ->
        DesktopBrowseCard(
            title = album.name,
            subtitle = listOf(
                strings.XSongs(album.trackCount.toString()),
                formatBentoDurationMinutes(album.durationMillis, strings),
            ).joinToString(" · "),
            round = false,
            artPath = remember(album.name, songs) {
                songs.firstOrNull { it.album == album.name }?.path?.let(Path::of)
            },
            onClick = { onOpen(album.name) },
        )
    }
}

@Composable
private fun DesktopArtistsGrid(
    artists: List<io.github.zyrouge.symphony.ui.model.UiArtist>,
    songs: List<UiSong>,
    strings: Strings,
    onOpen: (String) -> Unit,
) {
    val sorted = remember(artists) { artists.sortedBy { it.name.lowercase() } }
    BentoGroupedTileColumns(
        entries = sorted,
        entryHeightDp = { 260f },
        modifier = Modifier.fillMaxSize(),
    ) { artist, _ ->
        DesktopBrowseCard(
            title = artist.name,
            subtitle = listOf(
                strings.XAlbums(artist.albumCount.toString()),
                strings.XSongs(artist.trackCount.toString()),
            ).joinToString(" · "),
            round = true,
            artPath = remember(artist.name, songs) {
                songs.firstOrNull { it.artists.contains(artist.name) }?.path?.let(Path::of)
            },
            onClick = { onOpen(artist.name) },
        )
    }
}

@Composable
private fun DesktopGenresGrid(
    genres: List<io.github.zyrouge.symphony.ui.model.UiGenre>,
    songs: List<UiSong>,
    strings: Strings,
    onOpen: (String) -> Unit,
) {
    val sorted = remember(genres) { genres.sortedBy { it.name.lowercase() } }
    BentoGroupedTileColumns(
        entries = sorted,
        entryHeightDp = { 260f },
        modifier = Modifier.fillMaxSize(),
    ) { genre, _ ->
        DesktopBrowseCard(
            title = genre.name,
            subtitle = strings.XSongs(genre.trackCount.toString()),
            round = false,
            artPath = remember(genre.name, songs) {
                songs.firstOrNull { it.genres.contains(genre.name) }?.path?.let(Path::of)
            },
            onClick = { onOpen(genre.name) },
        )
    }
}

@Composable
private fun UiPlaylist.rememberSummary(songsById: Map<String, UiSong>) =
    remember(trackIds, songsById) { desktopSummary(songsById) }

@Composable
private fun DesktopPlaylistsGrid(
    playlists: List<UiPlaylist>,
    songsById: Map<String, UiSong>,
    strings: Strings,
    onCreate: () -> Unit,
    onImport: () -> Unit,
    onOpen: (UiPlaylist) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BentoSheetButton(label = strings.NewPlaylist, onClick = onCreate)
            BentoSheetButton(label = strings.ImportPlaylist, onClick = onImport)
        }
        val sorted = remember(playlists) { playlists.sortedBy { it.title.lowercase() } }
        BentoGroupedTileColumns(
            entries = sorted,
            entryHeightDp = { 180f },
            modifier = Modifier.fillMaxSize(),
        ) { playlist, _ ->
            val summary = playlist.rememberSummary(songsById)
            DesktopBrowseCard(
                title = playlist.title,
                subtitle = strings.XSongs(summary.countValue),
                round = false,
                height = 180.dp,
                artPath = summary.coverPath,
                onClick = { onOpen(playlist) },
            )
        }
    }
}

@Composable
private fun DesktopFoldersGrid(
    folders: List<UiMusicFolder>,
    songs: List<UiSong>,
    strings: Strings,
    onOpen: (UiMusicFolder) -> Unit,
) {
    val sorted = remember(folders) { folders.sortedBy { it.name.lowercase() } }
    BentoGroupedTileColumns(
        entries = sorted,
        entryHeightDp = { 260f },
        modifier = Modifier.fillMaxSize(),
    ) { folder, _ ->
        val prefix = folder.path.orEmpty().trimEnd('/') + "/"
        DesktopBrowseCard(
            title = folder.name,
            subtitle = strings.XSongs(
                songs.count { it.path.startsWith(prefix) }.toString(),
            ),
            round = false,
            artPath = remember(prefix, songs) {
                songs.firstOrNull { it.path.startsWith(prefix) }?.path?.let(Path::of)
            },
            onClick = { onOpen(folder) },
        )
    }
}

@Composable
private fun DesktopBrowseCard(
    title: String,
    subtitle: String,
    round: Boolean,
    artPath: Path?,
    onClick: () -> Unit,
    height: Dp = 240.dp,
) {
    BentoMediaCard(
        title = title,
        subtitle = subtitle,
        artwork = { modifier ->
            if (artPath != null) {
                DesktopArtwork(artPath, modifier)
            } else {
                BentoArtworkPlaceholder(modifier)
            }
        },
        onClick = onClick,
        round = round,
        height = height,
    )
}

@Composable
private fun DesktopCollectionDetail(
    detail: DesktopDetail,
    songsById: Map<String, UiSong>,
    playlists: List<UiPlaylist>,
    strings: Strings,
    playingQueue: List<String>,
    playingIndex: Int,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: (List<UiSong>) -> Unit,
    onShuffleAll: (List<UiSong>) -> Unit,
    onQueue: (List<UiSong>) -> Unit,
    onSongClick: (Int, List<UiSong>) -> Unit,
    onArtistClick: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onPlaylistAction: (PlaylistAction) -> Unit,
    onRemoveSong: (UiPlaylist, Int) -> Unit,
) {
    val playlist = remember(detail, playlists) {
        if (detail is DesktopDetail.Playlist) playlists.firstOrNull { it.id == detail.id } else null
    }
    val songs = remember(detail, songsById, playlist?.trackIds) {
        detailSongsOf(detail, songsById, playlist)
    }
    val displayedIds = remember(playlist, songs) {
        if (playlist == null) emptyList() else songs.map { it.id }
    }
    val coverPath = remember(detail, songs) {
        songs.firstOrNull()?.path?.let(Path::of)
    }
    val title = when (detail) {
        is DesktopDetail.Album -> detail.name
        is DesktopDetail.Artist -> detail.name
        is DesktopDetail.Genre -> detail.name
        is DesktopDetail.Folder -> detail.name
        is DesktopDetail.Playlist -> playlist?.title ?: detail.title
    }
    val label = when (detail) {
        is DesktopDetail.Album -> strings.Album
        is DesktopDetail.Artist -> strings.Artist
        is DesktopDetail.Genre -> strings.Genre
        is DesktopDetail.Folder -> strings.Folder
        is DesktopDetail.Playlist -> strings.Playlist
    }
    val genreNames = remember(songs) {
        songs.flatMap { it.genres }.distinct().sortedBy { it.lowercase() }
    }
    val artistNames = remember(songs) {
        songs.flatMap { it.artists }.distinct().sortedBy { it.lowercase() }
    }
    val sideTiles = buildList {
        when (detail) {
            is DesktopDetail.Album -> Unit

            is DesktopDetail.Folder -> Unit

            is DesktopDetail.Playlist -> Unit

            is DesktopDetail.Artist -> {
                if (genreNames.isNotEmpty()) {
                    add(
                        DetailSideTile(id = "genres", rowSpan = { 1 }) { geometry ->
                            DetailChipsTile(
                                label = strings.Genres,
                                chips = genreNames.map { genre ->
                                    DetailChip(genre) { onGenreClick(genre) }
                                },
                                geometry = geometry,
                            )
                        },
                    )
                }
            }

            is DesktopDetail.Genre -> {
                if (artistNames.isNotEmpty()) {
                    add(
                        DetailSideTile(id = "artists", leading = true, rowSpan = { 1 }) { geometry ->
                            DetailPeopleTile(
                                label = strings.Artists,
                                people = artistNames.map { name ->
                                    DetailPerson(
                                        name = name,
                                        artwork = { modifier ->
                                            val path = songsById.values
                                                .firstOrNull { it.artists.contains(name) }
                                                ?.path
                                                ?.let(Path::of)
                                            if (path != null) {
                                                DesktopArtwork(path, modifier)
                                            } else {
                                                BentoArtworkPlaceholder(modifier)
                                            }
                                        },
                                        onClick = { onArtistClick(name) },
                                    )
                                },
                                geometry = geometry,
                            )
                        },
                    )
                }
            }
        }
    }

    BentoCollectionPage(
        label = label,
        title = title,
        songs = songs,
        savedSongCount = playlist?.trackCount ?: songs.size,
        t = strings,
        onBack = onBack,
        emptyMessage = strings.DamnThisIsSoEmpty,
        cover = { geometry ->
            when {
                detail is DesktopDetail.Playlist && songs.isEmpty() -> {
                    DetailIconCoverTile(Icons.AutoMirrored.Rounded.QueueMusic, geometry)
                }

                detail is DesktopDetail.Playlist -> {
                    val artworks = List<@Composable (Modifier) -> Unit>(4) { index ->
                        val song = songs.getOrNull(index)
                        val slot: @Composable (Modifier) -> Unit = { modifier ->
                            if (song != null) {
                                DesktopArtwork(Path.of(song.path), modifier)
                            } else {
                                BentoArtworkPlaceholder(modifier)
                            }
                        }
                        slot
                    }
                    DetailMosaicCoverTile(geometry, artworks)
                }

                else -> DetailImageCoverTile(geometry) { modifier ->
                    if (coverPath != null) {
                        DesktopArtwork(coverPath, modifier)
                    } else {
                        BentoArtworkPlaceholder(modifier)
                    }
                }
            }
        },
        playingQueue = playingQueue,
        playingIndex = playingIndex,
        isPlaying = isPlaying,
        onPlayAll = { onPlayAll(songs) },
        onShuffle = { onShuffleAll(songs) },
        onQueue = { onQueue(songs) },
        onSongClick = { index -> onSongClick(index, songs) },
        rowDurationText = { DurationUtils.formatMs(it.durationMillis) },
        rowArtwork = { song, modifier -> DesktopArtwork(Path.of(song.path), modifier) },
        rowMenu = playlist?.let { value ->
            { index, expanded, dismiss ->
                BentoMenu(expanded = expanded, onDismissRequest = dismiss) {
                    BentoRemoveFromPlaylistMenuItem(strings) {
                        dismiss()
                        playlistSourceIndex(value.trackIds, displayedIds, index)?.let { onRemoveSong(value, it) }
                    }
                }
            }
        },
        sideTiles = sideTiles,
        onEditSongs = playlist?.let { value -> { onPlaylistAction(PlaylistAction.Manage(value)) } },
        trailingMenu = playlist?.let { value -> { DesktopPlaylistMenu(strings, value, onPlaylistAction) } },
    )
}

private fun detailSongsOf(
    detail: DesktopDetail,
    songsById: Map<String, UiSong>,
    playlist: UiPlaylist?,
): List<UiSong> = when (detail) {
    is DesktopDetail.Album -> songsById.values
        .filter { it.album == detail.name }
        .sortedWith(
            compareBy(
                { it.discNumber ?: 1 },
                { it.trackNumber ?: 0 },
                { it.title.lowercase() },
            ),
        )

    is DesktopDetail.Artist -> songsById.values
        .filter { it.artists.contains(detail.name) }
        .sortedWith(
            compareBy(
                { it.album.orEmpty().lowercase() },
                { it.trackNumber ?: 0 },
                { it.title.lowercase() },
            ),
        )

    is DesktopDetail.Genre -> songsById.values
        .filter { it.genres.contains(detail.name) }
        .sortedBy { it.title.lowercase() }

    is DesktopDetail.Folder -> songsById.values
        .filter { it.path.startsWith(detail.path.trimEnd('/') + "/") }
        .sortedBy { it.title.lowercase() }

    is DesktopDetail.Playlist -> playlist?.availableSongs(songsById)?.toList().orEmpty()
}

@Composable
internal fun DesktopHeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    BentoPlayerIconButton(
        icon = icon,
        label = label,
        size = BentoSizes.ICON_BUTTON.dp,
        iconSize = BentoSizes.ICON.dp,
        tint = LocalBentoColors.current.sub,
        onClick = onClick,
    )
}

/**
 * The shared search page for desktop: filter tiles in a side column on wide
 * windows (stacked compactly otherwise), then the shared results tile.
 */
@Composable
private fun DesktopSearchResults(
    strings: Strings,
    terms: String,
    onTermsChange: (String) -> Unit,
    focusRequester: androidx.compose.ui.focus.FocusRequester,
    sortBy: UiSongSort,
    sortReverse: Boolean,
    onSortByChange: (UiSongSort) -> Unit,
    onSortReverseChange: (Boolean) -> Unit,
    selectedFilter: BentoSearchFilter?,
    onFilterChange: (BentoSearchFilter?) -> Unit,
    selectedGenre: String?,
    onGenreChange: (String?) -> Unit,
    allSongs: List<UiSong>,
    favorites: Set<String>,
    playingSongId: String?,
    isPlaying: Boolean,
    nowMs: Long,
    onBack: () -> Unit,
    onPlayAll: (List<UiSong>) -> Unit,
    onShuffleAll: (List<UiSong>) -> Unit,
    onSongClick: (UiSong, List<UiSong>) -> Unit,
    onHitClick: (SearchHit) -> Unit,
) {
    val filterCounts = remember(allSongs, favorites, nowMs) {
        BentoSearchFilter.entries.associateWith { filter ->
            allSongs.count { filter.matches(it, favorites, nowMs) }
        }
    }
    val genres = remember(allSongs) {
        allSongs.flatMap { it.genres }.distinct().sortedBy { it.lowercase() }
    }
    val query = terms.trim()
    val results = remember(allSongs, favorites, query, selectedFilter, selectedGenre, sortBy, sortReverse, nowMs) {
        val filtered = allSongs.filter { song ->
            val matchesQuery = query.isEmpty() ||
                bentoSongMatchesQuery(song.title, song.artists, song.album, query)
            val matchesFilter = selectedFilter == null ||
                selectedFilter.matches(song, favorites, nowMs)
            val matchesGenre = selectedGenre == null || song.genres.contains(selectedGenre)
            matchesQuery && matchesFilter && matchesGenre
        }
        when (selectedFilter) {
            BentoSearchFilter.RECENTLY_ADDED ->
                filtered.sortedByDescending { it.dateModifiedMillis }

            else -> filtered.sortedBento(sortBy, sortReverse)
        }
    }
    val hits = if (query.isEmpty()) {
        emptyList()
    } else {
        buildList {
            allSongs.flatMap { it.artists }
                .distinct()
                .filter { bentoArtistNameMatchesQuery(it, query) }
                .sortedBy { it.lowercase() }
                .forEach { add(SearchHit("artist:$it", it, strings.Artist, true)) }
            allSongs.toUiAlbums()
                .filter { bentoAlbumMatchesQuery(it, query) }
                .forEach { add(SearchHit("album:${it.name}", it.name, strings.Album, false)) }
        }
    }

    fun pathOf(hit: SearchHit): Path? = when {
        hit.round -> allSongs.firstOrNull { it.artists.contains(hit.title) }
            ?.path
            ?.let(Path::of)

        else -> allSongs.firstOrNull { it.album == hit.title }
            ?.path
            ?.let(Path::of)
    }

    SearchPage(
        strings = strings,
        terms = terms,
        onTermsChange = onTermsChange,
        focusRequester = focusRequester,
        sortBy = sortBy,
        sortReverse = sortReverse,
        onSortByChange = onSortByChange,
        onSortReverseChange = onSortReverseChange,
        filterCounts = filterCounts,
        selectedFilter = selectedFilter,
        onFilterChange = onFilterChange,
        genreNames = genres,
        selectedGenre = selectedGenre,
        onGenreChange = onGenreChange,
        songs = results,
        hits = hits,
        ready = true,
        narrowed = query.isNotEmpty() || selectedFilter != null || selectedGenre != null,
        playingSongId = playingSongId,
        isPlaying = isPlaying,
        nowMs = nowMs,
        durationText = { DurationUtils.formatMs(it.durationMillis) },
        artwork = { song, modifier -> DesktopArtwork(Path.of(song.path), modifier) },
        hitArtwork = { hit, modifier ->
            val path = pathOf(hit)
            if (path != null) {
                DesktopArtwork(path, modifier)
            } else {
                BentoArtworkPlaceholder(modifier)
            }
        },
        onPlayAll = onPlayAll,
        onShuffleAll = onShuffleAll,
        onSongClick = { song -> onSongClick(song, results) },
        onHitClick = onHitClick,
        onBack = onBack,
    )
}
