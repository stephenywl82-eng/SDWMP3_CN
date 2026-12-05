package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.metadata.SongSpecReader
import com.sdw.music.player.core.audio.engine.UsbDacManager

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.sdw.music.player.util.buildLyricoEditIntent
import android.os.SystemClock
import android.os.Bundle
import androidx.compose.ui.text.TextStyle
import android.widget.Toast
import com.sdw.music.player.core.audio.DebugLog
import com.sdw.music.player.core.lyrics.LyricLine
import com.sdw.music.player.ui.components.buildWordSegments
import com.sdw.music.player.ui.components.ExpressiveSwitch
import com.sdw.music.player.ui.components.ExpressiveWavyProgress
import com.sdw.music.player.ui.components.wordByWordAlpha
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
// [2026-10-29] 底部抽屉（三点菜单改造）新增
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import com.sdw.music.player.ui.theme.SDWShapes
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import androidx.compose.foundation.Image
import com.sdw.music.player.Song
import com.sdw.music.player.splitArtists
import com.sdw.music.player.R
import com.sdw.music.player.ui.animation.CoverPosition
import com.sdw.music.player.ui.animation.sharedCoverArt
import com.sdw.music.player.ui.animation.LocalCoverDragProgress
import com.sdw.music.player.ui.animation.Motion
import androidx.compose.ui.platform.LocalConfiguration
import com.sdw.music.player.ui.animation.SharedCoverState
import com.sdw.music.player.ui.components.DefaultCoverImage
import com.sdw.music.player.ui.components.AddToPlaylistSheet
import com.sdw.music.player.ui.components.SheetImmersiveStatusBar
import com.sdw.music.player.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.exp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.updateTransition
import com.sdw.music.player.ui.components.rememberSharedCoverPainter

// ============================================================================
// Shared Player Components - extracted from PlayerScreen.kt
// ============================================================================

/** Top bar: back button + title + overflow menu (delete). */

@Composable
fun SongSpecLabel(
    spec: com.sdw.music.player.core.audio.metadata.SongSpecReader.Spec?,
    accentColor: Color,
    textAccentColor: Color,
    modifier: Modifier = Modifier
) {
    if (spec == null) return
    // V8.85 - the plain-quality param segment used to be onSurfaceVariant, a fixed
    // mid grey (#8E8E93 in the dark scheme) that tracks the theme rather than the
    // artwork behind it, so at 11sp it washed out over bright covers. It is now a
    // bright neutral, and the whole label carries a shadow so it also survives busy
    // backgrounds (the same treatment the artist line already had).
    // Gold was #FFD54F (pale Material yellow); #E8C875 is the deeper amber the
    // project already uses for its WAV tag, so the two golds now agree.
    val gold = Color(0xFFE8C875)
    val hiRes = spec.isHiRes
    val paramColor = if (hiRes) gold
        else Color.White.copy(alpha = 0.80f)
    val fmtColor = if (hiRes) gold else textAccentColor
    val sep = " · "
    val annotated = buildAnnotatedString {
        withStyle(SpanStyle(color = fmtColor, fontWeight = if (hiRes) FontWeight.Bold else FontWeight.Medium)) {
            append(spec.format)
        }
        if (spec.bitDepth > 0) {
            withStyle(SpanStyle(color = paramColor)) { append(sep + "${spec.bitDepth}bit") }
        }
        if (spec.sampleRate > 0) {
            withStyle(SpanStyle(color = paramColor)) { append(sep + "${spec.sampleRate / 1000.0}kHz") }
        }
        if (spec.bitrate > 0) {
            withStyle(SpanStyle(color = paramColor)) { append(sep + "${spec.bitrate}kbps") }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 0f),
                blurRadius = 6f
            )
        ),
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}


@Composable
fun DacInfoBar(
    accentColor: Color,
    textAccentColor: Color,
    isPlaying: Boolean,
    onClick: (() -> Unit)? = null,
    // [V8.71] hidden in immersive player mode
    show: Boolean = true,
    modifier: Modifier = Modifier
) {
    var dacName by remember { mutableStateOf("") }
    var sr by remember { mutableIntStateOf(0) }
    var bits by remember { mutableIntStateOf(0) }
    var diagCount by remember { mutableIntStateOf(0) }
    var outSr by remember { mutableIntStateOf(0) }
    var outBits by remember { mutableIntStateOf(0) }
    var bitPerfect by remember { mutableStateOf(false) }
    
    // [V3.3.6] 只在 DAC 激活时轮询，避免主线程卡顿
    LaunchedEffect(Unit) {
        while (true) {
            val claimed = try { com.sdw.music.player.core.audio.engine.UsbDacManager.isClaimed() } catch (_: Throwable) { false }
            if (claimed) {
                dacName = com.sdw.music.player.core.audio.engine.UsbDacManager.getDacDisplayName()
                // [V9.20p] 显示源率/源位深（用户感知的音质），不是 DAC 线位深——
                // MP3(16bit 源) 走 32bit alt 打包时旧逻辑显示 "32bit"+Hi-Res，误导。
                sr = com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveSourceRate()
                bits = com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveSourceBits()
                outSr = com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveSampleRate()
                outBits = com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveBits()
                bitPerfect = com.sdw.music.player.core.audio.engine.UsbDacManager.isBitPerfectEnabled()
            } else {
                dacName = ""; sr = 0; bits = 0
                outSr = 0; outBits = 0; bitPerfect = false
            }
            if (diagCount % 5 == 0) {
                android.util.Log.d("DacInfoBar", "claimed=$claimed dacName='$dacName' sr=$sr bits=$bits")
            }
            diagCount++
            // DAC 未激活时降低轮询频率（5秒）
            kotlinx.coroutines.delay(if (claimed) 1000L else 5000L)
        }
    }
    val dacBarVisible = dacName.isNotEmpty() && sr > 0

    val hiRes = sr >= 88_200 || bits >= 24
    val srText = if (sr % 1000 == 0) "${sr / 1000}kHz" else String.format("%.1fkHz", sr / 1000f)

    val infinite = rememberInfiniteTransition(label = "dacDot")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dacDotA"
    )
    // [V9.20t] 圆点脉冲挪到 graphicsLayer 绘制期读：6dp 小点的 900ms 呼吸不再 60fps 重组整条信息栏

    AnimatedVisibility(
        visible = dacBarVisible && show,
        modifier = modifier,
        // V8.58 size is spatial -> spring; opacity stays time-based.
        enter = fadeIn(tween(220)) + expandVertically(Motion.sizeSpatial()),
        exit = fadeOut(tween(180)) + shrinkVertically(Motion.sizeSnappy())
    ) {
    Row(
        modifier = Modifier
            .clip(SDWShapes.Pill)
            .background(accentColor.copy(alpha = 0.08f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), SDWShapes.Pill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = if (isPlaying) pulse else 1f }.background(textAccentColor, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(
            dacName,
            fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = textAccentColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 110.dp)
        )
        DacInfoDivider(textAccentColor)
        // [A] 输出格式（NeriPlayer 风格：源 → 输出；二者一致时只显示一份）
        val outSrText = if (outSr > 0) (if (outSr % 1000 == 0) "${outSr / 1000}kHz" else String.format("%.1fkHz", outSr / 1000f)) else ""
        val showOut = outSr > 0 && (outSr != sr || outBits != bits)
        Text(
            if (showOut) "$srText / ${bits}bit → $outSrText / ${outBits}bit" else "$srText / ${bits}bit",
            fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = textAccentColor,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
        // [A] 独占模式标识（胶囊仅在 DAC 独占占用时可见，此处显式标注）
        DacInfoDivider(textAccentColor)
        Box(
            Modifier
                .clip(SDWShapes.Badge)
                .background(accentColor.copy(alpha = 0.18f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                stringResource(R.string.player_dac_exclusive),
                fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = textAccentColor,
                letterSpacing = androidx.compose.ui.unit.TextUnit(0.2f, androidx.compose.ui.unit.TextUnitType.Sp)
            )
        }
        // [A] 比特完美状态
        if (bitPerfect) {
            DacInfoDivider(textAccentColor)
            Box(
                Modifier
                    .clip(SDWShapes.Badge)
                    .background(Brush.verticalGradient(listOf(Color(0xFFF5D061), Color(0xFFC9A227))))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    stringResource(R.string.player_dac_bitperfect),
                    fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color(0xFF1A1200),
                    letterSpacing = androidx.compose.ui.unit.TextUnit(0.2f, androidx.compose.ui.unit.TextUnitType.Sp)
                )
            }
        }
        if (hiRes) {
            DacInfoDivider(textAccentColor)
            Box(
                Modifier
                    .clip(SDWShapes.Badge)
                    .background(Brush.verticalGradient(listOf(Color(0xFFF5D061), Color(0xFFC9A227))))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    stringResource(R.string.player_hires),
                    fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color(0xFF1A1200),
                    letterSpacing = androidx.compose.ui.unit.TextUnit(0.3f, androidx.compose.ui.unit.TextUnitType.Sp)
                )
            }
        }
    }
    }
}


@Composable
fun OutputDeviceBar(
    accentColor: Color,
    textAccentColor: Color,
    isPlaying: Boolean,
    // [V8.71] hidden in immersive player mode
    show: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var btName by remember { mutableStateOf("") }
    var btActive by remember { mutableStateOf(false) }

    // 轮询蓝牙输出状态（无 DAC 时才显示，频率低不影响性能）
    LaunchedEffect(Unit) {
        while (true) {
            // DAC 独占激活时蓝牙不可能同时输出，直接跳过
            val dacClaimed = try {
                com.sdw.music.player.core.audio.engine.UsbDacManager.isClaimed()
            } catch (_: Throwable) { false }
            if (!dacClaimed) {
                btActive = com.sdw.music.player.util.BluetoothOutput.isBluetoothActive(context)
                if (btActive) {
                    btName = com.sdw.music.player.util.BluetoothOutput.getActiveBluetoothName(context)
                } else {
                    btName = ""
                }
            } else {
                btActive = false
                btName = ""
            }
            android.util.Log.d("OutputDeviceBar", "dacClaimed=$dacClaimed btActive=$btActive btName='$btName'")
            kotlinx.coroutines.delay(2000L)
        }
    }

    // 无蓝牙输出 → 不显示
    val btBarVisible = btActive && btName.isNotEmpty()

    val infinite = rememberInfiniteTransition(label = "btDot")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "btDotA"
    )
    // [V9.20t] 圆点脉冲挪到 graphicsLayer 绘制期读：6dp 小点的 900ms 呼吸不再 60fps 重组整条信息栏

    AnimatedVisibility(
        visible = btBarVisible && show,
        modifier = modifier,
        // V8.58 size is spatial -> spring; opacity stays time-based.
        enter = fadeIn(tween(220)) + expandVertically(Motion.sizeSpatial()),
        exit = fadeOut(tween(180)) + shrinkVertically(Motion.sizeSnappy())
    ) {
    Row(
        modifier = Modifier
            .clip(SDWShapes.Pill)
            .background(accentColor.copy(alpha = 0.08f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), SDWShapes.Pill)
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = if (isPlaying) pulse else 1f }.background(textAccentColor, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(
            btName,
            fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = textAccentColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp)
        )
    }
    }
}


@Composable
private fun DacInfoDivider(color: Color) {
    Spacer(Modifier.width(9.dp))
    Box(Modifier.width(1.dp).height(10.dp).background(color.copy(alpha = 0.2f)))
    Spacer(Modifier.width(9.dp))
}

// ============================================================================
// Queue Sheet - ModalBottomSheet showing the full play queue
// ============================================================================


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheet(
    queue: List<Song>,
    currentSongId: Long,
    accentColor: Color,
    onSongClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onFlowSort: (() -> Unit)? = null,
    upNext: List<Pair<Song, String>> = emptyList(),
    modifier: Modifier = Modifier
) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bgColor = MaterialTheme.colorScheme.surface
    var longPressSong by remember { mutableStateOf<com.sdw.music.player.Song?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = bgColor,
        contentColor = MaterialTheme.colorScheme.onBackground,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        // [V8.117] 去掉顶部 36dp 拖拽小短条（用户要求）；下滑关闭不受影响。
        dragHandle = null
    ) {
        // [V8.117] 面板跑在独立 Dialog 窗口，播放页的沉浸式对它无效 —— 单独隐藏状态栏。
        SheetImmersiveStatusBar()
        // 【V8.252】状态栏留白：状态栏隐藏失败/被系统强制显示（如从顶部下滑）时，
        // 头部的「N songs」计数不再被遮挡；状态栏成功隐藏时该 padding 为 0，无视觉变化。
        Column(modifier = modifier.fillMaxWidth().statusBarsPadding()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.QueueMusic,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.title_play_queue), color = MaterialTheme.colorScheme.onBackground)
                }
                Text("${queue.size} songs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 【V8.246】队列级自动流程排序（Rekordbox Auto-Flow）：以当前曲为锚按能量/调性重排
                if (onFlowSort != null) {
                    FilledTonalIconButton(onClick = onFlowSort, modifier = Modifier.size(32.dp), shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = stringResource(R.string.action_flow_sort_queue),
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // 【V8.250】Automix 预览：接下来怎么接（歌 + 理由），djay 式
            if (upNext.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(
                        stringResource(R.string.queue_up_next_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor
                    )
                    Spacer(Modifier.height(4.dp))
                    upNext.forEachIndexed { i, (song, reason) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${i + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor.copy(alpha = 0.8f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            // 【V8.5】打开队列自动定位到当前播放歌曲，不用手动滑动查找
            val listState = rememberLazyListState()
            val currentIndex = remember(queue, currentSongId) {
                queue.indexOfFirst { it.id == currentSongId }
            }
            LaunchedEffect(currentIndex, currentSongId) {
                if (currentIndex >= 0) {
                    listState.scrollToItem(currentIndex)
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(bottom = 32.dp)
            ) {
                itemsIndexed(queue) { idx, song ->
                    val isCurrent = song.id == currentSongId
                    val itemMod = Modifier
                    Row(
                        modifier = itemMod
                            .fillMaxWidth()
                            .background(
                                if (isCurrent) accentColor.copy(alpha = 0.08f) else Color.Transparent
                            )
                                                        .combinedClickable(
                                onClick = {
                                    onSongClick(idx)
                                    onDismiss()
                                },
                                onLongClick = { longPressSong = song }
                            )
                            .padding(start = 0.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left accent bar for current song
                        if (isCurrent) {
                            Spacer(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(48.dp)
                                    .background(
                                        accentColor,
                                        RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        } else {
                            Spacer(Modifier.width(3.dp))
                        }
                        Spacer(Modifier.width(13.dp))
                        // Album art thumbnail
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(SDWShapes.Thumb),
                            contentAlignment = Alignment.Center
                        ) {
                            // [V8.93] 打底 + 无条件覆盖：扫描器给每行都写了非空 albumArtUri
                            // （无封面时是 albumart 虚拟表死链接），原先 isNotBlank() 恒真、
                            // else 里的默认 logo 永远走不到 —— 真封面解码失败后队列缩略图
                            // 就是一片空白（只剩 accent 0.06 的极浅底色）。
                            DefaultCoverImage(
                                songTitle = song.title,
                                songArtist = song.artist,
                                modifier = Modifier.fillMaxSize(),
                                shape = SDWShapes.Thumb,
                                tintColor = accentColor
                            )
                            // V8.66 list tier: 40dp queue thumb.
                            val painter = rememberSharedCoverPainter(song.albumArtUri)
                            Image(
                                painter = painter,
                                contentDescription = song.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCurrent) accentColor else MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                song.artist.ifBlank { stringResource(R.string.unknown_artist) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isCurrent) 0.7f else 0.5f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCurrent) {
                            val pulseAlpha by rememberInfiniteTransition(label = "pulse").animateFloat(
                                initialValue = 0.4f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(800, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "pulseAlpha"
                            )
                            Icon(
                                Icons.Default.Equalizer,
                                contentDescription = null,
                                tint = accentColor.copy(alpha = pulseAlpha),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    // 【V8.7】长按添加歌单
    longPressSong?.let { song ->
        AddToPlaylistSheet(
            song = song,
            onDismiss = { longPressSong = null }
        )
    }

}

// ============================================================================
// [2026-10-29 · M3 Expressive] 播放页三点菜单 → 底部抽屉的组成件
//
// 旧菜单是 14 项 DropdownMenuItem 连成的一根窄长条：密度高、行矮、字小，且从右上角
// 一路盖到半山腰。改成底部抽屉后：
//  - SheetQuickAction：常用动作收成一排大图标胶囊（单手够得着）；
//  - SheetGroupCard：按功能分组的子容器卡片（卡片之间留 12dp 空隙，层级清晰）；
//  - SheetActionRow：组内行，行高约 50dp，开关态右侧给 Switch，破坏性操作走 error 色。
// ============================================================================

/** 抽屉顶部的快捷动作：圆形容器 + 图标 + 一行标签。 */
