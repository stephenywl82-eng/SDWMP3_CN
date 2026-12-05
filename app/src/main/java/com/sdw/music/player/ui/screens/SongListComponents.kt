package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.metadata.SongSpecReader
import com.sdw.music.player.core.library.SearchHistoryStore

import androidx.compose.animation.animateColorAsState
import com.sdw.music.player.ui.components.SDWTopBar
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
import androidx.compose.ui.draw.drawBehind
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
 * Song list content for tablet/foldable master-detail layout.
 * Shows a grouped A-Z list with an alphabet sidebar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TabletSongListContent(
    songs: List<Song>,
    groupedSongs: Map<Char, List<Song>>,
    alphabet: List<Char>,
    groupFirstIndices: Map<Char, Int>,
    currentGroupLetter: Char,
    listState: androidx.compose.foundation.lazy.LazyListState,
    currentPlayingSong: Song?,
    isPlaying: Boolean,
    activeColor: Color,
    onSongClick: (Song) -> Unit,
    onLongClick: (Song) -> Unit,
    sortMode: String,
    scope: kotlinx.coroutines.CoroutineScope
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(end = 32.dp),
            state = listState
        ) {
            groupedSongs.forEach { (letter, songsInGroup) ->
                stickyHeader {
                    // V8.61 - always present (see phone branch): keeps double-tap-to-top alive.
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassSurface(
                                    shape = SDWShapes.Thumb,
                                    accent = MaterialTheme.colorScheme.primary,
                                    accentEdge = true,
                                    fillBoost = 0.30f
                                )
                        ) {
                            Text(text = if (letter == '*') stringResource(
                                        when (sortMode) {
                                            "added" -> R.string.songlist_sort_added
                                            "filename" -> R.string.songlist_sort_filename
                                            "duration" -> R.string.songlist_sort_duration
                                            else -> R.string.songlist_sort_title
                                        }
                                    ) else letter.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        }
                    }
                }
                itemsIndexed(songsInGroup, key = { _, song -> song.id }) { _, song ->
                    val itemMod = Modifier
                    SongItem(
                        song = song,
                        index = 0,
                        isPlaying = currentPlayingSong?.id == song.id && isPlaying,
                        accentColor = activeColor,
                        onClick = { onSongClick(song) },
                        onLongClick = { onLongClick(song) },
                        onMoreClick = { onLongClick(song) },
                        flat = true,
                        modifier = itemMod
                    )
                }
            }
        }

        // A-Z Sidebar
        // [2026-11-30 横屏瘦身] 当前字母加圆形强调底，其余字母淡显：横屏左栏窄，
        // 裸字母和列表文字混在一起读不清；给当前项一个容器，扫一眼就知道滚到哪组。
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .width(28.dp)
                .fillMaxHeight(0.8f),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            alphabet.forEach { letter ->
                val hasGroup = letter in groupedSongs
                val isCurrent = letter == currentGroupLetter
                Box(
                    modifier = Modifier
                        .size(if (isCurrent) 24.dp else 18.dp)
                        .clip(CircleShape)
                        .background(if (isCurrent) activeColor.copy(alpha = 0.90f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter.toString(),
                        fontSize = if (isCurrent) 11.sp else 9.sp,
                        fontWeight = if (isCurrent) androidx.compose.ui.text.font.FontWeight.Bold
                                     else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                else if (hasGroup) {
                                    when {
                                        !WallpaperManager.hasWallpaper() -> MaterialTheme.colorScheme.onSurfaceVariant
                                        LocalWallpaperEffectiveLight.current -> Color.Black.copy(alpha = 0.78f)
                                        else -> Color.White.copy(alpha = 0.9f)
                                    }
                                } else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clickable(enabled = hasGroup) {
                            groupFirstIndices[letter]?.let { idx ->
                                scope.launch { listState.scrollToItem(idx) }
                            }
                        }
                    )
                }
            }
        }
    }

}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        val remMin = minutes % 60
        "%d:%02d:%02d".format(hours, remMin, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}


/**
 * [2026-10-31] 选中态主题色降饱和：把强调色朝同亮度的灰混合，保留色相、降低彩度，
 * 避免选中 Smart Tile 时整颗胶囊过艳。amount=0 原色，1 全灰。
 */
private fun Color.softenSaturation(amount: Float): Color {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val lum = (max + min) / 2f
    return Color(
        red = red + (lum - red) * amount,
        green = green + (lum - green) * amount,
        blue = blue + (lum - blue) * amount,
        alpha = alpha
    )
}

@Composable
internal fun RowScope.SmartTile(
    label: String,
    count: String,
    icon: ImageVector,
    color: Color,
    isSelected: Boolean,
    // [V8.76] pill = true 时不再等分占满一行，而是固定宽度的小药丸，可横向滑动。
    pill: Boolean = false,
    onClick: () -> Unit
) {
    // 【2026-09-04】壁纸模式自适应：亮壁纸深字/暗壁纸白字 + 玻璃底
    val wpLight = LocalWallpaperEffectiveLight.current
    val onWallpaper = WallpaperManager.hasWallpaper()
    // [2026-10-31] 选中态用降饱和后的强调色，避免整颗胶囊过艳（保留色相、彩度降到 60%）。
    val accent = if (isSelected) color.softenSaturation(0.4f) else color
    val contentColor = when {
        isSelected -> accent
        !onWallpaper -> MaterialTheme.colorScheme.onSurfaceVariant
        wpLight -> Color.Black.copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    // V8.59 - Android 17 look: the filter chips are glass panes with spring feedback
    // instead of flat 8dp blocks. Count sits under the icon; selected borrows the tile
    // colour for both the wash and the lit edge.
    val interaction = remember { MutableInteractionSource() }

    // [M3 Expressive · Phase 3] 真·Expressive Chip：选中/未选中必须是**两块不同的实心色**，
    // 形成色块冲突，而不是同一层薄玻璃上改个描边——旧实现的选中态只有 0.20 alpha，
    // 四颗胶囊滚起来糊成一片，完全没有"我选了哪个"。
    //   选中   = 该 tile 的主色容器（primaryContainer 级别填充 + 主色实心描边）
    //   未选中 = surfaceContainerHigh 中性块（比页面底色高一级，看得见但不出戏）
    val tileShape = if (pill) SDWShapes.Pill else SDWShapes.Row
    // [2026-11-30 · M3 Expressive 精修] 选中态改成 **primary 实心色块**（不再是偏暗的
    // primaryContainer）——深色壁纸主题下 primaryContainer 与未选中的 surfaceContainerHigh
    // 明度太接近，四颗胶囊糊成一片、看不出选了哪个。改用主色实心填充 + onPrimary 文字，
    // 与未选中的中性块形成明确色块冲突，一眼可见当前筛选。
    // 每颗 tile 传入的 color（音乐=primary/最近=secondary/收藏=error）决定自己的强调色，
    // 所以选中「收藏」是红色块、选中「最近」是次色块，语义和颜色也对应上了。
    val tileFill = when {
        isSelected -> accent.copy(alpha = if (onWallpaper) 0.96f else 0.92f)
        onWallpaper -> (if (wpLight) Color.White else Color.Black).copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
    }
    val tileBorder = if (isSelected) accent.copy(alpha = 1f)
                     else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    // 选中态文字用 onPrimary：主色实心底上必须有足够对比。
    val selectedTextColor = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = Modifier
            // [V8.78] pill 也走等分：原来固定 112dp x 4 + 间距 = ~480dp，超出手机可用宽度
            // （427dp），配 horizontalScroll 就呈现「第 4 颗半露在右边缘」。等分后四颗完整占满。
            .weight(1f)
            // Expressive 的 chip 更"有体量"：48 → 52dp
            .height(if (pill) 52.dp else 56.dp)
            .then(
                if (pill) {
                    Modifier
                        .clip(tileShape)
                        .background(tileFill, tileShape)
                        .border(
                            width = if (isSelected) 1.6.dp else 1.dp,
                            color = tileBorder,
                            shape = tileShape
                        )
                } else {
                    Modifier.glassSurface(
                        shape = SDWShapes.Row,
                        accent = accent,
                        selected = isSelected,
                        // V8.68 - shadow() opens a graphics layer whose shadow silhouette showed
                        // through the translucent fill of a 56dp tile as an inset rectangle.
                        elevation = 0.dp
                    )
                }
            )
            .springPress(interaction)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (pill) {
            // [V8.78] 等分后每颗只有约 95dp，图标(15dp)+两个间距(12dp)会把文字挤掉。
            // 去掉小图标，保留「文字 + 数字」——文字识别度比图标高，且数字本来就是主角。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    // Expressive：选中态字重拉满，与未选中形成字重落差
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.ExtraBold
                                 else androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = if (isSelected) selectedTextColor else contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = count,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    color = if (isSelected) selectedTextColor else contentColor.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = count,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor
                )
            }
        }
    }
}
/** Lossless / Hi-Res 判定集合（与 hires 过滤保持一致口径） */
private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "DSD", "ALAC", "AIFF", "APE", "WAVPACK", "M4A")


@Composable
internal fun LibraryEmptyState(
    filterMode: String,
    isScanning: Boolean,
    onRefresh: () -> Unit,
    onClearFilter: () -> Unit,
    onEnableLenient: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isFilter = filterMode != "all"
    Box(
        modifier = modifier.fillMaxSize().padding(bottom = 96.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (filterMode == "favorites") Icons.Default.Favorite else Icons.Default.MusicNote,
                null,
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    isScanning -> stringResource(R.string.songlist_scanning)
                    filterMode == "favorites" -> stringResource(R.string.songlist_no_favorites)
                    filterMode == "hires" -> stringResource(R.string.songlist_no_hires)
                    filterMode == "recent" -> stringResource(R.string.songlist_no_recent)
                    else -> stringResource(R.string.songlist_no_songs)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                when {
                    isScanning -> stringResource(R.string.songlist_scanning)
                    isFilter -> stringResource(R.string.songlist_filter_hint)
                    else -> stringResource(R.string.songlist_check_files)
                },
                color = MaterialTheme.colorScheme.outlineVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(16.dp))
            when {
                isScanning -> {
                    // [V9.95] 扫描卡住时的逃生入口：开启宽松模式并重扫
                    FilledTonalButton(onClick = onEnableLenient) {
                        Text(stringResource(R.string.songlist_lenient_hint))
                    }
                }
                isFilter -> FilledTonalButton(onClick = onClearFilter) {
                    Text(stringResource(R.string.songlist_tile_all))
                }
                else -> FilledTonalButton(onClick = onRefresh) {
                    Text(stringResource(R.string.songlist_scan))
                }
            }
        }
    }
}





@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongItem(
    song: Song,
    index: Int,
    isPlaying: Boolean,
    accentColor: Color,
    onClick: (Int) -> Unit,
    onLongClick: (Int) -> Unit,
    // 【V9.26】行尾三点菜单按钮：点击弹出与长按相同的操作面板（加入歌单/删除/Lyrico 编辑）。
    onMoreClick: () -> Unit = {},
    // [V8.84] true only for the row the user tapped: it becomes the source end of the
    // shared-element flight, so the flight starts from the row itself (not the mini bar).
    coverFlight: Boolean = false,
    // [V8.117b] 转场（进/出播放页）期间为 true：让正在播放行的跳动条冻结，不再 60fps
    // 驱动整列每帧重绘、与共享元素飞行动画抢 GPU。由 SongListScreen 在调用处传入。
    coverAnimating: Boolean = false,
    // [M3 Expressive · 主界面区块化] flat=true：去掉每行独立玻璃卡片，改成干净平铺行
    // （仅点击有水波纹、正在播放行保留微弱强调底色 + 描边），用于「大区块容器」内部。
    flat: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // [V8.76] 音质小标：懒读文件头拿真实位深/采样率（SongSpecReader 有 path→spec 缓存，
    // 同一首歌只解析一次），放在 IO 线程，滚动时不阻塞主线程；只有组合到这一行才会触发。
    var hiRes by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        val path = song.filePath.ifBlank { song.path }
        val cached = if (path.isNotBlank()) SongSpecReader.getCached(path) else null
        hiRes = if (cached != null) {
            cached.isHiRes || cached.format.uppercase() in LOSSLESS_FORMATS
        } else {
            withContext(Dispatchers.IO) {
                try {
                    val sp = SongSpecReader.specFor(song)
                    sp != null && (sp.isHiRes || sp.format.uppercase() in LOSSLESS_FORMATS)
                } catch (_: Throwable) { false }
            }
        }
    }
    // 【2026-09-04】壁纸模式自适应：亮壁纸→深字（配白描边），暗壁纸→白字
    val wpLight = LocalWallpaperEffectiveLight.current
    val onWallpaper = WallpaperManager.hasWallpaper()
    val textColor = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val subColor = when {
        !onWallpaper && isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        !onWallpaper -> MaterialTheme.colorScheme.onSurfaceVariant
        wpLight -> Color.Black.copy(alpha = if (isPlaying) 0.9f else 0.72f)
        else -> Color.White.copy(alpha = if (isPlaying) 0.92f else 0.78f)
    }
    
    // V8.59 - rows become glass panes. The playing row melts into the accent colour so
    // the list still shows where playback is; every other row is a faint neutral wash that
    // lifts it off the background without turning the list into a wall of cards.
    // elevation = 0.dp is deliberate: shadows on thousands of rows would each cost a
    // graphics layer, the hairline edge carries the depth instead.
    val rowShape = SDWShapes.Row
    val interaction = remember { MutableInteractionSource() }
    // [V8.84] Row-side shared-element source. Called unconditionally (the shared-element
    // modifier is a no-op without the scopes) and applied only to the tapped row, so the
    // mini bar and a list row can never both claim the same key.
    val rowSharedCover = Modifier.sharedCoverArt()

    Row(
        modifier = modifier
            .fillMaxWidth()
            // 【V9.28】只收右侧 padding，保持左侧封面位置不变（见容器右缘注释）。
            .padding(start = 10.dp, top = 2.dp, end = 6.dp, bottom = 2.dp)
            .then(
                if (flat) {
                    // [M3 Expressive · 主界面区块化] 干净平铺行：取消独立卡片底，仅播放行带微弱强调底色，
                    // 其余行完全融进大区块容器，消除几十张卡片堆叠的视觉噪声。
                    Modifier.then(
                        if (isPlaying) Modifier.background(
                            color = accentColor.copy(alpha = 0.12f),
                            shape = rowShape
                        ) else Modifier
                    )
                } else {
                    Modifier.glassSurface(
                        shape = rowShape,
                        accent = accentColor,
                        selected = isPlaying,
                        elevation = 0.dp,
                        fillBoost = if (onWallpaper) 0f else 0.04f
                    )
                }
            )
            // [2026-11-30 · M3E 减法] 去掉原来的整行渐变描边：它和背景 Moto 水印叠在一起
            // 发糊，而且其实"在播"状态已有四重表达（淡色块 + 右侧跳动音量柱 + 封面光晕 +
            // 这里的描边），太多了。改为左侧一根 3dp 强调竖条（见下方 drawBehind），安静但醒目，
            // 与 Apple Music / Spotify 的 now-playing 指示器同一语言。非播放行零开销。
            .then(if (isPlaying) Modifier.drawBehind {
                val x = 4.dp.toPx()
                drawLine(
                    color = accentColor,
                    start = androidx.compose.ui.geometry.Offset(x, size.height * 0.2f),
                    end = androidx.compose.ui.geometry.Offset(x, size.height * 0.8f),
                    strokeWidth = 3.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            } else Modifier)
            .springPress(interaction, pressedScale = 0.975f)
            .combinedClickable(
                interactionSource = interaction,
                indication = if (flat) LocalIndication.current else null,
                onClick = { onClick(index) },
                onLongClick = { onLongClick(index) }
            )
            .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cover art — DefaultCoverImage underneath, actual cover on top
        // V8.76 正在播放：封面外圈加一圈微弱呼吸光晕（只在这一行组合，其它行零开销）。
        // V8.118 封面从圆形统一为圆角方（SDWShape.Thumb 8dp）：专辑/歌手/歌单页早就
        // 是圆角方，只有主曲库是圆形 —— 同一个 App 两种封面语言。选圆角方的理由见
        // Tokens.kt 注释：封面是方图，圆形裁角；本地播放器的气质也偏几何而非社交。
        // [2026-11-30 · M3E 精修] 主曲库封面圆角 10dp → 14dp：更接近 M3 Expressive 的
        // 柔和几何语言，和胶囊筛选/迷你条的大圆角一致；只改这一处局部变量，不动全站 token。
        val coverShape = RoundedCornerShape(14.dp)
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            // V8.76 光晕放在封面 Box 内部：它是 56dp > 48dp 的装饰层，必须溢出绘制而
            // 不参与 Row 的布局。之前作为 Row 的兄弟节点会占 56dp 宽，把封面和文字整体右推。
            if (isPlaying) NowPlayingHalo(accentColor, coverShape)
            DefaultCoverImage(song.title, song.artist, Modifier.size(48.dp), coverShape)
            // [V8.56] Same shared request as the player; a list row and the player showing
            // the same album no longer decode two copies of one picture.
            // V8.66 list tier: a row draws at 48dp, so it must not decode the 260dp
            // flight bitmap (that was ~2.1MB per row at 450dpi).
            val painter = rememberSharedCoverPainter(song.albumArtUri)
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .then(if (coverFlight) rowSharedCover else Modifier)
                    .clip(coverShape),
                contentScale = ContentScale.Crop
            )
        }
        
        Spacer(Modifier.width(12.dp))
        
        // Title + Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                // [V8.109] 歌名加粗一档（SemiBold），与下方更小号的歌手形成层次。
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist.ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (song.bpm > 0) {
                Spacer(Modifier.height(3.dp))
                BpmBadge(song.bpm)
            }
        }
        
        // Duration + 音质小标（HR / Lossless）
        Column(horizontalAlignment = Alignment.End) {
            // [V8.109] 正在播放的行把时长换成跳动的三根小波形，静态时长让位给"在播"。
            if (isPlaying) {
                NowPlayingBars(accentColor, animated = !coverAnimating)
            } else {
                Text(
                    text = formatDuration(song.duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor
                )
            }
            if (hiRes) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.songlist_hr_badge),
                    fontSize = 8.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                    modifier = Modifier
                        .clip(SDWShapes.Badge)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isPlaying) 0.18f else 0.10f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // 【V9.26】行尾三点菜单：点击弹出与长按相同的操作面板（加入歌单/删除/Lyrico 编辑），
        // 让"有更多操作"这件事对首次使用者可见——长按是隐藏手势，三点按钮是显式入口。
        Spacer(Modifier.width(2.dp))
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.action_more),
                tint = subColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}




@Composable
fun MiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    accentColor: Color,
    coverUri: String? = null,
    coverVisible: Boolean = true,
    positionMs: androidx.compose.runtime.State<Long>,
    durationMs: androidx.compose.runtime.State<Long>,
    // [2026-11-30] 迷你条内嵌播放/暂停键，避免每次都要点进播放页才能暂停
    onTogglePlay: () -> Unit,
    onClick: () -> Unit,
    onCoverPositioned: ((Offset, Size) -> Unit)? = null,
    // [V8.84] The mini bar yields the cover key while a list row owns the flight.
    coverFlightEnabled: Boolean = true,
    // [V8.111] 真·背景模糊：主界面传入已录好列表内容的图层，null = 低版本不做（保持便携玻璃）。
    backdropLayer: GraphicsLayer? = null,
    // 【液态玻璃】胶囊尺寸模糊层（已用 miniShift 对齐），非空时迷你条走真·折射玻璃。
    capsuleLayer: GraphicsLayer? = null,
    // 共享元素飞行（进/出播放页）期间冻结全屏模糊，这里同步冻结胶囊层折射，避免转场掉帧。
    coverAnimating: Boolean = false,
    blurRadiusPx: Float = 0f,
    containerOrigin: Offset = Offset.Zero,
    modifier: Modifier = Modifier
) {
    if (song == null) return
    
    // [V8.52] Source end of the official shared-element flight to the full player.
    // [V8.84] ...as long as this bar owns the cover key. When the user taps a list row the
    // row takes it over, otherwise both would be a source for one key.
    val sharedCover = if (coverFlightEnabled) Modifier.sharedCoverArt() else Modifier
    // [V8.54] Coil sizes every request to the canvas it is drawn into, so this 40dp cover
    // used to decode at 40dp and the shared-element flight then stretched those few
    // hundred pixels up to the player's ~240dp - visibly soft. Decode once at a size that
    // covers the full-player target and let the flight downscale instead of upscale.
    val context = LocalContext.current
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "miniPlayerPress"
    )
    
    val posMs = positionMs.value
    val durMs = durationMs.value
    val hasDuration = durMs > 0
    val remainingMs = if (hasDuration) (durMs - posMs).coerceIn(0L, durMs) else 0L
    // [2026-11-30] 去掉负号：倒计时显示成正向剩余时长（4:39 而非 -4:39），
    // 负号在深色玻璃底上像"倒带/负数"，读起来别扭；正向剩余更直观。
    val remainingText = if (hasDuration) {
        val totalSec = remainingMs / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        "$min:${sec.toString().padStart(2, '0')}"
    } else ""
    val progressFraction = if (hasDuration) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f

    // [V8.111] 条子在 root 里的位置 - 容器原点 = 图层内的平移量（把背景层对齐到条子下面）
    var miniShift by remember { mutableStateOf(Offset.Zero) }
    var capsuleSize by remember { mutableStateOf(IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // [玻璃增强] 陀螺仪倾斜驱动高光角度：手机倾斜时迷你条边缘的流光跟着流动
    // （HyperOS 标志效果，实现适配自 Miuix DeviceTilt；传感器仅在界面可见时注册）
    // 刻意**不用 by 解包**：State 在下面的 draw 阶段 lambda（glassHighlight 的 angle）里读取，
    // 这样传感器 50fps 更新只会 invalidate draw，不会重组整条 MiniPlayer。
    val deviceTilt = rememberDeviceTilt(smoothing = 0.12f)
    SideEffect {
        capsuleLayer?.let { layer ->
            if (capsuleSize != IntSize.Zero) {
                val blur = BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
                val lens = liquidGlassLens(
                    Size(capsuleSize.width.toFloat(), capsuleSize.height.toFloat()),
                    with(density) { 26.dp.toPx() },
                    with(density) { 18.dp.toPx() },
                    with(density) { 20.dp.toPx() }
                )
                layer.renderEffect = if (coverAnimating) null else (lens?.let { blur.chain(it) } ?: blur)
                layer.compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
    // [V8.112] 模糊层之上再压的一层极薄主题色薄纱：统一色调、压住过碎的细节，
    // 读起来是透亮的液态玻璃而不是"一块死板的黑/白"。
    val blurVeil = MaterialTheme.colorScheme.surface.copy(alpha = 0.07f)
    // [M3 Expressive · Phase 3] 真·Floating Pill：悬浮感来自「抬升的实心色块 + 投影」，
    // 不是「半透明玻璃压在列表上」。旧值 surface@0.55 太透，背后列表会穿上来与迷你条
    // 叠影，读起来就是"穿模"。改用 surfaceContainerHighest（比列表底色高两级）@0.88，
    // 先把条子变成一块明确的抬升表面，玻璃光泽再叠在上面。
    // [V8.113] 必须在 Composable 作用域先取值，drawWithContent 的 lambda 里不能调用
    // @Composable 的 MaterialTheme.colorScheme（会报编译错）。
    // [2026-10-29 · 真·液体玻璃] 0.88 的实心底是为了压住背后列表的"穿模"，代价就是
    // 看起来像一条不透的灰块。底盘锁深色 + 底下已有真·高斯模糊层后，这里可以放心减薄
    // 到 0.34：背后是糊开的列表（不再是能读的文字），透出来才有液态玻璃的通透与折射感。
    val miniBase = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.34f)
    // 真·胶囊：半径取条高的一半级别（32dp），而不是通用 Panel 的 26dp。
    val miniShape = RoundedCornerShape(32.dp)
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            // [V8.109] 悬浮毛玻璃胶囊：四周留呼吸间距（左右 16、上下不对称让底部更重），
            // pane fill 加厚、圆角收到胶囊级、微投影抬高，读起来是浮在列表之上的独立一层。
            // （真·背景模糊需 API31+，minSdk 24 会在大量机型静默失效，故走便携版玻璃。）
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 20.dp)
            // V8.59 - the mini player is the most floaty element on the main screen, so it
            // keeps a real shadow and gets the accent-lit edge.
            // [M3 Expressive · Phase 3] 抬高到 32dp：悬浮的胶囊需要一份"敢投影"的 elevation，
            // 22dp 在抬升后的实心底上几乎看不出来。
            .glassSurface(
                shape = miniShape,
                accent = accentColor,
                // [2026-10-31] 液态玻璃感：阴影减薄（32→18dp），让胶囊读起来是浮在列表上的
                // 薄玻璃，而不是压着一道深投影的实心条。
                elevation = 18.dp,
                accentEdge = true,
                fillBoost = 0.09f,
                // [V8.112] 底下已贴真·模糊内容时，自身底色降到极薄薄纱（见 Glass.kt）。
                blurBacked = backdropLayer != null
            )
            .clickable(interactionSource = interactionSource, indication = null) { onClick() }
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .onGloballyPositioned { coords ->
                miniShift = coords.positionInRoot() - containerOrigin
                capsuleSize = coords.size
            }
            .then(
                // [V8.113] 胶囊底层始终铺一层不透明磨砂底，挡住背后常驻的壁纸/主题渐变，
                // 否则迷你条（自身极薄填充）会把背景透上来，与模糊列表叠影。
                // API31+ 在此底之上再贴真·模糊列表；低版本只显示这层磨砂底。
                Modifier.drawWithContent {
                    // [V8.112b] 按节点真实尺寸直接裁胶囊（与 glassSurface 的 miniShape 32dp 对齐），
                    // 避免四周留出未糊的生硬竖条。
                    val rad = 32.dp.toPx()
                    val capsule = Path().apply {
                        addRoundRect(
                            RoundRect(0f, 0f, size.width, size.height, CornerRadius(rad, rad))
                        )
                    }
                    clipPath(capsule) {
                        // [2026-10-25] 半透明磨砂底（0.42）：不再死挡背景，让氛围渐变 +
                        // 模糊列表一起透上来 = 磨砂玻璃观感（旧值 0.95 是全黑一块的根源）。
                        drawPath(capsule, miniBase)
                        if (capsuleLayer != null && backdropLayer != null) {
                            // 【液态玻璃】把全屏 backdropLayer 平移 -miniShift 裁出迷你条正后方列表，
                            // 录进胶囊尺寸层，drawLayer 时叠加 blur+lens 折射（见 SideEffect）。
                            capsuleLayer.record(
                                size = IntSize(size.width.toInt(), size.height.toInt())
                            ) {
                                translate(left = -miniShift.x, top = -miniShift.y) {
                                    drawLayer(backdropLayer)
                                }
                            }
                            drawLayer(capsuleLayer)
                        } else if (backdropLayer != null) {
                            translate(left = -miniShift.x, top = -miniShift.y) {
                                drawLayer(backdropLayer)
                            }
                        }
                    }
                    // [V8.112] 薄纱压在模糊层之上、内容之下：色调统一 + 提升可读性
                    drawPath(capsule, blurVeil)
                    drawContent()
                }
            )
            // [玻璃增强] 完整版 Kyant：内阴影（玻璃厚度感）+ 倾斜驱动的高光流光。
            // 两个 Element 都不依赖 Backdrop 模型，画在内容之上；API<31 自动降级为零开销。
            // 强度参数走 GlassEnhancements 默认值（高光 2dp 宽、内阴影 alpha 0.45）：
            // 库自带默认（0.5dp / 0.15）经 alpha 相乘后实际接近不可见，这里已放大。
            .glassInnerShadow(shape = { miniShape })
            .glassHighlight(
                shape = { miniShape },
                // 在 draw 阶段求值（见上：避免 50fps 重组）。
                // roll 为弧度，转成角度；倾斜 ±30° 时高光随之扫过边缘一圈。
                angle = { 45f + deviceTilt.value.roll * (180f / kotlin.math.PI.toFloat()) }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Small cover — centered in row, DefaultCoverImage underneath
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(sharedCover)
                    .graphicsLayer { alpha = if (coverVisible) 1f else 0f },
                contentAlignment = Alignment.Center
            ) {
                DefaultCoverImage(song.title, song.artist, Modifier.size(40.dp), SDWShapes.Badge)
                val miniCoverUri = coverUri ?: song.albumArtUri
                // [V8.56] Shared request: byte-for-byte identical to the full player's, so
                // the flight scales a bitmap that is ALREADY in the memory cache instead of
                // decoding a second copy on the fly (that decode was the stutter).
                // V8.66 flight tier: this is the origin of the shared-element flight, so
                // it must match the full player's bitmap exactly.
                val painter = rememberSharedCoverPainter(miniCoverUri, big = true)
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(SDWShapes.Badge)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            val sz = coords.size
                            onCoverPositioned?.invoke(
                                Offset(pos.x, pos.y),
                                Size(sz.width.toFloat(), sz.height.toFloat())
                            )
                        },
                    contentScale = ContentScale.Crop
                )
            }
            
            Spacer(Modifier.width(12.dp))
            
            // Title + Artist
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artist.ifBlank { stringResource(R.string.unknown_artist) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            
            Spacer(Modifier.width(8.dp))

            // [2026-11-30] 正向剩余时长 + 内嵌播放/暂停键。
            // 默认是「剩余时间」，播放时切换为跳动的音量条图标（ expressive 的活感）。
            Text(
                text = remainingText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.width(6.dp))

            // 迷你播放器自带播放/暂停，点它只切播放态、不跳进全屏。
            // 子级 clickable 会消费事件，不会冒泡触发整条的 onClick（进播放页）。
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f))
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        
        // Progress bar — [2026-11-30] 2dp → 3dp，深色玻璃底上更清晰可见
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(3.dp)
                .clip(SDWShapes.Badge)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction)
                    .fillMaxHeight()
                    .background(accentColor)
            )
        }
        
        Spacer(Modifier.height(6.dp))
    }
}

// ============================================================================
// Tablet Detail Pane — full player controls
// ============================================================================

@Composable
internal fun TabletPlayerDetailPanel(
    currentPlayingSong: Song?,
    isPlaying: Boolean,
    accentColor: Color,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    eqEnabled: Boolean,
    isCurrentSongFavorite: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleEqualizer: () -> Unit,
    onShare: () -> Unit,
    onNavigateToLyrics: () -> Unit,
    onNavigateToPlayer: () -> Unit,
    positionMs: androidx.compose.runtime.State<Long>,
    durationMs: androidx.compose.runtime.State<Long>,
    modifier: Modifier = Modifier
) {
    val song = currentPlayingSong ?: return
    val posMs = positionMs.value
    val durMs = durationMs.value
    val progressFraction = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        // [2026-12-01] 横屏隐藏状态栏后内容区变高：SpaceEvenly 会把控件拉散成上下两大片，
        // 改 spacedBy + Center 让封面/信息/进度/按键聚成紧凑一组、整体垂直居中，全屏下更聚拢。
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        // Cover art — keep previous cover visible during transition using Crossfade
        Crossfade(targetState = song.id, animationSpec = tween(350), label = "cover") { _ ->
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .clip(SDWShapes.Media)
            ) {
                // DefaultCoverImage underneath, actual cover on top
                DefaultCoverImage(song.title, song.artist, Modifier.fillMaxSize(), SDWShapes.Media)
                // V8.66 big tier: this panel draws the cover at 160dp (450px at 450dpi),
                // so the 160px list tier would be visibly soft here.
                Image(
                    painter = rememberSharedCoverPainter(song.albumArtUri, big = true),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        // Song info
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = song.artist.ifBlank { stringResource(R.string.unknown_artist) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Progress bar
        PlayerProgress(
            progressFraction = progressFraction,
            durationMs = durMs,
            positionMs = posMs,
            accentColor = accentColor,
            isPlaying = isPlaying,
            onSeekTo = { fraction ->
                onSeekTo((fraction * durMs).toLong())
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
        )

        // Playback controls
        // [2026-11-30] 横屏右栏仅 40% 宽，按钮用 compact 档（56/46/40dp）与窄面板协调，
        // 与竖屏播放界面同一套组件、只是尺寸档位不同，观感统一不再"按键过大"。
        PlayerControlBar(
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            isPlaying = isPlaying,
            accentColor = accentColor,
            onToggleShuffle = onToggleShuffle,
            onPrevious = onPrevious,
            onPlay = onPlay,
            onPause = onPause,
            onNext = onNext,
            onCycleRepeat = onCycleRepeat,
            compact = true
        )

        // EQ label + bottom actions
        PlayerEqLabel(
            eqPresetName = if (eqEnabled) "EQ" else null,
            accentColor = accentColor,
            textAccentColor = accentColor
        )

        PlayerBottomActions(
            eqEnabled = eqEnabled,
            isCurrentSongFavorite = isCurrentSongFavorite,
            onNavigateToLyrics = onNavigateToLyrics,
            onToggleEqualizer = onToggleEqualizer,
            onToggleFavorite = onToggleFavorite,
            onShare = onShare,
            accentColor = accentColor,
            compact = true
        )
    }
}
