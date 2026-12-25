package io.github.zyrouge.symphony.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.zyrouge.symphony.i18n.Strings
import io.github.zyrouge.symphony.ui.model.UiSong
import io.github.zyrouge.symphony.ui.theme.bento.BentoRadii
import io.github.zyrouge.symphony.ui.theme.bento.LocalBentoColors

/** 管理页和主搜索共用曲名、歌手和专辑匹配规则。已选项只影响排序，不绕过筛选。 */
internal fun playlistCandidates(
    songs: Collection<UiSong>,
    selected: Set<String>,
    terms: String,
): List<UiSong> {
    val query = terms.trim()
    val (included, others) = songs.asSequence()
        .filter { query.isEmpty() || bentoSongMatchesQuery(it.title, it.artists, it.album, query) }
        .partition { it.id in selected }
    return included + others
}

/** 封面由各端提供。只有确认后才提交编辑，取消时保留原顺序与重复歌曲。 */
@Composable
fun BentoManageSongsDialog(
    strings: Strings,
    selectedSongIds: List<String>,
    songs: Collection<UiSong>,
    formatDuration: (Long) -> String,
    artwork: @Composable (UiSong, Modifier) -> Unit,
    onDismiss: () -> Unit,
    errorMessage: String? = null,
    unavailableCount: Int = 0,
    onDone: (List<String>) -> Unit,
) {
    val nSelectedSongIds = remember(selectedSongIds) { selectedSongIds.toMutableStateList() }
    val countValue by remember(songs, nSelectedSongIds, unavailableCount) {
        val libraryIds = songs.mapTo(hashSetOf()) { it.id }
        derivedStateOf { playlistSelectionCountValue(nSelectedSongIds, libraryIds, unavailableCount) }
    }
    var terms by remember { mutableStateOf(TextFieldValue("")) }
    val initiallySelected = remember(selectedSongIds) { selectedSongIds.toHashSet() }
    val candidates = remember(songs, terms.text, initiallySelected) {
        playlistCandidates(songs, initiallySelected, terms.text)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(terms.text) { listState.scrollToItem(0) }

    BentoSheetDialog(
        title = strings.ManageSongs,
        subtitle = strings.XSongs(countValue),
        onDismissRequest = onDismiss,
        scrollable = false,
        tall = true,
        actions = {
            BentoSheetButton(
                label = strings.Cancel,
                onClick = onDismiss,
            )
            BentoSheetButton(
                label = strings.Done,
                primary = true,
                onClick = { onDone(nSelectedSongIds.toList()) },
            )
        },
    ) {
        BentoSheetTextField(
            value = terms,
            onValueChange = { terms = it },
            placeholder = strings.SearchYourMusic,
            leadingIcon = Icons.Rounded.Search,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        BentoSheetError(errorMessage)
        when {
            candidates.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                SubtleCaptionText(strings.DamnThisIsSoEmpty)
            }

            else -> LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .bentoScrollbar(listState, LocalBentoColors.current.muted),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(candidates, key = { it.id }) { song ->
                    BentoSheetCheckRow(
                        title = song.title,
                        subtitle = (song.artists.toList() + formatDuration(song.durationMillis))
                            .joinToString(" · "),
                        checked = nSelectedSongIds.contains(song.id),
                        onCheckedChange = { checked ->
                            when {
                                checked -> nSelectedSongIds.add(song.id)
                                else -> nSelectedSongIds.removeAll { it == song.id }
                            }
                        },
                        leading = {
                            artwork(
                                song,
                                Modifier.size(44.dp).clip(RoundedCornerShape(BentoRadii.SONG_ART_44.dp)),
                            )
                        },
                    )
                }
            }
        }
    }
}
