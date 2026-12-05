package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.playback.MusicService

import androidx.compose.foundation.background
import com.sdw.music.player.ui.components.SDWTopBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import com.sdw.music.player.Song
import com.sdw.music.player.core.data.SongRepository
import com.sdw.music.player.R
import com.sdw.music.player.ui.components.AlphabetIndexBar
import com.sdw.music.player.ui.components.CountKind
import com.sdw.music.player.ui.components.CountText
import com.sdw.music.player.ui.components.DefaultCoverImage
import com.sdw.music.player.ui.components.SectionHeader
import com.sdw.music.player.ui.components.glassSurface
import com.sdw.music.player.ui.components.springPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.sdw.music.player.ui.animation.ListDetailKeys
import com.sdw.music.player.ui.animation.sharedCoverArt
import com.sdw.music.player.ui.theme.*
import com.sdw.music.player.ui.theme.SDWShape
import com.sdw.music.player.ui.theme.SDWSpace
import com.sdw.music.player.util.PinyinUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumListScreen(
    albums: List<Pair<String, List<Song>>>,
    onAlbumClick: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }

    // 搜索过滤（按专辑名）
    val filteredAlbums = remember(albums, searchQuery) {
        if (searchQuery.isBlank()) albums
        else albums.filter { (name, _) -> name.contains(searchQuery, ignoreCase = true) }
    }

    // Sort by pinyin, then group by first letter
    // 【V8.144】显式 Map 类型，避免 JDK21 下推导出 API35 专有类型（Android13 闪退）。
    val grouped: Map<String, List<Pair<String, List<Song>>>> = remember(filteredAlbums) {
        filteredAlbums.sortedBy { (name, _) -> name.lowercase() }
            .groupBy { PinyinUtils.getInitial(it.first).toString() }
            .toList().sortedBy { it.first }.toMap()
    }

    val indexLetters = remember(grouped) { grouped.keys.toList() }

    // Precompute flat item indices for scroll-to-letter
    val sectionIndices = remember(grouped) {
        val map = mutableMapOf<String, Int>()
        var idx = 0
        grouped.forEach { (letter, group) ->
            map[letter] = idx
            idx += 1 + group.size // header + items
        }
        map
    }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val activeLetter = remember { mutableStateOf(indexLetters.firstOrNull() ?: "#") }

    // Track visible section
    LaunchedEffect(gridState.firstVisibleItemIndex) {
        val visibleIdx = gridState.firstVisibleItemIndex
        // Walk backward to find the nearest visible section header
        for ((letter, headerIdx) in sectionIndices) {
            if (headerIdx <= visibleIdx) {
                activeLetter.value = letter
            } else break
        }
    }

    Scaffold(
        topBar = {
            SDWTopBar(
                title = {
                    if (isSearching) {
                        // [P2 · M3 Expressive] OutlinedTextField（描边式）→ TextField（容器式），
                        // 与主界面搜索框统一为半透明玻璃容器（描边框和顶栏 tonal 键互相干扰）。
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.songlist_search_placeholder), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                cursorColor = MaterialTheme.colorScheme.tertiary,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                    } else {
                        Text(stringResource(R.string.title_albums), color = MaterialTheme.colorScheme.onBackground)
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (isSearching) {
                        FilledTonalIconButton(onClick = { isSearching = false; searchQuery = "" }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Default.Close, stringResource(R.string.songlist_close_search))
                        }
                    } else {
                        FilledTonalIconButton(onClick = { isSearching = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Default.Search, stringResource(R.string.action_search))
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                state = gridState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = SDWSpace.GridInline,
                    vertical = 6.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(SDWSpace.GridGapH),
                verticalArrangement = Arrangement.spacedBy(SDWSpace.GridGapV)
            ) {
                grouped.forEach { (letter, group) ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(letter)
                    }
                    items(group, key = { it.first }) { (albumName, songs) ->
                        AlbumGridItem(
                            albumName = albumName,
                            songCount = songs.size,
                            coverUri = songs.firstOrNull()?.albumArtUri.orEmpty()
                        ) { onAlbumClick(albumName) }
                    }
                }
            }

            if (indexLetters.size > 1) {
                AlphabetIndexBar(
                    letters = indexLetters,
                    activeLetter = activeLetter.value,
                    onLetterTapped = { letter ->
                        activeLetter.value = letter
                        val targetIdx = sectionIndices[letter]
                        if (targetIdx != null) {
                            scope.launch { gridState.scrollToItem(targetIdx) }
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                )
            }
        }
    }
}

/**
 * 专辑网格卡。
 *
 * V8.118 接入统一设计语言：封面圆角与卡片同档（Row 16dp，不再上下各 12dp 的半吊子
 * 组合）、封面与卡片等宽不留缝、歌曲数走 CountText 资源（原先是硬编码英文 "$n songs"）。
 */
@Composable
private fun AlbumGridItem(
    albumName: String,
    songCount: Int,
    coverUri: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(SDWShape.Row)
    Column(
        modifier = Modifier.fillMaxWidth()
            .glassSurface(shape = shape, fillBoost = 0f)
            .springPress(interaction, pressedScale = 0.975f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                .sharedCoverArt(ListDetailKeys.albumArt(albumName), clipShape = ListDetailKeys.AlbumFlightShape)
        ) {
            // DefaultCoverImage underneath, actual cover on top
            DefaultCoverImage(
                songTitle = albumName,
                songArtist = "",
                modifier = Modifier.fillMaxSize(),
                shape = shape
            )
            if (SongRepository.hasRealCover(coverUri)) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(coverUri).size(480).crossfade(true).build(),
                    contentDescription = albumName,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(48.dp).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))))
            )
        }
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                albumName,
                style = itemTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            CountText(songCount, CountKind.SONGS)
        }
    }
}