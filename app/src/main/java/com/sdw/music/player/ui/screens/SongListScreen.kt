package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.metadata.SongSpecReader
import com.sdw.music.player.core.library.SearchHistoryStore

import androidx.compose.animation.animateColorAsState
import com.sdw.music.player.ui.components.SDWTopBar
import com.sdw.music.player.ui.components.ImmersiveSystemBars
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.sdw.music.player.ui.components.NowPlayingBars
import com.sdw.music.player.ui.components.NowPlayingHalo
import com.sdw.music.player.ui.components.AmbientFlowBackground
import com.sdw.music.player.ui.components.glassSurface
import com.sdw.music.player.ui.components.springPress
import com.sdw.music.player.ui.components.ExpressiveWavyProgress
import com.sdw.music.player.ui.components.SDWAlertDialog
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import com.sdw.music.player.ui.theme.SDWShapes
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.sdw.music.player.R
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.compose.rememberAsyncImagePainter
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import androidx.compose.ui.res.painterResource
import com.sdw.music.player.ui.animation.SharedCoverState
import com.sdw.music.player.ui.animation.CoverPosition
import com.sdw.music.player.ui.animation.sharedCoverArt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.sdw.music.player.ui.components.DefaultCoverImage
import com.sdw.music.player.Song
import com.sdw.music.player.ui.theme.*
import com.kyant.backdrop.glassHighlight
import com.kyant.backdrop.glassInnerShadow
import com.kyant.backdrop.liquidGlassLens
import com.kyant.backdrop.internal.chain
import com.sdw.music.player.ui.theme.LocalWallpaperEffectiveLight
import androidx.media3.common.Player
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*

import com.sdw.music.player.ui.theme.WallpaperManager
import com.sdw.music.player.ui.components.AddToPlaylistSheet
import com.sdw.music.player.ui.components.BpmBadge
import com.sdw.music.player.ui.components.rememberDeviceTilt
import com.sdw.music.player.ui.components.rememberSharedCoverPainter


// V8.62/V8.63 - "Go to top" and "go to letter" must SNAP, never animate.
// LazyListState.animateScrollToItem() is not a jump: it walks the list in chained
// 2500dp springs and teleports only in 100-item hops, so it visibly crawls even
// over a short distance. scrollToItem() is the instant jump - always use it here.

/**
 * [2026-10-29 · M3 Expressive] 主界面顶栏统一键。
 *
 * 全站其它页顶栏用的都是 FilledTonalIconButton（带容器的 tonal 键），只有主界面是一排
 * "飘着的裸图标" —— 同一个 App 两套顶栏键语言，而且裸图标在玻璃背景上边界发虚。
 * 统一到这个组件后，容器形状走 IconButtonDefaults.shapes()（M3 Expressive 的 morphing
 * 形状），图标 20dp、容器默认 40dp —— 比裸 IconButton 的 48dp 触摸框还小一点，
 * 加了容器也不会让顶栏更挤。
 */
@Composable
private fun TopBarTonalIcon(
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(contentColor = contentColor)
    ) {
        Icon(imageVector, contentDescription, modifier = Modifier.size(20.dp))
    }
}

/**
 * V8.47 - Library sort menu: Title (A-Z) / Recently added / File name / Duration / Format.
 *
 * [2026-10-29 · M3 Expressive] DropdownMenu → ModalBottomSheet。
 * 旧实现是右上角垂下的一根窄长条：5 个选项挤成一列密集菜单，往下还压住两行歌名，
 * 而且是"点了才知道当前选的是哪个"。改成底部抽屉后：28dp 大圆角从底部滑出，行高
 * 拉到 56dp、正文 bodyLarge，选中项走 primaryContainer 实心底 + Check 图标，单选语义
 * 一眼可见，单手也够得着。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortMenuButton(
    sortMode: String,
    onSortModeChange: (String) -> Unit,
    tint: Color
) {
    var showSheet by remember { mutableStateOf(false) }
    // [2026-11-30 · M3E 层次] 排序是次要操作，降为轻量 IconButton；主入口「设置」保留实心 tonal。
    IconButton(onClick = { showSheet = true }) {
        Icon(Icons.Default.Sort, stringResource(R.string.songlist_sort_by), tint = tint)
    }
    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
            // [2026-12-01] 横屏沉浸式隐藏了状态栏，若沿用默认 systemBars insets，
            // dialog 窗口内容绘制区与触摸区会错位 → 选项看得到却点不动。归零 insets 修正。
            contentWindowInsets = { WindowInsets(0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    stringResource(R.string.songlist_sort_by),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                listOf(
                    "title" to R.string.songlist_sort_title,
                    "added" to R.string.songlist_sort_added,
                    "filename" to R.string.songlist_sort_filename,
                    "duration" to R.string.songlist_sort_duration,
                    // [2026-10-25] 用户要求增加按格式分类（FLAC/WAV/MP3 分组）
                    "format" to R.string.songlist_sort_format
                ).forEach { (mode, labelRes) ->
                    SheetOptionRow(
                        label = stringResource(labelRes),
                        icon = if (sortMode == mode) Icons.Default.Check else Icons.Default.Sort,
                        selected = sortMode == mode,
                        onClick = { showSheet = false; onSortModeChange(mode) }
                    )
                }
            }
        }
    }
}

/**
 * [2026-10-29 · M3 Expressive] 底部抽屉里的通用选项行。
 * 行高 56dp、正文 bodyLarge、圆角 20dp（SDWShapes.Row）——和全站玻璃行同一套圆角阶梯，
 * 不再是 DropdownMenuItem 那种又矮又密的"系统调试菜单"观感。
 */
@Composable
private fun SheetOptionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    iconTintUnselected: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = SDWShapes.Row,
        color = if (selected) cs.primaryContainer else Color.Transparent,
        contentColor = if (selected) cs.onPrimaryContainer else cs.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                null,
                tint = if (selected) cs.onPrimaryContainer else iconTintUnselected,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(16.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * [2026-10-25] 搜索历史面板（用户要求：搜索框点击后有搜索记录）。
 * 仅在搜索态且输入为空时显示。点条目回填搜索词；单条可删；一键清空。
 */
@Composable
private fun SearchHistoryPanel(
    history: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.search_history_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClearAll, enabled = history.isNotEmpty()) {
                Text(
                    stringResource(R.string.search_history_clear_all),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
        if (history.isEmpty()) {
            Text(
                stringResource(R.string.search_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 24.dp)
            )
        } else {
            history.forEach { q ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SDWShapes.Pill)
                        .clickable { onPick(q) }
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.History,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        q,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(onClick = { onRemove(q) }, modifier = Modifier.size(32.dp), shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.Default.Close,
                            stringResource(R.string.search_history_remove),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SongListScreen(
    songs: List<Song>,
    currentPlayingSong: Song?,
    isPlaying: Boolean,
    accentColor: Long,
    sharedCoverState: SharedCoverState? = null,
    miniCoverVisible: Boolean = true,
    deviceName: String = "",
    isTablet: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onSongClick: (Song) -> Unit,
    // [2026-10-25] 长按菜单「删除」：调用方走 VM（Android 11+ 弹系统确认框，旧版直接删）
    onDeleteSong: (Song) -> Unit = {},
    onNavigateToPlayer: () -> Unit,
    onNavigateToFolder: () -> Unit,
    onNavigateToPlaylist: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAlbum: () -> Unit = {},
    onNavigateToCoverFlow: () -> Unit = {},
    onNavigateToArtist: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onEnableLenient: () -> Unit = {},
    scanStatus: String = "idle",
    scanProgress: Float = 0f,
    // Tablet detail pane controls
    onPlay: () -> Unit = {},
    onPause: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onToggleEqualizer: () -> Unit = {},
    onShare: () -> Unit = {},
    // 【Lyrico 联动】长按歌曲菜单里的「用 Lyrico 编辑」入口
    onEditWithLyrico: (Song) -> Unit = {},
    onNavigateToLyrics: () -> Unit = {},
    eqEnabled: Boolean = false,
    shuffleEnabled: Boolean = false,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    isCurrentSongFavorite: Boolean = false,
    positionMs: androidx.compose.runtime.State<Long>,
    durationMs: androidx.compose.runtime.State<Long>
) {
    var searchQuery by remember { mutableStateOf("") }
    var longPressSong by remember { mutableStateOf<Song?>(null) }
    // [2026-10-25] 删除二次确认：长按菜单点「删除」后先弹框，确认才真删（不可恢复操作）
    var songToDelete by remember { mutableStateOf<Song?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    // [V8.77] 打开搜索时自动聚焦输入框 → 系统自动弹起输入法（不再需要用户手动点输入框）
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
        if (isSearching) {
            // 等一帧，确保 OutlinedTextField 已经进入组合再请求焦点
            kotlinx.coroutines.delay(80)
            runCatching { searchFocus.requestFocus() }
        }
    }
    var filterMode by remember { mutableStateOf("all") }
    // 【V8.205】封面取色降饱和：列表里的播放键/强调条跟播放页用同一套收敛口径。
    val activeColor = CoverTone.calm(
        if (accentColor != 0L) Color(accentColor) else MaterialTheme.colorScheme.primary
    )
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recentThreshold = System.currentTimeMillis() / 1000 - 7 * 24 * 3600

    // [2026-10-25] 搜索历史（用户要求：搜索框点击后有搜索记录）。
    // 内存列表 + SharedPreferences 双写；commitSearch 在「IME 搜索键 / 点结果 / 退出搜索」三处调用。
    val searchHistory = remember { mutableStateListOf<String>() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(isSearching) {
        if (isSearching && searchHistory.isEmpty()) {
            searchHistory.addAll(SearchHistoryStore.load(context))
        }
    }
    fun commitSearch(q: String) {
        val query = q.trim()
        if (query.isBlank()) return
        SearchHistoryStore.add(context, query)
        val dedup = searchHistory.distinctBy { it.lowercase() }.toMutableList()
        dedup.removeAll { it.equals(query, ignoreCase = true) }
        dedup.add(0, query)
        val capped = dedup.take(SearchHistoryStore.MAX)
        searchHistory.clear()
        searchHistory.addAll(capped)
    }

    // [V8.47] Library sort mode: title / added / filename / duration (persisted)
    val sortPrefs = remember { context.getSharedPreferences("sdw_music_prefs", android.content.Context.MODE_PRIVATE) }
    var sortMode by remember { mutableStateOf(sortPrefs.getString("songlist_sort_mode", "title") ?: "title") }
    fun setSortMode(m: String) {
        sortMode = m
        sortPrefs.edit().putString("songlist_sort_mode", m).apply()
    }
    val alphabetical = sortMode == "title"

    // Filter songs by search + filter mode, then apply the library sort mode
    val displayedSongs = remember(songs, searchQuery, filterMode, sortMode) {
        val base = if (searchQuery.isBlank()) songs
        else songs.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artist.contains(searchQuery, ignoreCase = true) ||
            it.album.contains(searchQuery, ignoreCase = true)
        }
        val filtered = when (filterMode) {
            "hires" -> base.filter { it.format.uppercase() in setOf("FLAC", "WAV", "DSD", "ALAC", "AIFF", "APE", "WAVPACK") }
            "recent" -> base.filter { it.lastPlayedAt > recentThreshold }
            "favorites" -> base.filter { it.isFavorite }
            else -> base
        }
        when (sortMode) {
            // MediaStore DATE_ADDED (falls back to file lastModified), newest first
            "added" -> filtered.sortedWith(
                compareByDescending<Song> { it.dateAdded }.thenBy { it.title.lowercase() })
            // MediaStore gives content:// URIs as `path`; only `filePath` is a real file
            // path, and it can be empty for SAF-scanned songs -> fall back to the title.
            "filename" -> filtered.sortedBy {
                val fp = it.filePath
                if (fp.isEmpty()) it.title.lowercase()
                else fp.substringAfterLast('/').lowercase()
            }
            "duration" -> filtered.sortedWith(
                compareByDescending<Song> { it.duration }.thenBy { it.title.lowercase() })
            // [2026-10-25] 按格式分组：FLAC/WAV/MP3 各自聚在一起，组内按标题
            "format" -> filtered.sortedWith(
                compareBy<Song> { it.format.uppercase() }.thenBy { it.title.lowercase() })
            else -> filtered.sortedBy { it.title.lowercase() }
        }
    }

    // Count Hi-Res songs (FLAC / WAV / DSD)
    val hiresCount = remember(songs) { songs.count { it.format.uppercase() in setOf("FLAC", "WAV", "DSD", "ALAC") } }
    // Count recent (added within 7 days)
        val recentCount = remember(songs) { songs.count { it.lastPlayedAt > recentThreshold } }
    // Count favorites
    val favoriteCount = remember(songs) { songs.count { it.isFavorite } }
    // [V8.57] Honest "a scan is running" predicate. scanProgress sits at 1f once a scan
    // COMPLETES, so the old "scanProgress > 0f" test stayed true forever after the first
    // scan and made an empty FILTER render the full-screen "Scanning…" copy.
    val isScanningNow = scanStatus.startsWith("scanning") || (scanProgress > 0f && scanProgress < 1f)

    // Group by first char (A-Z + #). [V8.47] Only the title sort is alphabetical; other
    // modes use one unlabeled group ('*') so the headers/intent index stay consistent.
    // 【V8.144】显式标注 Map 类型：否则 A 分支 SortedMap 与 B 分支 LinkedHashMap 的
    // 最小上界在 JDK21 下会推导成 java.util.SequencedMap（仅 API35 存在），
    // Android 13 上启动即 NoClassDefFoundError 闪退。
    val groupedSongs: Map<Char, List<Song>> = remember(displayedSongs, alphabetical) {
        if (alphabetical) {
            displayedSongs.groupBy { song ->
                val c = song.title.firstOrNull()?.uppercase()?.firstOrNull() ?: '#'
                if (c in 'A'..'Z') c else '#'
            }.toList().sortedBy { it.first }.toMap()
        } else {
            mapOf<Char, List<Song>>('*' to displayedSongs)
        }
    }
    val alphabet = ('A'..'Z').toList() + '#'
    val listState = rememberLazyListState()
    // [2026-11-30 · M3E] A-Z 索引拖动时浮出的大字母气泡；null = 不在拖动、不显示。
    var dragLetter by remember { mutableStateOf<Char?>(null) }
    // [2026-11-30 · M3E] 列表是否在滚动（用于筛选胶囊折叠）：第一项可见且无偏移 = 顶部。
    // 用 derivedStateOf 只在滚动跨越阈值时重组，不逐帧重组。
    val listScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }
    // [V8.76] 顶部标题随滚动折叠吸顶（下滑时标题平滑缩小并吸顶，腾出纵向空间）
    val topBarScroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val groupFirstIndices = remember(groupedSongs) {
        val map = mutableMapOf<Char, Int>()
        var idx = 0
        groupedSongs.forEach { (letter, songsInGroup) ->
            map[letter] = idx
            idx += songsInGroup.size + 1 // +1 for header
        }
        map
    }

    // Track current visible group from scroll position
    val currentGroupLetter by remember {
        derivedStateOf {
            val visibleIdx = listState.firstVisibleItemIndex
            var best: Char = alphabet.firstOrNull() ?: 'A'
            groupFirstIndices.forEach { (letter, startIdx) ->
                if (startIdx <= visibleIdx) best = letter
            }
            best
        }
    }

    // Tablet detail pane visibility — dismissible via back arrow
    var detailPaneVisible by remember { mutableStateOf(currentPlayingSong != null) }
    // Auto-show detail pane when a new song starts playing
    LaunchedEffect(currentPlayingSong?.id) {
        if (currentPlayingSong != null) detailPaneVisible = true
    }

    if (isTablet && detailPaneVisible && currentPlayingSong != null) {
        // System back in tablet TwoPane: dismiss detail pane instead of minimizing
        BackHandler { detailPaneVisible = false }
        // [V8.77] 平板：搜索态下返回键先退出搜索（组合更晚 → 优先级更高）
        BackHandler(enabled = isSearching) {
            // [2026-10-25] 返回退出搜索时同样记历史
            commitSearch(searchQuery)
            isSearching = false
            searchQuery = ""
        }

        // === Tablet Master-Detail Layout ===
        // [2026-12-01] 横屏双栏进入沉浸式：隐藏系统状态栏做真全屏。项目已有引用计数组件，
        // 退出横屏/切到别的页面会自动恢复，不会和播放页/全屏歌词/底部面板的状态栏控制冲突。
        ImmersiveSystemBars()
        // [V8.99] The navigation-bar inset is consumed here, at the page root. This screen is the
        // only top-level screen built WITHOUT a Scaffold, so nothing was insetting the
        // gesture / 3-button navigation bar and bottom-anchored content sat underneath it.
        Box(modifier = Modifier.fillMaxSize()) {
            // [氛围背景] 同手机分支：封面取色色斑漂移，垫在双栏之下
            AmbientFlowBackground(currentSong = currentPlayingSong)
            Row(
                modifier = Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .navigationBarsPadding()
            ) {
            // Left: Song list + top bar (60%)
            // [2026-10-31] 去掉原本铺满整列的半透明「淡色框」：它无圆角、贴着屏幕边缘、与右侧
            // 详情面板（16dp 外框）边距不对齐，观感割裂。改为与右栏同套 16dp 外框边距，
            // 让列表卡片直接浮在氛围背景上（与手机端一致），由内部圆角玻璃卡片承担分区。
            Column(
                modifier = Modifier
                    .weight(0.6f)
                    .fillMaxHeight()
                    .padding(16.dp)
            ) {
                // === Top App Bar (compact for tablet left pane) ===
                SDWTopBar(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    title = {
                        if (isSearching) {
                            // [M3 Expressive · 容器式搜索框] OutlinedTextField → TextField（filled 容器、无边框、surfaceContainerHighest 底色）
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(stringResource(R.string.songlist_search_placeholder), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                                colors = TextFieldDefaults.colors(
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    cursorColor = MaterialTheme.colorScheme.tertiary,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.brand_name), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(R.string.songlist_song_count, songs.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        // [2026-11-30] 横屏顶栏与竖屏统一：排序(轻量)+更多(轻量)+设置(tonal) 三键。
                        // 横屏特有的关闭详情/搜索/刷新/歌单等全部收进「更多」底部菜单，
                        // 与竖屏同一套按键语言，左栏不再有 6 个等权实心圆。
                        if (isSearching) {
                            TopBarTonalIcon(
                                onClick = { commitSearch(searchQuery); isSearching = false; searchQuery = "" },
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.songlist_close_search),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            SortMenuButton(
                                sortMode = sortMode,
                                onSortModeChange = { setSortMode(it) },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            var tabletMoreSheet by remember { mutableStateOf(false) }
                            IconButton(onClick = { tabletMoreSheet = true }) {
                                Icon(Icons.Default.MoreVert, stringResource(R.string.action_more))
                            }
                            if (tabletMoreSheet) {
                                ModalBottomSheet(
                                    onDismissRequest = { tabletMoreSheet = false },
                                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                                    contentWindowInsets = { WindowInsets(0) }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            // [2026-12-01] 横屏高度小，菜单项多会超出屏幕；加滚动保证所有项可达，
                                            // 不再出现「文件夹」等靠后选项被裁掉看不到的问题。
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 20.dp, vertical = 8.dp)
                                            .padding(bottom = 16.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.action_more),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(bottom = 12.dp)
                                        )
                                        SheetOptionRow(label = stringResource(R.string.action_search), icon = Icons.Default.Search, selected = false, onClick = { tabletMoreSheet = false; isSearching = true })
                                        SheetOptionRow(label = stringResource(R.string.action_refresh), icon = Icons.Default.Refresh, selected = false, onClick = { tabletMoreSheet = false; onRefresh() })
                                        SheetOptionRow(label = stringResource(R.string.title_playlists), icon = Icons.AutoMirrored.Filled.QueueMusic, selected = false, onClick = { tabletMoreSheet = false; onNavigateToPlaylist() })
                                        SheetOptionRow(label = stringResource(R.string.title_albums), icon = Icons.Default.Album, selected = false, onClick = { tabletMoreSheet = false; onNavigateToAlbum() })
                                        SheetOptionRow(label = stringResource(R.string.title_folders), icon = Icons.Default.Folder, selected = false, onClick = { tabletMoreSheet = false; onNavigateToFolder() })
                                        SheetOptionRow(label = stringResource(R.string.title_artists), icon = Icons.Default.Person, selected = false, onClick = { tabletMoreSheet = false; onNavigateToArtist() })
                                        SheetOptionRow(label = stringResource(R.string.cover_flow), icon = Icons.Default.ViewCarousel, selected = false, onClick = { tabletMoreSheet = false; onNavigateToCoverFlow() })
                                        SheetOptionRow(label = stringResource(R.string.songlist_close_details), icon = Icons.Default.Close, selected = false, onClick = { tabletMoreSheet = false; detailPaneVisible = false })
                                    }
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onNavigateToSettings,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(Icons.Default.Settings, stringResource(R.string.action_settings))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )

                // === Smart Tiles ===
                if (!isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // [2026-11-30 横屏瘦身] pill=true 单行文字胶囊（52dp）替代纵向图标块（56dp），
                        // 左栏更矮、标签更明确；选中态仍是主色实心块（见 SmartTile）。
                        SmartTile(stringResource(R.string.songlist_tile_all), "${songs.size}", Icons.Default.MusicNote, MaterialTheme.colorScheme.primary, isSelected = filterMode == "all" || (filterMode != "hires" && filterMode != "recent" && filterMode != "favorites"), pill = true, onClick = { filterMode = "all"; searchQuery = "" })
                        SmartTile(stringResource(R.string.songlist_tile_hires), "$hiresCount", Icons.Default.HighQuality, MaterialTheme.colorScheme.primary, isSelected = filterMode == "hires", pill = true, onClick = { filterMode = "hires"; searchQuery = "" })
                        SmartTile(stringResource(R.string.songlist_tile_recent), "$recentCount", Icons.Default.Schedule, MaterialTheme.colorScheme.secondary, isSelected = filterMode == "recent", pill = true, onClick = { filterMode = "recent" })
                        SmartTile(stringResource(R.string.songlist_tile_favorites), "$favoriteCount", Icons.Default.Favorite, MaterialTheme.colorScheme.error, isSelected = filterMode == "favorites", pill = true, onClick = { filterMode = "favorites" })
                    }
                }

                if (displayedSongs.isEmpty()) {
                    LibraryEmptyState(
                        filterMode = filterMode,
                        isScanning = isScanningNow,
                        onRefresh = onRefresh,
                        onEnableLenient = onEnableLenient,
                        onClearFilter = { filterMode = "all"; searchQuery = "" }
                    )
                } else {
                    TabletSongListContent(
                        songs = displayedSongs,
                        groupedSongs = groupedSongs,
                        alphabet = alphabet,
                        groupFirstIndices = groupFirstIndices,
                        currentGroupLetter = currentGroupLetter,
                        listState = listState,
                        currentPlayingSong = currentPlayingSong,
                        isPlaying = isPlaying,
                        activeColor = activeColor,
                        onSongClick = { song ->
                            detailPaneVisible = true
                            onSongClick(song)
                        },
                        onLongClick = { song -> longPressSong = song },
                        sortMode = sortMode,
                        scope = scope
                    )
                }
            }

            // Right: Now Playing detail (40%) — full player controls
            TabletPlayerDetailPanel(
                currentPlayingSong = currentPlayingSong,
                isPlaying = isPlaying,
                accentColor = activeColor,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                eqEnabled = eqEnabled,
                isCurrentSongFavorite = isCurrentSongFavorite,
                onPlay = onPlay,
                onPause = onPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeekTo = onSeekTo,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onToggleFavorite = onToggleFavorite,
                onToggleEqualizer = onToggleEqualizer,
                onShare = onShare,
                onNavigateToLyrics = onNavigateToLyrics,
                onNavigateToPlayer = onNavigateToPlayer,
                positionMs = positionMs,
                durationMs = durationMs,
                modifier = Modifier.weight(0.4f).fillMaxHeight().padding(16.dp)
            )
            }
        }
    } else {
        // [V8.99] Same inset as the tablet branch. Without it the mini player (aligned
        // BottomCenter in this Box) is overlapped by the 3-button navigation bar, and the
        // list's bottom padding is measured from the wrong edge too.
        // [V8.111] 真·背景模糊（API 31+ RenderEffect）：把列表内容录进一块 GraphicsLayer，
        // 迷你播放条把它裁成胶囊、平移对齐后贴出 = 透过毛玻璃看列表的真模糊。
        // minSdk 24：低版本 backdropLayer 传 null，条子保持原有便携玻璃，行为与旧版一致。
        val realBlurSupported = android.os.Build.VERSION.SDK_INT >= 31
        val backdropLayer = rememberGraphicsLayer()
        // 【液态玻璃】胶囊尺寸模糊层：把全屏 backdropLayer 平移 -miniShift 录下迷你条正后方的列表，
        // 喂给 Kyant Backdrop 的 lens 折射（liquidGlassLens），得到真·液态玻璃而非便携玻璃。
        // 仅 API31+ 才有真模糊，低版本传 null 走原便携玻璃。
        val capsuleLayer = if (realBlurSupported) rememberGraphicsLayer() else null
        // 【性能修复】全屏 BlurEffect 图层只在「列表内容真变了」时重录，
        // 不再被正在播放行的 60fps 无限动画（光晕呼吸 / 跳动条）每帧触发整列重模糊。
        // 否则空闲时 GPU 常驻 ~39%，飞回列表的转场动画抢不到预算而掉帧。
        // 用 AtomicBoolean 而非 State：在 draw 阶段读改写不会触发重组，避免重录→重组→再重录的死循环。
        val backdropDirty = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
        LaunchedEffect(listState) {
            snapshotFlow {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }.distinctUntilChanged().collect { backdropDirty.set(true) }
        }
        LaunchedEffect(currentPlayingSong) { backdropDirty.set(true) }
        // 【性能修复·转场】共享元素飞行（进/出播放页）期间冻结列表的 60fps 无限动画，
        // 否则正在播放行的光晕呼吸 + 跳动条会驱动整列每帧重绘，与飞行动画抢 GPU 致顿挫。
        // coverAnimating 翻转只在转场起止两次触发重组（替代持续 60fps 重绘）。
        val coverAnimating = sharedCoverState?.isAnimating == true
        LaunchedEffect(sharedCoverState?.isAnimating) {
            // 转场结束后刷新一次全屏模糊，覆盖转场期间可能的列表滚动/在播行变化。
            if (sharedCoverState?.isAnimating != true) backdropDirty.set(true)
        }
        val blurRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }
        if (realBlurSupported) {
            SideEffect {
                // 【V9.02 性能】转场（飞入/飞出播放页）期间冻结全屏模糊：返回时播放页整页
                // scaleOut+fadeOut 转场与列表模糊同时渲染会超出弱 GPU 帧预算，导致飞回动画掉帧。
                // 转场中直接画已录好的清晰图层（省掉每帧全屏 22dp 高斯模糊）；coverAnimating
                // 翻转触发一次重组即恢复模糊。转场时迷你条本就被播放页盖住，几乎不可见，无感。
                backdropLayer.renderEffect = if (coverAnimating) null
                    else BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
                backdropLayer.compositingStrategy = CompositingStrategy.Offscreen
            }
        }
        var backdropContainerOrigin by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .navigationBarsPadding()
                .onGloballyPositioned { coords -> backdropContainerOrigin = coords.positionInRoot() }
        ) {
            // [氛围背景] 封面 Palette 取色 → 3 个 RadialGradient 色斑缓慢漂移（RawS RawFlowBackground 同款）。
            // 垫在列表与迷你条之下：取色走 MemoryManager 缓存 + 后台线程，组合阶段零解码；
            // 页面退后台自动冻结漂移。无在播歌曲时不组合，零开销。
            AmbientFlowBackground(currentSong = currentPlayingSong)
        // [V8.77] 搜索态下系统返回键先退出搜索回到主界面，而不是把 App 最小化。
        // 位置放在平板详情面板的 BackHandler 之后，组合更晚 → 优先级更高，
        // 保证「搜索 + 详情面板同时开着」时先关搜索。非搜索态不拦截，保留系统默认行为。
        BackHandler(enabled = isSearching) {
            // [2026-10-25] 返回退出搜索时同样记历史
            commitSearch(searchQuery)
            isSearching = false
            searchQuery = ""
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(topBarScroll.nestedScrollConnection)
                .then(
                    // [V8.111] 只在迷你条可见（有正在播放的歌）时录，无歌时零开销。
                    if (realBlurSupported && currentPlayingSong != null) Modifier.drawWithContent {
                        if (backdropDirty.get()) {
                            val contentScope = this
                            backdropLayer.record { contentScope.drawContent() }
                            backdropDirty.set(false)
                        }
                        drawContent()
                    } else Modifier
                )
        ) {
            // === Top App Bar ===
            SDWTopBar(
                modifier = Modifier.padding(horizontal = 12.dp),
                title = {
                    if (isSearching) {
                        // [M3 Expressive · 容器式搜索框] OutlinedTextField → TextField（filled 容器、无边框、surfaceContainerHighest 底色）
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_songs), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                            // [2026-10-25] 软键盘「搜索」键：落一条历史 + 收键盘看结果
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                commitSearch(searchQuery)
                                focusManager.clearFocus()
                            }),
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                cursorColor = MaterialTheme.colorScheme.tertiary,
                                // [2026-10-29] 搜索框也走玻璃：实色容器在浅色分支下是一块"白条"，
                                // 与卡片/胶囊抢视觉重点。降成半透明玻璃容器 + 主题描边。
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // [V8.76] 折叠式标题：下滑时字号/不透明度随折叠进度收缩，标题吸顶变紧凑，
                            // 释放纵向空间。100% 展开时仍是原来的大标题观感。
                            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                            val baseFontSize = when {
                                cfg.screenWidthDp < 400 -> 28.sp
                                cfg.screenWidthDp < 600 -> 32.sp
                                else -> 34.sp
                            }
                            val collapse = topBarScroll.state.collapsedFraction
                            val titleFontSize = baseFontSize * (1f - 0.22f * collapse)
                            Text(
                                stringResource(R.string.brand_name),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                                fontSize = titleFontSize,
                                lineHeight = titleFontSize * 1.1f,
                                letterSpacing = (-0.5).sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(
                                    alpha = 1f - 0.25f * collapse
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (isSearching) {
                        TopBarTonalIcon(
                            onClick = {
                                // [2026-10-25] 退出搜索时把本次关键词记进历史
                                commitSearch(searchQuery)
                                isSearching = false; searchQuery = ""
                            },
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.songlist_close_search),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        // [2026-11-30 · M3E 层次] 顶栏主次分明：
                        // 设置=主入口保留 FilledTonal 实心容器；排序/更多降为轻量透明 IconButton，
                        // 三个一样的实心圆看起来像一排等权按钮、没有重点。
                        SortMenuButton(
                            sortMode = sortMode,
                            onSortModeChange = { setSortMode(it) },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // [fix] 顶部入口收进「更多」菜单，避免 7 个图标把标题空间挤光导致应用名被遮挡
                        // [2026-10-29 · M3 Expressive] DropdownMenu → ModalBottomSheet：
                        // 旧实现还得靠 offset = DpOffset(x = -80.dp) 手动往左挪才不出屏，
                        // 5 项挤成窄长条。改成底部抽屉，行高 56dp、单手可达。
                        var showMoreSheet by remember { mutableStateOf(false) }
                        IconButton(onClick = { showMoreSheet = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.action_more))
                        }
                        if (showMoreSheet) {
                            ModalBottomSheet(
                                onDismissRequest = { showMoreSheet = false },
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                                contentWindowInsets = { WindowInsets(0) }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        // [2026-12-01] 同上：小屏/大面积字体时也能滚动到全部菜单项。
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                        .padding(bottom = 16.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.action_more),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.action_refresh),
                                        icon = Icons.Default.Refresh,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onRefresh() }
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.title_playlists),
                                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onNavigateToPlaylist() }
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.title_albums),
                                        icon = Icons.Default.Album,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onNavigateToAlbum() }
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.cover_flow),
                                        icon = Icons.Default.ViewCarousel,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onNavigateToCoverFlow() }
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.title_artists),
                                        icon = Icons.Default.Person,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onNavigateToArtist() }
                                    )
                                    SheetOptionRow(
                                        label = stringResource(R.string.title_folders),
                                        icon = Icons.Default.Folder,
                                        selected = false,
                                        onClick = { showMoreSheet = false; onNavigateToFolder() }
                                    )
                                }
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onNavigateToSettings,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(Icons.Default.Settings, stringResource(R.string.action_settings))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                scrollBehavior = topBarScroll
            )

            // [V8.76] 常驻胶囊搜索栏：搜索从图标行移到这里，点一下展开输入，吞吐更快，
            // 顶部图标从 4 个收到 3 个。搜索激活时胶囊变成输入框（原有逻辑不变）。
            //
            // [2026-10-28] 与状态栏留呼吸感：顶栏折叠时这个胶囊会被顶到状态栏下沿，
            // 「Search…」二字几乎贴住时间/挖孔。按顶栏折叠进度补回一段状态栏高度的
            // 间距；顶栏展开时也给 8dp 固定呼吸位（状态栏离得更远，多一点无妨）。
            val statusBarHeight = with(LocalDensity.current) { WindowInsets.statusBars.getBottom(this).toDp() }
            val searchTopGap = maxOf(statusBarHeight * topBarScroll.state.collapsedFraction, 8.dp)
            if (!isSearching) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp + searchTopGap, bottom = 2.dp)
                        .clip(SDWShapes.Pill)
                        // [2026-10-25] 用户要求搜索框更透：0.55→0.25，让氛围背景透出来
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), SDWShapes.Pill)
                        .clickable { isSearching = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.songlist_search_placeholder),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    // [V8.77] 删掉右侧的麦克风与 MoreVert：两个都是纯装饰、没有 clickable，
                    // 麦克风尤其误导（语音搜索并未实现）。
                }
            }

            // === Smart Tiles ===
            // [2026-11-30 · M3E 滚动感知] 列表滚离顶部时收起筛选胶囊，把纵向空间还给内容；
            // 手指滑回顶部（listScrolled=false）自动展开。搜索态始终显示。
            // 用 expand/shrink + fade：高度动画避免列表内容瞬间跳位。
            AnimatedVisibility(
                visible = !isSearching && !listScrolled,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(140))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    // [V8.77] 等分占满一行，去掉横向滚动：原来固定 112dp + horizontalScroll
                    // 会让第 4 颗胶囊半露在右边缘，用户不接受半露。
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // [V8.78] 等分占满一行、不滚动，且保留文字标签。
                    // pill = true 决定用「文字 + 数字」的单行胶囊形态（V8.77 曾误删 pill
                    // 导致四个胶囊的文字全部消失，只剩图标和数字）。
                    SmartTile(stringResource(R.string.songlist_tile_all), "${songs.size}", Icons.Default.MusicNote, MaterialTheme.colorScheme.primary, isSelected = filterMode == "all" || (filterMode != "hires" && filterMode != "recent" && filterMode != "favorites"), pill = true, onClick = { filterMode = "all"; searchQuery = "" })
                    SmartTile(stringResource(R.string.songlist_tile_hires), "$hiresCount", Icons.Default.HighQuality, MaterialTheme.colorScheme.primary, isSelected = filterMode == "hires", pill = true, onClick = { filterMode = "hires"; searchQuery = "" })
                    SmartTile(stringResource(R.string.songlist_tile_recent), "$recentCount", Icons.Default.Schedule, MaterialTheme.colorScheme.secondary, isSelected = filterMode == "recent", pill = true, onClick = { filterMode = "recent" })
                    SmartTile(stringResource(R.string.songlist_tile_favorites), "$favoriteCount", Icons.Default.Favorite, MaterialTheme.colorScheme.error, isSelected = filterMode == "favorites", pill = true, onClick = { filterMode = "favorites" })
                }
            }

            // === [2026-10-25] 搜索历史面板：搜索态且输入为空时占据 Smart Tiles 的位置 ===
            if (isSearching && searchQuery.isBlank()) {
                SearchHistoryPanel(
                    history = searchHistory,
                    onPick = { q -> searchQuery = q },
                    onRemove = { q ->
                        SearchHistoryStore.remove(context, q)
                        searchHistory.remove(q)
                    },
                    onClearAll = {
                        SearchHistoryStore.clear(context)
                        searchHistory.clear()
                    }
                )
            }

            // === Scan Progress Bar (visible whenever scanning) ===
            // [P2 · M3 Expressive] 线性直条 → 波浪条：全站进度语言统一（播放条已是波浪）。
            // 扫描是「有确定比例」的进度，所以这里传真实 fraction、不开 indeterminate。
            if (isScanningNow) {
                ExpressiveWavyProgress(
                    fraction = scanProgress,
                    color = MaterialTheme.colorScheme.primary,
                    active = true,
                    showTrack = true,
                    amplitude = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .padding(horizontal = 16.dp)
                )
                Text(
                    stringResource(R.string.songlist_scanning_progress, (scanProgress * 100).toInt()),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            // === Song List ===
            // [2026-10-31] 列表直接浮在氛围背景上（透明容器，无「淡色框」）；内部单首歌取消独立
            // 玻璃卡片（flat=true → 干净平铺行 + 点击水波纹），消除卡片堆叠噪声。A-Z 索引与
            // 迷你条按原边距各自定位。
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // [2026-10-28] 主卡片改为「透明玻璃」：左右内收、右侧给 A-Z 索引留独立轨道，
                    // 【V9.28】卡片右缘 52→28dp：原设计只算了容器的 52dp，漏算行内 22dp 右 padding，
                    // 导致三点按钮离右缘约 74dp、与索引间空 46dp 显空。收紧后右侧总留白≈42dp，
                    // 索引栏占 8~28dp，与按钮恒有约 14dp 空隙，左右视觉平衡（左侧仍 38dp）。
                    // 底部留白 104dp 让 Mini-Player 浮岛与主容器拉开间距。
                    .padding(start = 16.dp, end = 28.dp)
                    .padding(bottom = 104.dp),
                shape = RoundedCornerShape(28.dp),
                // [2026-10-31] 去掉半透明「淡色框」：列表直接浮在氛围背景上（透明容器），A-Z 与迷你条按原边距定位。
                color = Color.Transparent,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                if (displayedSongs.isEmpty() && !isSearching) {
                    LibraryEmptyState(
                        filterMode = filterMode,
                        isScanning = isScanningNow,
                        onRefresh = onRefresh,
                        onEnableLenient = onEnableLenient,
                        onClearFilter = { filterMode = "all"; searchQuery = "" }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        // 外层已是大圆角容器，内部只留紧凑内边距。
                        // [2026-10-28] 右侧不再需要给索引栏留位：索引栏已移到大容器外侧，
                        // 内部只留 12dp 的行尾呼吸，避免歌名/时长贴边。
                        contentPadding = PaddingValues(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        state = listState
                    ) {
                        groupedSongs.forEach { (letter, songsInGroup) ->
                            stickyHeader {
                                // V8.61 - the header is now ALWAYS present. Non-title sorts put
                                // every song in one '*' group and the old guard skipped the header,
                                // which also removed the only double-tap-to-top target.
                                // V8.59 - glass strip instead of an opaque band. fillBoost keeps
                                // the letter readable while rows slide underneath it.
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp)
                                        .pointerInput(letter) {
                                            detectTapGestures(onDoubleTap = {
                                                scope.launch { listState.scrollToItem(0) }
                                            })
                                        }
                                ) {
                                        // [V8.83] 分组头改为「accent 竖条 + 字母」，去掉玻璃底与描边。
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(14.dp)
                                                    .background(
                                                        MaterialTheme.colorScheme.primary,
                                                        SDWShapes.Badge
                                                    )
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (letter == '*') stringResource(
                                                    when (sortMode) {
                                                        "added" -> R.string.songlist_sort_added
                                                        "filename" -> R.string.songlist_sort_filename
                                                        "duration" -> R.string.songlist_sort_duration
                                                        "format" -> R.string.songlist_sort_format
                                                        else -> R.string.songlist_sort_title
                                                    }
                                                ) else letter.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                        }
                                }
                            }
                            itemsIndexed(songsInGroup, key = { _, song -> song.id }) { _, song ->
                                SongItem(
                                    song = song,
                                    index = 0,
                                    isPlaying = currentPlayingSong?.id == song.id && isPlaying,
                                    accentColor = activeColor,
                                    onClick = {
                                        // [2026-10-25] 搜索态点结果：该关键词记入历史
                                        if (isSearching) commitSearch(searchQuery)
                                        onSongClick(song)
                                    },
                                    onLongClick = { longPressSong = song },
                                    onMoreClick = { longPressSong = song },
                                    coverFlight = sharedCoverState?.rowFlightSongId == song.id,
                                    coverAnimating = coverAnimating,
                                    flat = true,
                                    modifier = Modifier
                                )
                            }
                        }
                    }
                }
            }
            // [2026-10-28] 原来的「N songs」歌曲计数删掉：它落在列表容器底部的 88dp 悬浮带里
            // （那是 Mini-Player 浮岛的位置），于是文字直接被迷你条压住、糊成一团。
            // 顶部胶囊行已经给出各分类的数量，信息不重复。
        }

        // === A-Z Sidebar (scroll-aware) ===
        if (alphabetical && displayedSongs.size > 20) {
            val sidebarHeight = alphabet.size * 22
            // [V8.82] 索引栏整体下移。屏幕上居中时，它的上沿正好压在筛选胶囊下边、
            // 下沿却在迷你播放条上方留出近 140px 空档，看起来“太高”。
            // 实测可用列表带中心在 y~1398，而索引栏中心在 y~1329（高 69px）,
            // 故补 30.dp(=84px) 向下偏置落在列表带中心上，并略带向下余韵。
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(y = 30.dp)
                    .padding(end = 8.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
            Column(
                modifier = Modifier
                    .width(20.dp)
                    .height(sidebarHeight.dp)
                    .pointerInput(alphabet) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val idx = (offset.y / size.height * alphabet.size).toInt()
                                    .coerceIn(0, alphabet.size - 1)
                                dragLetter = alphabet[idx]
                                groupFirstIndices[alphabet[idx]]?.let { pos ->
                                    scope.launch { listState.scrollToItem(pos) }
                                }
                            },
                            onVerticalDrag = { change, _ ->
                                val y = change.position.y.coerceIn(0f, size.height.toFloat())
                                val idx = (y / size.height * alphabet.size).toInt()
                                    .coerceIn(0, alphabet.size - 1)
                                dragLetter = alphabet[idx]
                                groupFirstIndices[alphabet[idx]]?.let { pos ->
                                    scope.launch { listState.scrollToItem(pos) }
                                }
                            },
                            // [2026-11-30 · M3E] 松手收起大字母气泡
                            onDragEnd = { dragLetter = null },
                            onDragCancel = { dragLetter = null }
                        )
                    },
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                alphabet.forEach { letter ->
                    val hasGroup = letter in groupedSongs
                    val isCurrent = letter == currentGroupLetter
                    Text(
                        text = letter.toString(),
                        fontSize = if (isCurrent) 11.sp else 9.sp,
                        fontWeight = if (isCurrent) androidx.compose.ui.text.font.FontWeight.Bold
                                     else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = if (isCurrent) activeColor
                                else if (hasGroup) {
                                    when {
                                        !WallpaperManager.hasWallpaper() -> MaterialTheme.colorScheme.onSurfaceVariant
                                        LocalWallpaperEffectiveLight.current -> Color.Black.copy(alpha = 0.78f)
                                        else -> Color.White.copy(alpha = 0.9f)
                                    }
                                } else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        // [V8.76] 字母在 24dp 索引栏内居中：之前 Text 是 wrap-content，
                        // 窄字母（I/J）贴左，视觉不成一列。
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = hasGroup) {
                                groupFirstIndices[letter]?.let { idx ->
                                    scope.launch { listState.scrollToItem(idx) }
                                }
                            }
                    )
                }
            }

            // [2026-11-30 · M3E] 拖动字母索引时，在侧栏左侧浮出大字母气泡。
            // 标准 fast-scroll 手感：不用盯着小字看拖到哪，一个大字母直接反馈。
                dragLetter?.let { letter ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(x = (-58).dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .requiredSize(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(activeColor.copy(alpha = 0.96f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter.toString(),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 34.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // === Mini Player ===
        // 【V8.5】出现/消失动画：底部滑入 + 渐显；消失下滑 + 渐隐。
        // 用 lastSong 保留最后非空歌曲，保证 exit 动画期间仍有内容可渲染
        var lastMiniSong by remember { mutableStateOf<Song?>(null) }
        if (currentPlayingSong != null) lastMiniSong = currentPlayingSong
        AnimatedVisibility(
            visible = currentPlayingSong != null,
            // [V8.44] slide is spatial -> spring; opacity stays tween
            enter = slideInVertically(
                spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it } + fadeIn(tween(300, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) { it } + fadeOut(tween(220, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            lastMiniSong?.let { song ->
                val miniCoverUri = song.albumArtUri
                MiniPlayer(
                    song = song,
                    isPlaying = isPlaying,
                    accentColor = activeColor,
                    coverUri = miniCoverUri,
                    coverVisible = miniCoverVisible,
                    coverFlightEnabled = sharedCoverState?.rowFlightSongId == null,
                    backdropLayer = if (realBlurSupported) backdropLayer else null,
                    capsuleLayer = capsuleLayer,
                    coverAnimating = coverAnimating,
                    blurRadiusPx = blurRadiusPx,
                    containerOrigin = backdropContainerOrigin,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onTogglePlay = { if (isPlaying) onPause() else onPlay() },
                    onClick = onNavigateToPlayer,
                    onCoverPositioned = { offset, size ->
                        sharedCoverState?.miniCoverPosition = CoverPosition(
                            windowOffset = offset,
                            size = size
                        )
                    }
                )
            }
        }
        // 水印：迷你条隐藏时显示，带淡入淡出（与迷你条互斥平滑过渡）
        AnimatedVisibility(
            visible = currentPlayingSong == null,
            enter = fadeIn(tween(400, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(300, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Text(
                text = deviceName.ifEmpty { stringResource(R.string.brand_audio) },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }

    // 【V8.111b】长按菜单背景模糊：ModalBottomSheet 自带 50% 黑 scrim 但未模糊，
    // 背后列表文字会透上来与菜单文字重叠看不清。在列表之上、弹层之下铺一层已录好的
    // 全屏模糊快照 backdropLayer（迷你条同款，API31+ 才有真模糊），由 scrim 压暗 → 毛玻璃透出列表。
    // 低版本（无 RenderEffect）保持原 50% 黑 scrim，不退化。
    if (longPressSong != null && realBlurSupported) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent { drawLayer(backdropLayer) }
        )
    }
    LaunchedEffect(longPressSong) {
        // 弹层打开瞬间刷新一次列表快照，保证模糊层是当前的列表。
        if (longPressSong != null) backdropDirty.set(true)
    }

    // 【V8.7】长按添加歌单
    longPressSong?.let { song ->
        AddToPlaylistSheet(
            song = song,
            onDismiss = { longPressSong = null },
            onEditWithLyrico = onEditWithLyrico,
            // [2026-10-25] 长按菜单「删除」入口：先关菜单，再弹二次确认
            onDelete = { songToDelete = song }
        )
    }

    // [2026-10-25] 删除二次确认（不可恢复操作，必须拦一道）
    songToDelete?.let { song ->
        // [P2 · M3 Expressive] 全站弹窗统一到 SDWAlertDialog（玻璃容器 + Panel 圆角）
        SDWAlertDialog(
            onDismissRequest = { songToDelete = null },
            title = { Text(stringResource(R.string.song_delete_confirm_title)) },
            text = { Text(stringResource(R.string.song_delete_confirm_message, song.title)) },
            confirmButton = {
                TextButton(onClick = {
                    songToDelete = null
                    onDeleteSong(song)
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { songToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    }
}
}
