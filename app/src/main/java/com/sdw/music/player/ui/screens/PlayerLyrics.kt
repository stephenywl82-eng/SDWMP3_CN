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
fun PlayerEqLabel(
    eqPresetName: String?,
    accentColor: Color,
    textAccentColor: Color,
    onClick: (() -> Unit)? = null,
    // [V8.71] hidden in immersive player mode
    visible: Boolean = true
) {
    if (eqPresetName != null && visible) {
        // 【V8.21】去边框/背景/指示灯 → 纯文字胶囊（与 DTS 一致，同排不杂乱）。
        // 带笔形小图标表示可点击进入 MSEB 设置。
        Row(
            modifier = Modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = eqPresetName,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = textAccentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // [V8.71] Gear icon removed: the whole label is already clickable
            // (see the Modifier.clickable above), so the icon was redundant clutter.
        }
    }
}

/** 【V8.19】DTS 环绕（M/S 声场）快捷开关胶囊 — 独立于 MSEB 其他调音。
 *  【V9.4】locked=true（原声直通开启）时：强制按「关」态显示且不可点击。
 *  直通模式下整条 DSP 被旁路，DTS 实际不发声，若仍点亮会误导用户以为声场已生效，
 *  故加锁图标并置灰，明确「被直通禁用」，且点击不再触发 onToggleDts。 */

@Composable
fun PlayerDtsToggle(
    dtsOn: Boolean,
    accentColor: Color,
    textAccentColor: Color,
    onClick: () -> Unit,
    locked: Boolean = false
) {
    val shape = SDWShapes.Pill
    // 直通锁定：视觉与真实开关解耦，强制为「关」态，避免误导。
    val lit = dtsOn && !locked
    Row(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .clip(shape)
            .background(
                if (lit) accentColor.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
            )
            .clickable(enabled = !locked, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (locked) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp).padding(end = 4.dp)
            )
        }
        // 【V8.20】去掉指示灯圆点（视觉更简洁）
        Text(
            text = stringResource(if (lit) R.string.dts_on else R.string.dts_off),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = if (lit) textAccentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 【V8.7】三行歌词：封面下、频谱表上。上一行/当前行(高亮)/下一行。 */

@Composable
fun InlineLyric3(
    lyricsLines: List<com.sdw.music.player.core.lyrics.LyricLine>,
    currentIdx: Int,
    highlight: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    // [V8.126] 点歌词进全屏歌词页。null = 不可点（保持原行为）。
    onClick: (() -> Unit)? = null,
    // [V8.135] 播放界面跟随全屏歌词页的「逐字开关」：开启后当前行按词渐亮。
    wordByWord: Boolean = false,
    positionMs: Long = 0L,
    isPlaying: Boolean = false
) {
    // [V8.135] 帧级歌词时钟（仅叶子组件读取其 value，故每帧重组仅限当前行）。
    val wClock = rememberPlayerLyricClock(positionMs, isPlaying && wordByWord)
    val prevLine = if (currentIdx - 1 >= 0) lyricsLines.getOrNull(currentIdx - 1)?.text else null
    val curLine = lyricsLines.getOrNull(currentIdx)?.text
    val nextLine = if (currentIdx >= 0 && currentIdx + 1 < lyricsLines.size) lyricsLines.getOrNull(currentIdx + 1)?.text else null
    val noLyrics = curLine.isNullOrBlank() && nextLine.isNullOrBlank() && prevLine.isNullOrBlank()

    // V8.58 three-tier emphasis. Previously this block showed only the current line and
    // the next one, both similar in weight, which read as flat next to the full-screen
    // lyric view. Now: the current line is the largest and carries a soft accent glow,
    // while the neighbours recede in both size and alpha so the eye is always pulled to
    // the right place. Height is fixed so the surrounding layout never reflows.
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 【V9.39】三行歌词放大：容器 80→96dp 容纳更大字号
            .height(96.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!prevLine.isNullOrBlank()) {
            Text(
                text = prevLine,
                style = MaterialTheme.typography.bodySmall.copy(
                    // 【V9.39】上一行 11→13sp
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), offset = Offset(0f, 1f), blurRadius = 4f)
                ),
                color = color.copy(alpha = 0.30f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)
            )
        }
        if (!curLine.isNullOrBlank()) {
            AnimatedContent(
                targetState = curLine,
                transitionSpec = {
                    // V8.44 vertical slide springs, opacity tween
                    (slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { it / 3 } +
                        fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            slideOutVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ) { -it / 4 } +
                                fadeOut(animationSpec = tween(180))
                        )
                },
                label = "lyricFloat"
            ) { line ->
                Box(contentAlignment = Alignment.Center) {
                    // V8.64 - halo layer must be SHADOW ONLY.
                    // It used to paint the same glyphs a second time, at 18sp against the
                    // 17sp main line and at alpha 0.22. Two centred copies at different sizes
                    // never overlap exactly, so the active line showed a doubled, smeared
                    // edge (the "ghosting" behind the text). Drawing the glyphs transparent
                    // leaves just the wide accent shadow as a halo, and the size/lineHeight
                    // now match the main line exactly so the two cannot drift apart.
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(
                                color = color.copy(alpha = 0.55f),
                                offset = Offset.Zero,
                                blurRadius = 20f
                            )
                        ),
                        color = Color.Transparent,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    )
                    if (wordByWord && currentIdx in lyricsLines.indices) {
                        // [V8.135] 逐字高亮：当前行按词渐亮，与全屏歌词页同一算法、同一开关。
                        // 帧级时钟只在本行内部读取，每帧重组仅限这一行（父级不读该 State）。
                        InlineWordHighlight(
                            line = lyricsLines[currentIdx],
                            lineEndMs = lyricsLines.getOrNull(currentIdx + 1)?.timeMs ?: Long.MAX_VALUE,
                            clock = wClock,
                            color = color,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Medium,
                                shadow = Shadow(color = Color.Black.copy(alpha = 0.70f), offset = Offset(0f, 1f), blurRadius = 5f)
                            ),
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        )
                    } else {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Medium,
                                shadow = Shadow(color = Color.Black.copy(alpha = 0.70f), offset = Offset(0f, 1f), blurRadius = 5f)
                            ),
                            color = if (highlight) color else color.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
        if (!nextLine.isNullOrBlank()) {
            Text(
                text = nextLine,
                style = MaterialTheme.typography.bodySmall.copy(
                    // 【V9.39】下一行 11→13sp
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.6f), offset = Offset(0f, 1f), blurRadius = 4f)
                ),
                color = color.copy(alpha = 0.38f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)
            )
        }
    }
}

/** Inline lyric line (shown below artist info in non-foldable layouts). */

@Composable
fun PlayerInlineLyric(
    lyricLine: String?,
    color: Color,
    modifier: Modifier = Modifier,
    // [V8.126] 点歌词进全屏歌词页。null = 不可点（保持原行为）。
    onClick: (() -> Unit)? = null
) {
    // 【V8.20】固定单行高度（约 1 行），超长省略号截断，杜绝歌词换行导致布局跳动
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (!lyricLine.isNullOrBlank()) {
            MarqueeText(
                text = lyricLine,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                ),
                color = color
            )
        }
    }
}

// ============================================================================
// [V8.135] 播放界面歌词「逐字高亮」
// 与全屏歌词页共用同一偏好（sdw_music_prefs / lyric_word_by_word）与同一淡入算法
// （buildWordSegments + wordByWordAlpha），两处观感一致。
// 设计要点：帧级时钟只在叶子组件内部读取，每帧重组仅限这一行歌词，
// 不会带动整页播放界面重组。
// ============================================================================

/**
 * 播放界面逐字单行歌词（Analog 模式单行 / 横屏单行）。
 * 开关关闭或调用方不启用时，仍走原 [PlayerInlineLyric]（跑马灯）路径，互不影响。
 */

@Composable
fun InlineLyricWord(
    line: LyricLine?,
    lineEndMs: Long,
    positionMs: Long,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    isPlaying: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val clock = rememberPlayerLyricClock(positionMs, isPlaying)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (line != null && line.text.isNotBlank()) {
            InlineWordHighlight(
                line = line,
                lineEndMs = lineEndMs,
                clock = clock,
                color = color,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                ),
                maxLines = maxLines
            )
        }
    }
}

/**
 * 逐字高亮文本本体：每个词从自己的起始时刻起在 WORD_FADE_MS 内由 0.35 渐亮到 1.0。
 * 无逐字时间戳的普通 LRC 行由 [buildWordSegments] 按行时长插值兜底（与全屏歌词页一致）。
 * 只读取 [clock]，因此每帧重组仅限本组件。
 */

@Composable
fun InlineWordHighlight(
    line: LyricLine,
    lineEndMs: Long,
    clock: State<Long>,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1
) {
    val segments = remember(line, lineEndMs) { buildWordSegments(line, lineEndMs) }
    val pos = clock.value
    val annotated = buildAnnotatedString {
        for ((segText, onset) in segments) {
            withStyle(SpanStyle(color = color.copy(alpha = wordByWordAlpha(pos, onset)))) {
                append(segText)
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * V8.135 帧级歌词时钟：上游 positionMs 约 1 秒才更新一次，直接拿它判「逐字亮到哪」
 * 会一秒一跳。这里以每个上游值为锚点、用帧时钟外推；大跳（seek/切歌）直接重锚，
 * 小偏差取 max(上游值, 已显示值) 单调续走（既保持不倒退，又持续前进）。
 * 与全屏歌词页同款：仅在播放中推进，暂停即冻结在当前词（不会继续「超前点亮」）。
 */

@Composable
internal fun rememberPlayerLyricClock(anchorMs: Long, running: Boolean): State<Long> {
    val holder = remember { PlayerLyricClockHolder() }
    LaunchedEffect(anchorMs) { holder.onAnchor(anchorMs) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        // [V9.20v] 该时钟现在有两个消费者：① 逐字进度（WORD_FADE_MS=160ms 淡入，30Hz 有 5 步，
        // 观感顺滑）；② 行索引推导（PlayerScreen 顶层，与全屏歌词页同款）。
        // 节流到 ~30Hz 而非 60fps：重组只限当前行叶子，但 160ms 淡入在 30Hz 下已无阶梯感，
        // 省一半无效重组。seek/切歌的大跳仍由 onAnchor 立即重锚，不受节流影响。
        var lastAdvanceMs = 0L
        while (true) {
            withFrameNanos { }
            val now = SystemClock.elapsedRealtime()
            if (now - lastAdvanceMs >= 33L) {
                lastAdvanceMs = now
                holder.advance()
            }
        }
    }
    return holder.state
}


private class PlayerLyricClockHolder {
    // 初值取锚点值，保证首帧就有内容（全屏页同款 holder 也是 mutableStateOf(0L) 但依赖 LaunchedEffect）。
    val state = mutableStateOf(0L)
    private var base = 0L
    private var anchorAt = 0L
    private var lastShown = 0L
    private var started = false

    fun onAnchor(ms: Long) {
        val now = SystemClock.elapsedRealtime()
        if (!started) {
            started = true
            base = ms; anchorAt = now; lastShown = ms; state.value = ms
            return
        }
        val estimate = base + (now - anchorAt)
        if (abs(ms - estimate) > 1500L) {
            // 大跳（seek / 切歌 / 长时间卡顿）：直接重锚。
            base = ms; anchorAt = now; lastShown = ms; state.value = ms
        } else {
            val keep = maxOf(ms, lastShown)
            base = keep; anchorAt = now
            if (keep > lastShown) { lastShown = keep; state.value = keep }
        }
    }

    fun advance() {
        if (!started) return
        val v = base + (SystemClock.elapsedRealtime() - anchorAt)
        if (v > lastShown) { lastShown = v; state.value = v }
    }
}

/** Duration formatter for PlayerScreen. */

@Composable
fun MarqueeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    textAlign: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier,
    marqueeDurationMs: Int = 6000
) {
    var textW by remember { mutableStateOf(0) }
    var viewW by remember { mutableStateOf(0) }
    val overflow = viewW > 0 && textW > viewW
    val dist = (textW - viewW + 24f).coerceAtLeast(1f)

    val anim = remember(text) { Animatable(0f) }
    LaunchedEffect(text, overflow, dist) {
        if (overflow) {
            delay(1200)
            anim.animateTo(
                targetValue = -dist,
                animationSpec = tween(durationMillis = marqueeDurationMs, easing = LinearEasing)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { viewW = it.width },
        contentAlignment = if (overflow) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { result ->
                if (result.hasVisualOverflow) {
                    if (textW != result.size.width) textW = result.size.width
                } else if (textW != 0) textW = 0
            },
            modifier = Modifier.graphicsLayer {
                translationX = if (overflow) anim.value else 0f
            }
        )
    }
}


/** 【V8.21】歌曲规格分段着色标签：FLAC · 24bit · 96kHz · 4609kbps
 *  HiRes（≥24bit 或 ≥88.2kHz）：全段金色，格式加粗；
 *  普通：格式名 accent 色，参数 onSurfaceVariant，HiRes 徽标感不另加框。
 */
