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
fun PlayerCoverArt(
    artUri: String?,
    songTitle: String,
    songArtist: String,
    accentColor: Color,
    isPlaying: Boolean,
    // [V9.20s] 旋转角以 lambda 提供：值在下方 graphicsLayer 块里读取（绘制期），
    // 60fps 旋转只失效封面图层、不再让整个 PlayerScreen 每帧重组。V8.177 试过
    // 「传 Animatable / 在子组件组合期读 .value」都失败（参数不变被跳过 → 停转），
    // graphicsLayer 块的状态读取由图层级 observer 驱动，不会过期（同文件 breathe 缩放即此写法）。
    rotation: () -> Float,
    sizeDp: androidx.compose.ui.unit.Dp,
    glowSizeDp: androidx.compose.ui.unit.Dp,
    onCoverPositioned: ((Offset, Size) -> Unit)? = null,
    onClick: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    onSwipePrevious: () -> Unit = {},
    onSwipeNext: () -> Unit = {},
    // 【V8.4】Crossfade 封面交叉淡化：fadeOverlayUri 非空时叠加浮现（B 轨封面）
    fadeOverlayUri: String? = null,
    fadeOverlayDurationMs: Int = 5000,
    // 【V8.139】与音频同相的过渡进度 0..1（由 PlayerScreen 按 native 启动时刻推出）。
    // 由「重跑整段动画」改为「按进度续接」，B 封面得以在真正交叉之前就开始过渡，不再慢半拍。
    fadeOverlayProgress: Float = 0f,
    // 【V8.207】ACTIVE 阶段由组件自己按帧推进进度：native 启动时刻 + 是否仍在过渡中。
    // 帧时钟放在这里而不是 PlayerScreen 顶层 —— 之前每 16ms 改一次顶层 state，
    // 整页（歌词/VU/进度条/模糊背景）跟着重组 60fps，白掉帧还费电。
    fadeOverlayActive: Boolean = false,
    fadeOverlayStartMs: Long = 0L,
    // 【V8.5】crossfade 交接期间换碟瞬时完成（不做 350ms 换碟动画，B 已通过叠加层全显，避免“变两次”跳变）
    instantCoverSwitch: Boolean = false,
    // [V8.71] Immersive player mode: plain square cover, no rotation, no glow.
    squareCover: Boolean = false,
    noRotation: Boolean = false,
    modifier: Modifier = Modifier
) {
    // [V8.74] Immersive mode: rounded square, not a hard rectangle. The shared-element
    // overlay clip interpolates proportionally (see sharedCoverArt), so the SAME percent
    // keeps the flight and the landing shape identical - no pop on the final frame.
    // [V8.75] 22dp flat was too round for a full-bleed cover (read as a generic card).
    // percent = 5 gives ~11-12dp at the 216-240dp cover sizes we actually render, i.e.
    // the Apple Music / Tidal class of rounding, and it scales with the art size instead
    // of being a fixed dp that looks wrong on both the small and the large layouts.
    // 【2026-11-01】6% -> 10%：**只影响沉浸模式**（squareCover 只在沉浸模式为 true，
    // 普通模式走 CircleShape，一行没动）。按设计稿"优雅大圆角约 24~28dp"：
    // 240dp 封面 10% = 24dp、260dp = 26dp，正落在目标区间。
    // 仍用 percent 而不是固定 dp —— 共享元素飞行的形状插值才不会在落位时跳变。
    val coverShape: androidx.compose.ui.graphics.Shape =
        if (squareCover) RoundedCornerShape(percent = 16) else CircleShape
    // [V8.52] Marks this art as the target end of the official shared-element flight
    // from the mini player. No-op when not hosted by SharedTransitionLayout.
    val sharedCover = Modifier.sharedCoverArt()
    // [V8.52] Predictive-back finger-follow: the official transition only starts after the
    // gesture commits, so while the user is still dragging we offset the art ourselves.
    val coverDragProgress = LocalCoverDragProgress.current
    val coverDragOffsetPx = with(LocalDensity.current) {
        (LocalConfiguration.current.screenHeightDp.dp.toPx() * 0.45f) * coverDragProgress
    }
    // [V8.42] pointerInput(Unit) never re-runs its block, so the lambdas captured there
    // (and whatever THEY capture, e.g. isPlaying at the call site) would stay frozen at
    // first composition. Route every gesture through a fresh-value holder instead.
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestOnSwipePrevious by rememberUpdatedState(onSwipePrevious)
    val latestOnSwipeNext by rememberUpdatedState(onSwipeNext)
    // 【V8.34 封面呼吸悬浮】播放中缓慢呼吸（半周期 4s → 全周期 8s），暂停/停止归位
    val breathe = remember { Animatable(1f) }
    LaunchedEffect(isPlaying, noRotation) {
        if (isPlaying && !noRotation) {
            breathe.snapTo(1f)
            breathe.animateTo(
                1.03f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 3500, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                )
            )
        } else {
            breathe.animateTo(1f, animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing))
        }
    }
    Box(
        modifier = modifier
            .size(glowSizeDp)
            .graphicsLayer {
                // 呼吸缩放（悬浮感核心）
                scaleX = breathe.value
                scaleY = breathe.value
                // [V8.52] follow the finger during predictive back
                translationY = coverDragOffsetPx
            }
            // [V8.42] Same stale-capture / competing-detector fix as PlayerProgress.
            // Tap, double-tap and horizontal swipe used to live on TWO pointerInput(Unit)
            // nodes: detectTapGestures consumed DOWN so the swipe detector's slop pass bailed
            // out (swipes dropped), and both lambdas stayed frozen at first composition.
            // One awaitEachGesture loop now arbitrates all three:
            //   horizontal movement > 100px  -> swipe prev/next
            //   no movement, 2nd tap in time -> double tap
            //   no movement, single tap      -> click
            .pointerInput(Unit) {
                val tapTimeout = viewConfiguration.doubleTapTimeoutMillis
                val moveThreshold = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = 0f
                    var total = 0f
                    var swiping = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id }
                        if (ch == null) break
                        val dx = ch.position.x - down.position.x
                        val dy = ch.position.y - down.position.y
                        moved = maxOf(moved, abs(dx), abs(dy))
                        if (moved > moveThreshold) {
                            total = dx
                            swiping = true
                        }
                        if (swiping && abs(dx) > abs(dy)) ch.consume()
                        if (!ch.pressed) break
                    }
                    if (swiping) {
                        if (total <= -100f) latestOnSwipeNext()
                        else if (total >= 100f) latestOnSwipePrevious()
                    } else if (moved <= moveThreshold) {
                        // Still a tap: give the user the double-tap window before firing click.
                        val isDouble = withTimeoutOrNull(tapTimeout) {
                            val d2 = awaitFirstDown(requireUnconsumed = false)
                            var m2 = 0f
                            while (true) {
                                val e2 = awaitPointerEvent()
                                val c2 = e2.changes.firstOrNull { it.id == d2.id }
                                if (c2 == null) break
                                m2 = maxOf(
                                    m2,
                                    abs(c2.position.x - d2.position.x),
                                    abs(c2.position.y - d2.position.y)
                                )
                                if (m2 > moveThreshold) {
                                    c2.consume()
                                    return@withTimeoutOrNull false
                                }
                                if (!c2.pressed) break
                            }
                            m2 <= moveThreshold
                        }
                        if (isDouble == true) latestOnDoubleTap() else latestOnClick()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Glow ring behind the art (omitted in immersive square mode)
        if (!squareCover) {
            Box(
                modifier = Modifier
                    .size(glowSizeDp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.08f))
            )
        }
        // 始终旋转（角度连续累积，暂停/切歌不归零），换碟动画发生在旋转层内部
        // [V8.55] The shared-element marker lives HERE, on the stable container, instead of
        // on the cover Image inside AnimatedContent. On a track change AnimatedContent keeps
        // the outgoing AND incoming cover composed at the same time; both carried the same
        // shared key, so the framework saw a match and hoisted them into the transition
        // overlay - the old cover popped out of this rotating box (it looked like it flew
        // away) and the overlay attach/detach cost a frame. One marker on a container that
        // never leaves composition fixes both.
        Box(
            modifier = Modifier
                .size(sizeDp)
                // [V9.20s] rotate() 在组合期读角度 → 每帧重组；graphicsLayer 块在绘制期读，
                // 只失效图层。视觉与 rotate() 完全一致（rotate 本身就是 graphicsLayer 封装）。
                .then(if (noRotation) Modifier else Modifier.graphicsLayer { rotationZ = rotation() })
                // [V8.76] 沉浸模式封面：加一层极淡的主色调扩散阴影（soft drop shadow），
                // 让它"浮"在毛玻璃背景之上而不是平铺贴上去。shadow 的 ambient/spot 取
                // accentColor（API28+ 着色，以下自动退化为中性阴影），比自绘 blur 便宜且
                // 不依赖 API31 的 RenderEffect。旋转模式不加：阴影会跟着封面一起转。
                .then(
                    if (squareCover) {
                        // [V8.76] ambientColor/spotColor 的 shadow 重载只在 API 28+ 生效
                        // （底层是 RenderNode.setAmbientShadowColor）；低版本退化为中性阴影，
                        // 不会崩，所以按版本分支即可，不需要自绘 blur。
                        if (android.os.Build.VERSION.SDK_INT >= 28) {
                            Modifier.shadow(
                                elevation = 14.dp,
                                shape = coverShape,
                                clip = false,
                                ambientColor = accentColor.copy(alpha = 0.62f),
                                spotColor = accentColor.copy(alpha = 0.78f)
                            )
                        } else {
                            Modifier.shadow(elevation = 14.dp, shape = coverShape, clip = false)
                        }
                    } else Modifier
                )
                .then(sharedCover)
        ) {
            if (artUri.isNullOrEmpty()) {
                // V8.92 传页面 accentColor：无封面歌时它是全局主题 primary（Material You），
                // 不再被播放器页写死的 SDWDarkColorScheme.primary 锁成常量 AccentBlue。
                DefaultCoverImage(songTitle, songArtist, Modifier.size(sizeDp), shape = coverShape, tintColor = accentColor)
            } else {
                // CD 换碟：旧碟缩小淡出、新碟放大淡入（绕中心缩放，旋转无关，方向稳定）
                // crossfade 交接期间（instantCoverSwitch=true）瞬时完成，不做换碟动画
                AnimatedContent(
                    targetState = artUri,
                    transitionSpec = {
                        if (instantCoverSwitch) {
                            // 【V8.208】不能用 fadeIn(tween(0)) 当"瞬时"：0ms 的动画仍然有
                            // 起始帧，那一帧新封面 alpha=0，底下 DefaultCoverImage（默认
                            // 唱片图标）就透出来了 —— 交叉淡化交接瞬间看到的"闪一下"就是它。
                            // EnterTransition.None 直接跳过动画，新封面当帧即满不透明。
                            EnterTransition.None.togetherWith(ExitTransition.None)
                        } else {
                            // 【V8.5】换碟改为交叉淡化：旧碟淡出同时新碟淡入（无空窗、无缩放跳变），
                            // 观感更接近“两张封面平滑过渡”，而非旧碟缩走再放新碟
                            // [V8.44] spatial scale springs, opacity stays tween
                            (fadeIn(tween(280, easing = FastOutSlowInEasing)) +
                                    scaleIn(
                                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                        initialScale = 0.90f
                                    ))
                                .togetherWith(
                                    fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                            scaleOut(
                                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                                targetScale = 1.04f
                                            )
                                )
                        }
                    },
                    label = "coverSwitch"
                ) { uri ->
                    Box(modifier = Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
                        DefaultCoverImage(songTitle, songArtist, Modifier.size(sizeDp), shape = coverShape, tintColor = accentColor)
                        // [V8.56] Shared request: identical to the mini player's, so the
                        // flight's destination and origin hit ONE decoded bitmap in the
                        // memory cache instead of two independently decoded copies.
                        // V8.66 flight tier: destination of the flight; same bitmap as
                        // the mini player's so the shared element never re-decodes.
                        val coverPainter = rememberSharedCoverPainter(uri, big = true)
                        Image(
                            painter = coverPainter,
                            contentDescription = stringResource(R.string.player_album_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(sizeDp)
                                .clip(coverShape)
                                .then(
                                    if (onCoverPositioned != null) {
                                        Modifier.onGloballyPositioned { coords ->
                                            onCoverPositioned(
                                                Offset(coords.positionInWindow().x, coords.positionInWindow().y),
                                                Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                                            )
                                        }
                                    } else Modifier
                                )
                        )
                    }
                }
            }
            // 【V8.4】Crossfade 封面交叉淡化：B 轨封面从 A 封面下方浮现（同尺寸圆角裁剪）
            // 【V8.5】alpha 从 0 启动渐显（Animatable），避免叠加层一出现就全显造成“提前变一次”
            if (!fadeOverlayUri.isNullOrEmpty()) {
                // 【V8.207】帧时钟下沉到本组件：只有这几行会跟着 tick 重组，
                // 不再把整个播放页拖进 60fps 的 recompose。
                var phaseTick by remember { mutableLongStateOf(0L) }
                LaunchedEffect(fadeOverlayActive, fadeOverlayStartMs) {
                    while (isActive && fadeOverlayActive && fadeOverlayStartMs > 0L) {
                        phaseTick = android.os.SystemClock.elapsedRealtime()
                        delay(16)
                    }
                }
                // 【V8.139】相位驱动：目标 alpha 直接由进度推出（0→1），用短 tween 平滑帧间跳变。
                // 进度由 UI 按 native startedAtMs 计算，因此画面与音频严格同相。
                val phaseProgress = if (fadeOverlayActive && fadeOverlayStartMs > 0L) {
                    val d = fadeOverlayDurationMs.coerceIn(1000, 15000).toFloat()
                    ((phaseTick - fadeOverlayStartMs).toFloat() / d).coerceIn(0f, 1f)
                } else fadeOverlayProgress
                val overlayTarget = phaseProgress.coerceIn(0f, 1f)
                val overlayAlpha by animateFloatAsState(
                    targetValue = overlayTarget,
                    animationSpec = tween(180, easing = LinearEasing),
                    label = "xfadeCoverAlpha"
                )
                Box(modifier = Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
                    // V8.66 big tier: this overlay is drawn at the very same sizeDp as the
                    // main art, so it belongs to the flight tier and reuses its cache entry.
                    val overlayPainter = rememberSharedCoverPainter(fadeOverlayUri, big = true)
                    Image(
                        painter = overlayPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(sizeDp)
                            .clip(coverShape),
                        alpha = overlayAlpha
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerSongInfo(
    artist: String,
    format: String,
    textAccentColor: Color,
    onArtistClick: (String) -> Unit = {}
) {
    val artists = remember(artist) { splitArtists(artist) }
    val artistShadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1f), blurRadius = 6f)
    // 【V8.4】修复：整体居中——artist 不撑满（fill=false），格式徽章紧跟，整行 Arrangement.Center
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(top = 4.dp).fillMaxWidth()
    ) {
        // 【2026-09-02】固定单行：多歌手只显示前 3 个 + "…"，整体单行。
        // 之前多歌手走 FlowRow 换行 → 歌手多时撑成多行 → 下半部被移位。
        // 【V8.xxx】每个歌手单独可点：点哪个跳哪个歌手列表，不再只跳第一个。
        // 分隔符 " · " 与占位符 "…" 不可点；整段仍单行居中、不撑高。
        val displayArtists = if (artists.isEmpty()) emptyList() else if (artists.size <= 3) artists else artists.take(3) + listOf("…")
        if (displayArtists.isEmpty()) {
            Text(
                " ",
                style = MaterialTheme.typography.bodyLarge.copy(shadow = artistShadow),
                color = textAccentColor,
                maxLines = 1
            )
        } else {
            displayArtists.forEachIndexed { idx, name ->
                if (idx > 0) {
                    Text(
                        " · ",
                        style = MaterialTheme.typography.bodyLarge.copy(shadow = artistShadow),
                        color = textAccentColor.copy(alpha = 0.6f),
                        maxLines = 1
                    )
                }
                if (name == "…") {
                    Text(
                        "…",
                        style = MaterialTheme.typography.bodyLarge.copy(shadow = artistShadow),
                        color = textAccentColor,
                        maxLines = 1
                    )
                } else {
                    Text(
                        name.ifEmpty { " " },
                        style = MaterialTheme.typography.bodyLarge.copy(shadow = artistShadow),
                        color = textAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onArtistClick(name) }
                    )
                }
            }
        }
        // [V8.125] 歌手右侧的歌曲格式徽章（FLAC / MP3 / M4A…）已按要求移除。
        // 格式信息仍在播放页下方的 SongSpecLabel 规格行显示（含位深/采样率/码率）。
    }
}

/** Full song header: title + artist + format, portrait style. */

@Composable
fun PlayerSongHeader(
    title: String,
    artist: String,
    format: String,
    textAccentColor: Color,
    onArtistClick: (String) -> Unit = {}
) {
    Text(
        title.ifEmpty { stringResource(R.string.player_not_playing) },
        // [V8.115] 与 PlayerScreen 保持一致的歌名样式（调小调细 + 柔和白）。
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Light),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    PlayerSongInfo(
        artist = artist,
        format = format,
        textAccentColor = textAccentColor,
        onArtistClick = onArtistClick
    )
}

/** Progress bar + time labels. */

@Composable
fun PlayerProgress(
    progressFraction: Float,
    durationMs: Long,
    positionMs: Long,
    accentColor: Color,
    onSeekTo: (Float) -> Unit,
    /** 【M3 Expressive】是否正在播放：决定波浪是否流动 / 振幅是否饱满（暂停时波会"躺平"）。 */
    isPlaying: Boolean = true,
    /**
     * 【V8.184】歌曲规格标签插槽（FLAC · 24bit · 44.1kHz · 1462kbps）。
     * 原来它在进度条下方独占一整行居中，与「时长」不在同一水平线上、整体偏下。
     * 现在并入进度条下面那行时间文字，与「时长」同水平行、并在两侧时间之间水平居中（V8.186）。
     */
    specSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var sliderValue by remember { mutableFloatStateOf(progressFraction) }
    var isDragging by remember { mutableStateOf(false) }
    // [V8.84] Released thumb coasts to a stop instead of freezing dead. The exit velocity
    // of the drag is fed into a decaying under-damped spring, so the cursor overshoots a
    // hair past the release point, swings back through it and settles ("阻尼振荡晃动半下").
    // Purely visual: the seek value itself is untouched, no audio behaviour changes.
    val settleOffset = remember { Animatable(0f) }
    val settleScope = rememberCoroutineScope()

    // [V8.42] STALE-CAPTURE FIX
    // The two pointerInput(Unit) blocks below are re-used by Compose:
    // SuspendPointerInputElement.equals() compares only the keys, so with key = Unit
    // the node is ActionReuse'd and update() is never called -> the lambda captured at
    // FIRST composition is kept forever. Because the caller's lambda closes over
    // durationMs, every seek after the first song used a STALE duration
    // (=> tap at 50% landed at staleDur*0.5, often near the end of the track).
    // Read the latest lambda at gesture time instead.
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    // Sync external progress into slider when not dragging
    LaunchedEffect(progressFraction) {
        if (!isDragging) {
            sliderValue = progressFraction.coerceIn(0f, 1f)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (durationMs > 0) {
            // 【M3 Expressive】波浪播放条（替代原来的液态实心条 + 圆 thumb）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    // [V8.42] Single unified gesture handler.
                    // Previously detectTapGestures + detectHorizontalDragGestures lived on TWO
                    // separate pointerInput(Unit) modifiers. detectTapGestures consumes the DOWN
                    // event, which made the drag detector's slop/cancellation pass bail out, so
                    // slow finger drags were frequently dropped (measured: 0/6 slow drags vs
                    // 4/4 fast programmatic swipes). Merging both into one awaitEachGesture loop
                    // lets tap and drag cooperate. We only consume after the gesture is clearly
                    // horizontal, so the parent vertical scroll still works, and a non-tap,
                    // non-horizontal gesture (a scroll) deliberately does NOT seek on release.
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = size.width.toFloat()
                            if (w <= 0f) return@awaitEachGesture
                            var dragging = false
                            var moved = 0f
                            // [V8.84] two-sample velocity used by the release settle
                            var lastX = down.position.x
                            var lastT = down.uptimeMillis
                            var lastV = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id }
                                if (ch == null) {
                                    if (dragging) isDragging = false
                                    return@awaitEachGesture
                                }
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                moved = maxOf(moved, abs(dx), abs(dy))
                                if (!dragging &&
                                    abs(dx) > viewConfiguration.touchSlop &&
                                    abs(dx) > abs(dy)
                                ) {
                                    dragging = true
                                    isDragging = true
                                }
                                if (dragging) {
                                    ch.consume()
                                    sliderValue = (ch.position.x / w).coerceIn(0f, 1f)
                                    val dt = ch.uptimeMillis - lastT
                                    if (dt > 0L) lastV = (ch.position.x - lastX) / (dt / 1000f)
                                    lastX = ch.position.x
                                    lastT = ch.uptimeMillis
                                }
                                if (!ch.pressed) {
                                    if (dragging) {
                                        latestOnSeekTo(sliderValue)
                                        isDragging = false
                                        // [V8.84] drag exit velocity -> damped settle
                                        val nudge = (lastV / w * 0.03f).coerceIn(-0.05f, 0.05f)
                                        if (nudge != 0f) {
                                            settleScope.launch {
                                                settleOffset.snapTo(nudge)
                                                settleOffset.animateTo(
                                                    0f,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.45f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        }
                                    } else if (moved <= viewConfiguration.touchSlop) {
                                        // plain tap -> seek to the tapped position
                                        latestOnSeekTo(
                                            (down.position.x / w).coerceIn(0f, 1f)
                                        )
                                    }
                                    // else: vertical scroll / cancelled -> do not seek
                                    return@awaitEachGesture
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // 【M3 Expressive】波浪播放条：已播段是正弦波（粗），未播段细直线，
                // 播放头是一根竖短线游标；暂停时波平、拖动时波更"跳"。
                // [V8.84] 松手后的阻尼摆动照旧叠在进度值上。
                val fillFrac = (sliderValue + settleOffset.value).coerceIn(0f, 1f)
                ExpressiveWavyProgress(
                    fraction = fillFrac,
                    color = accentColor,
                    active = isPlaying,
                    dragging = isDragging,
                    unplayedTrack = true,
                    trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.20f),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 【V8.186】两侧时间列固定等宽，规格列才能真正落在整行正中（否则时长比进度时间宽时
            // 中间列会整体左移，看着又偏右）。minWidth 兜住极端字体缩放，不挤压规格列。
            Text(
                formatDurationPlayer(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                textAlign = TextAlign.Start,
                modifier = Modifier.widthIn(min = 44.dp)
            )
            // 【V8.184/186】歌曲规格与「时长」同一水平行：在两侧时间列之间水平居中。
            // 时长本身不参与 weight，空间不足时只会被规格的 Ellipsis 挤压，时间永远不被压掉。
            if (specSlot != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) { specSlot() }
            }
            Text(
                formatDurationPlayer(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(min = 44.dp)
                    .padding(start = if (specSlot != null) 6.dp else 0.dp)
            )
        }
    }
}


/**
 * 走带区五个键（随机 / 上曲 / 播放 / 下曲 / 循环）。
 *
 * 尺寸与铺法全部取自 SDWTransport，四个布局不要再自己传 playButtonSize，
 * 否则竖屏和沉浸模式会逐渐长歪（历史上出现过 64 / 52 / 48 三种直径）。
 *
 * @param onInteract 播报「用户碰了走带区」，供自动隐藏逻辑刷新计时。
 */
/**
 * 【V8.380】DJ 模式走带：只有三个键 —— 播放 / 暂停 / 下一曲。
 *
 * 用户原话：「DJ模式的界面就是和那个我们的沉浸模式一样，只不过按键不一样，
 * 只需要播放键、暂停键和切歌下一曲三个案件」。
 *
 * 之前给 DJ 做了一整套独立界面（横屏卡片 / 竖屏卡片 / 彩虹频谱 / 整曲波形 /
 * 切片标记 / BPM 读数），用户反馈「太复杂」。DJ 的价值在**引擎自动混音**，
 * 界面只需要能播、能停、能切下一首 —— 决策信息不需要暴露给用户。
 *
 * 播放/暂停做成两个独立键（不是可切换的单键），按用户明确要求。
 */

/**
 * 【V12.0 P2】智能电台 Set 弧线的极简指示：一条细能量弧线（暖场低→高峰→收尾低），
 * 一个小游标标当前位置，右侧一个阶段名。克制：不恢复 V8.380 下线的复杂 DJ 可视化。
 */
@Composable
fun RadioArcIndicator(
    progress: com.sdw.music.player.core.audio.playback.RadioProgress,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    if (!progress.enabled || progress.total <= 0) return
    val phaseLabel = stringResource(when (progress.phase) {
        0 -> R.string.radio_phase_warmup
        1 -> R.string.radio_phase_build
        2 -> R.string.radio_phase_peak
        else -> R.string.radio_phase_cooldown
    })
    // 【弧线风格】与 SetPlanner.arcAt 共用同一曲线，"看到的"就是"听到的"能量走向。
    val arcBase = accentColor.copy(alpha = 0.26f)
    val style = progress.arcStyle
    // arcAt 返回能量(0..1，越高越嗨)，映射到画布 y：能量高→靠上(0.12h)，低→靠下(0.82h)。
    fun yAt(f: Float): Float {
        val e = com.sdw.music.player.core.audio.playback.SetPlanner.arcAt(f, style)
        return 0.82f - e.coerceIn(0f, 1f) * 0.70f
    }
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(modifier = Modifier.weight(1f).height(18.dp)) {
            val w = size.width
            val h = size.height
            val n = 48
            val pts = (0..n).map { i -> val f = i / n.toFloat(); Offset(w * f, h * yAt(f)) }
            // 底弧（淡）
            for (i in 0 until n) {
                drawLine(arcBase, pts[i], pts[i + 1], strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // 已走过段（实色）
            val upto = (progress.fraction * n).toInt()
            for (i in 0 until upto) {
                drawLine(accentColor, pts[i], pts[i + 1], strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // 游标：白心 + 主题色描边
            val cx = w * progress.fraction
            val cy = h * yAt(progress.fraction)
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(accentColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
        }
        Text(
            text = "$phaseLabel ${progress.cursor + 1}/${progress.total}",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DjTransportBar(
    isPlaying: Boolean,
    accentColor: Color,
    /** 有封面时下一曲键按封面色取色；无封面回落主题色。 */
    hasCoverColor: Boolean = false,
    /** 【V12.0 P2】电台进度；非 null 时在按键上方显示极简弧线。 */
    radioProgress: com.sdw.music.player.core.audio.playback.RadioProgress? = null,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    playButtonSize: Dp = SDWTransport.Play,
    onInteract: () -> Unit = {}
) {
    val stepSize = SDWTransport.Step
    val cs = MaterialTheme.colorScheme
    // 【V12.0 智能电台】极简入口：一个无背景的小图标键，开启后按主题色常亮。
    // 与设置页共用同一 pref，Service 侧惰性感知；点一下即以当前歌为种子开播整条 Set。
    val radioContext = LocalContext.current
    var radioOn by remember {
        mutableStateOf(radioContext.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
            .getBoolean("radio_mode_enabled", false))
    }
    DisposableEffect(radioContext) {
        val prefs = radioContext.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "radio_mode_enabled") radioOn = prefs.getBoolean("radio_mode_enabled", false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // 【M3 Expressive】DJ 走带三键与 PlayerControlBar 同一套层级：
    //   「当前该按的那个」（暂停态→播放 / 播放态→暂停）做成 Filled（accent，hero），
    //   另一个落回 FilledTonal（surfaceContainerHigh）；下一曲恒定 secondaryContainer（第二层）。
    //   三者都走官方 IconButtonShapes：按下圆→方圆 morph。
    //   注：按用户明确要求，播放/暂停是两个独立键（非可切换单键），此处保持两个独立键。
    // 【V12.0】用户要求：DJ 键一律无圆形背景，只有图标；"当前该按的键"用主题色高亮区分。
    val dimColor = cs.onSurfaceVariant.copy(alpha = 0.55f)
    Column(modifier = modifier) {
    if (radioProgress != null) {
        RadioArcIndicator(radioProgress, accentColor)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 播放（暂停态时高亮）
        IconButton(
            onClick = { onInteract(); onPlay() },
            modifier = Modifier.size(stepSize),
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (!isPlaying) accentColor else dimColor
            )
        ) {
            Icon(Icons.Default.PlayArrow, stringResource(R.string.action_play), modifier = Modifier.size(34.dp))
        }
        // 暂停（播放态时高亮）
        IconButton(
            onClick = { onInteract(); onPause() },
            modifier = Modifier.size(stepSize),
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (isPlaying) accentColor else dimColor
            )
        ) {
            Icon(Icons.Default.Pause, stringResource(R.string.action_pause), modifier = Modifier.size(34.dp))
        }
        // 下一曲
        IconButton(
            onClick = { onInteract(); onNext() },
            modifier = Modifier.size(stepSize),
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (hasCoverColor) accentColor else cs.onSurfaceVariant
            )
        ) {
            Icon(Icons.Default.SkipNext, stringResource(R.string.player_next), modifier = Modifier.size(32.dp))
        }
        // 【V12.0 智能电台】✨ 键：关闭时无背景小键（不抢层级），开启时填色高亮，一眼可见开关态。
        // 点击直接调 Service.setRadioEnabled 立刻规划生效 + Toast 提示（原来只写 pref 要等切歌才反应）。
        val radioToggle = {
            onInteract()
            val next = !radioOn
            val svc = com.sdw.music.player.core.audio.playback.MusicService.instance
            if (svc != null) {
                svc.setRadioEnabled(next)
            } else {
                // 服务未连接时也要落 pref，下次起播自动生效
                radioContext.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("radio_mode_enabled", next).apply()
            }
            radioOn = next
            Toast.makeText(
                radioContext,
                if (next) R.string.radio_toast_on else R.string.radio_toast_off,
                Toast.LENGTH_SHORT
            ).show()
        }
        IconButton(
            onClick = radioToggle,
            modifier = Modifier.size(stepSize),
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (radioOn) accentColor else dimColor
            )
        ) {
            Icon(Icons.Default.AutoAwesome, stringResource(R.string.action_radio), modifier = Modifier.size(26.dp))
        }
    }
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerControlBar(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    isPlaying: Boolean,
    accentColor: Color,
    /** 有封面时次级按键（上/下一曲、随机/循环激活态）按封面色取色；无封面回落主题色。 */
    hasCoverColor: Boolean = false,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    /** [2026-10-22] 防呆：队列只剩一首时下一首/上一首必重播，置灰提示（仍可点，服务端弹说明）。 */
    canSkip: Boolean = true,
    modifier: Modifier = Modifier,
    playButtonSize: Dp = SDWTransport.Play,
    /** 【V9.38】沉浸模式：去掉按键圆形底色，只让图标本身带封面色（避免大块亮圆压在画面上）。 */
    flatIcons: Boolean = false,
    /** [2026-11-30] 紧凑档：横屏双栏右栏专用，按钮缩一档与窄面板协调；竖屏不传保持原尺寸。 */
    compact: Boolean = false,
    onInteract: () -> Unit = {}
) {
    // [2026-11-30] compact：横屏右栏仅 40% 宽，默认 72/56/48dp 三键过大；缩到 56/46/40dp。
    val sideSize = if (compact) 40.dp else SDWTransport.Side
    val stepSize = if (compact) 46.dp else SDWTransport.Step
    val effPlaySize = if (compact) 56.dp else playButtonSize
    val stepIconSize = if (compact) 26.dp else 32.dp
    val sideIconSize = if (compact) 22.dp else 26.dp
    val cs = MaterialTheme.colorScheme
    // 【M3 Expressive】按键层级：
    //   主播放键 = Filled（实心 accent，最大，视觉焦点）
    //   上/下一曲 = FilledTonal（secondaryContainer 系，有容器但不是主色，做第二层）
    //   随机/循环 = FilledTonal，开时升到 primaryContainer（"激活"态），关时落回 surfaceContainerHigh
    //   三者都走官方 IconButtonShapes：按下时圆→方圆（Expressive 的 shape morph）。
    // 不再是"透明底 + 白图标"——官方 Expressive 的按键一律是有容器的。
    // 【M3 Expressive · 封面色跟随】有封面时，上/下一曲容器与内容色按封面色 accentColor
    // 与主题基色做 45% 混合，让整排按键都带封面色调；无封面时完全保持原主题色（回退）。
    // 【M3 Expressive · 封面色跟随】走带键（上/下一曲、随机/循环激活态）一律按封面色 accentColor 取色，
    // 与主播放键保持一致：有封面带封面色调，无封面时 accentColor 回落主题 primary，混合出中性 secondary 调。
    // [2026-10-29] 上/下一曲也改成纯封面色（原来是「封面色 45% 混主题 secondaryContainer」，
    // 混完偏灰，和实心封面色的播放键对不上）。图标按封面明度自动取深/浅。
    // 【V9.38】沉浸模式 flatIcons：容器全透明、图标直接用封面色（无背景圆）；
    // 普通模式保持原样（上/下一曲 72% 封面色圆底 + 播放键实心圆）。
    val stepContainer = if (flatIcons) Color.Transparent else accentColor.copy(alpha = 0.72f)
    val stepContent = if (flatIcons) {
        accentColor
    } else if (accentColor.luminance() > 0.5f) Color(0xFF101114) else Color.White
    val playContainer = if (flatIcons) Color.Transparent else accentColor
    val playContent = if (flatIcons) {
        accentColor
    } else if (accentColor.luminance() > 0.5f) Color(0xFF101114) else Color.White
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 随机（[2026-10-29] 透明背景：不再顶着一块灰容器，开关只靠图标颜色区分——
        // 开 = 封面主色实心图标，关 = 中性 onSurfaceVariant。走带区因此少两块亮斑，
        // 视觉重心回到中间的播放键。）
        FilledTonalIconButton(
            onClick = { onInteract(); onToggleShuffle() },
            modifier = Modifier.size(sideSize),
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = Color.Transparent,
                contentColor = if (shuffleEnabled) accentColor else cs.onSurfaceVariant
            )
        ) {
            Icon(
                if (shuffleEnabled) Icons.Default.ShuffleOn else Icons.Default.Shuffle,
                null,
                modifier = Modifier.size(sideIconSize)
            )
        }
        // 上一曲
        FilledTonalIconButton(
            onClick = { onInteract(); onPrevious() },
            modifier = Modifier.size(stepSize).alpha(if (canSkip) 1f else 0.38f),
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = stepContainer,
                contentColor = stepContent
            )
        ) {
            Icon(Icons.Default.SkipPrevious, stringResource(R.string.player_previous), modifier = Modifier.size(stepIconSize))
        }
        Spacer(Modifier.width(6.dp))
        // Play/Pause 标准切换 — isPlaying 现走 MusicService 权威状态（DAC/Oboe 真实值），
        // 不再依赖 ExoPlayer JNI 延迟，可以安全按状态切换图标
        val playInteraction = remember { MutableInteractionSource() }
        val isPressed by playInteraction.collectIsPressedAsState()
        // [V8.44] one driver for the whole play/pause morph: icon crossfade,
        // icon rotation and button scale can no longer drift apart.
        val playT = updateTransition(targetState = isPlaying, label = "playToggle")
        val pauseProgress by playT.animateFloat(
            transitionSpec = {
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "pauseProgress"
        ) { playing -> if (playing) 1f else 0f }
        val iconSpin by playT.animateFloat(
            transitionSpec = {
                spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "iconSpin"
        ) { playing -> if (playing) 0f else -90f }
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed) 0.90f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "playPress"
        )
        FilledIconButton(
            onClick = { onInteract(); if (isPlaying) onPause() else onPlay() },
            interactionSource = playInteraction,
            // 【M3 Expressive】官方 shape morph：静止圆形，按下向方圆过渡
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier
                .size(effPlaySize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
            colors = IconButtonDefaults.filledIconButtonColors(
                // 【V9.38】沉浸 flatIcons：透明底 + 封面色图标（无背景圆）
                containerColor = playContainer,
                contentColor = playContent
            )
        ) {
            // [V8.44] both glyphs coexist and cross-fade off pauseProgress
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.action_play),
                    modifier = Modifier
                        .size(effPlaySize * 0.45f)
                        .graphicsLayer {
                            alpha = 1f - pauseProgress
                            rotationZ = iconSpin + 90f
                        }
                )
                Icon(
                    Icons.Default.Pause,
                    contentDescription = stringResource(R.string.action_pause),
                    modifier = Modifier
                        .size(effPlaySize * 0.45f)
                        .graphicsLayer {
                            alpha = pauseProgress
                            rotationZ = iconSpin
                        }
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        // 下一曲
        FilledTonalIconButton(
            onClick = { onInteract(); onNext() },
            modifier = Modifier.size(stepSize).alpha(if (canSkip) 1f else 0.38f),
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = stepContainer,
                contentColor = stepContent
            )
        ) {
            Icon(Icons.Default.SkipNext, stringResource(R.string.player_next), modifier = Modifier.size(stepIconSize))
        }
        // 循环（[2026-10-29] 同随机键：透明背景，开 = 封面主色图标）
        FilledTonalIconButton(
            onClick = { onInteract(); onCycleRepeat() },
            modifier = Modifier.size(sideSize),
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = Color.Transparent,
                contentColor = if (repeatMode != Player.REPEAT_MODE_OFF) accentColor else cs.onSurfaceVariant
            )
        ) {
            Icon(
                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                null,
                modifier = Modifier.size(sideIconSize)
            )
        }
    }
}

/**
 * 底部四键（歌词 / DSP / 收藏 / 分享）的空闲自动隐藏开关。
 *
 * 播放时手上多半是空的，这排按钮多数时候只是占着一块亮斑。做法是：任何交互（走带键、
 * 拖动进度、或者直接点这块区域）把计时归零；连续空闲满 delayMs 就把整排淡出，
 * 只留位置不留像素，所以上面的进度条和五键的行位置一动不动，不会「抖」。
 *
 * 淡出后加了一层吃点击的覆盖层：这一下的触摸只负责唤回，不会误触到下面的收藏/分享。
 * 淡出期间四个按钮同时 enabled=false，即使覆盖层没拦住也不会误动作。
 */

class BottomAutoHide(delayMs: Long) {
    /** 构造函数参数只在初始化表达式里可见，成员函数要用得另存一份。 */
    private val timeoutMs = delayMs
    private val visible = mutableStateOf(true)
    private var lastPokeAt = SystemClock.elapsedRealtime()

    /** 当前是否显示（只读，在 composable 里读 .value 才会参与重组）。 */
    val isVisible: Boolean get() = visible.value

    /** 松一拍：刷新计时，必要时立刻回到可见。 */
    fun poke() {
        lastPokeAt = SystemClock.elapsedRealtime()
        if (!visible.value) visible.value = true
    }

    /** 由 ticker 每 300ms 调一次，超时就淡出。 */
    fun tick() {
        if (visible.value && SystemClock.elapsedRealtime() - lastPokeAt > timeoutMs) {
            visible.value = false
        }
    }
}


@Composable
fun rememberBottomAutoHide(enabled: Boolean, delayMs: Long = 4500L): BottomAutoHide {
    val controller = remember(enabled) { BottomAutoHide(delayMs) }
    // 关掉开关的那一刻把人叫回来，否则四颗键就永久消失了
    LaunchedEffect(enabled) { controller.poke() }
    LaunchedEffect(enabled, delayMs) {
        if (!enabled) return@LaunchedEffect
        while (isActive) {
            delay(300)
            controller.tick()
        }
    }
    return controller
}

/**
 * 底部四/五键。44dp 圆 + SpaceEvenly 铺满，与走带区同一套铺法逻辑。
 *
 * 【V8.212】onDjTrigger 非空时在 DSP 与收藏之间多一颗 ⚡ DJ 键：不等候选窗口/
 * 拍点对齐，点了当下就走一次 DJ 交叉切歌（与设置页「立即触发」同义，现场比对用）。
 * 被挡（总开关关/正在过渡/DAC 独占/暂停/单曲循环）时 Toast 说明原因。
 * 传 null（如歌曲列表迷你播放器）则不显示，布局退回四键。
 *
 * @param autoHide 传了就启用自动隐藏，null 则常驻显示。
 */

// 【V8.310】Beat Jump 键用 Box+combinedClickable（IconButton 无 onLongClick），
// combinedClickable 属 ExperimentalFoundationApi → 本函数需显式 OptIn。
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerBottomActions(
    eqEnabled: Boolean,
    isCurrentSongFavorite: Boolean,
    onNavigateToLyrics: () -> Unit,
    onToggleEqualizer: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    autoHide: BottomAutoHide? = null,
    onDjTrigger: (() -> Boolean)? = null,
    /** [2026-11-30] 紧凑档：横屏双栏右栏专用，底部四键 46→38dp；竖屏不传保持原尺寸。 */
    compact: Boolean = false
) {
    val bottomSize = if (compact) 38.dp else 46.dp
    val hidden = autoHide?.isVisible?.not() ?: false
    val alpha by animateFloatAsState(
        targetValue = if (hidden) 0f else 1f,
        animationSpec = tween(220),
        label = "bottomActionsFade"
    )
    // stringResource 只能在 @Composable 上下文里取，click{} 里用预取好的字符串
    val context = androidx.compose.ui.platform.LocalContext.current
    val djBlockedMsg = stringResource(R.string.settings_dj_manual_trigger_blocked)
    val djNoServiceMsg = stringResource(R.string.dj_reason_service_not_connected)
    Box(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().alpha(alpha),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // [2026-10-29] 底部按键整排统一吃封面主色：原先 idle 态是「封面色 50% 混主题
            // secondaryContainer」、DSP 开混 primaryContainer、收藏开混 errorContainer，
            // 一颗键一个色系，看起来很乱。现在全部由 accentColor 派生：
            //   关 = 封面色 @0.42（淡淡一层封面色调，仍是玻璃感的薄片）
            //   开 = 封面色实心（一眼能看出激活，但不会跳进别的色系）
            // 图标按封面明度自动取深/浅，浅封面也不会糊。
            val onAccent = if (accentColor.luminance() > 0.5f) Color(0xFF101114) else Color.White
            val smallContainer = accentColor.copy(alpha = 0.42f)
            val smallContent = onAccent
            val smallActive = accentColor
            FilledTonalIconButton(
                onClick = { autoHide?.poke(); onNavigateToLyrics() },
                enabled = !hidden,
                modifier = Modifier.size(bottomSize),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = smallContainer,
                    contentColor = smallContent
                )
            ) {
                Icon(Icons.Default.Lyrics, stringResource(R.string.player_lyrics), modifier = Modifier.size(22.dp))
            }
            FilledTonalIconButton(
                onClick = { autoHide?.poke(); onToggleEqualizer() },
                enabled = !hidden,
                modifier = Modifier.size(bottomSize),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (eqEnabled) smallActive else smallContainer,
                    contentColor = if (eqEnabled) onAccent else smallContent
                )
            ) {
                Icon(
                    Icons.Default.Equalizer, stringResource(R.string.title_dsp_equalizer),
                    modifier = Modifier.size(22.dp)
                )
            }
            FilledTonalIconButton(
                onClick = { autoHide?.poke(); onToggleFavorite() },
                enabled = !hidden,
                modifier = Modifier.size(bottomSize),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isCurrentSongFavorite) smallActive else smallContainer,
                    contentColor = if (isCurrentSongFavorite) onAccent else smallContent
                )
            ) {
                Icon(
                    if (isCurrentSongFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    null,
                    modifier = Modifier.size(22.dp)
                )
            }
            // 【V8.212】DJ 立即切歌键：与设置页「立即触发」同一入口 triggerCrossfadeNow()，
            // 被挡时 Toast 说明原因并落调试日志（同设置页的处理，方便现场排查）。
            if (onDjTrigger != null) {
                FilledTonalIconButton(
                    onClick = {
                        autoHide?.poke()
                        val ok = onDjTrigger.invoke()
                        if (!ok) {
                            // 【V8.271】带上服务端给出的具体原因（旧版只有一句「未触发」）
                            // 【V8.274】服务未连接时也给一句明确原因；文案走 stringResource
                            val svc = com.sdw.music.player.core.audio.playback.MusicService.instance
                            val reason = svc?.lastManualTriggerReason.orEmpty()
                                .ifEmpty { if (svc == null) djNoServiceMsg else "" }
                            // 【V8.304】「已排队」不是拒绝：单独一句肯定口吻。
                            // 原来一律套 settings_dj_manual_trigger_blocked（「未触发 —— 检查：
                            // 总开关 / 正在过渡 / …」），与 reason「已排队…」自相矛盾，
                            // 让用户以为点击丢了（实际过渡结束会自动补切）。
                            val queued = svc?.lastManualTriggerQueued == true
                            Toast.makeText(
                                context,
                                when {
                                    queued -> context.getString(R.string.dj_queued_toast)
                                    reason.isNotEmpty() ->
                                        context.getString(R.string.dj_blocked_reason_fmt, djBlockedMsg, reason)
                                    else -> djBlockedMsg
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                            DebugLog.add(
                                "Player",
                                context.getString(
                                    R.string.dj_manual_ignored,
                                    reason.ifEmpty { context.getString(R.string.dj_reason_unknown) }
                                )
                            )
                        }
                    },
                    enabled = !hidden,
                    modifier = Modifier.size(bottomSize),
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = smallContainer,
                        contentColor = onAccent
                    )
                ) {
                    Icon(
                        Icons.Default.Bolt,
                        stringResource(R.string.player_dj_trigger_now),
                        modifier = Modifier.size(22.dp)
                    )
                }
                // 【V8.310 Beat Jump】往后跳 1 小节。长按 → 往前跳 1 小节。
                // 落点由 service 吸附到小节线（拍中间跳过去会"打滑"）。
                // 用 Box+combinedClickable 而非 IconButton —— 本项目 Compose 版本的
                // IconButton 没有 onLongClick 参数。
                if (onDjTrigger != null) {
                    val jumpToast = {
                        Toast.makeText(context, R.string.beat_jump_unavailable, Toast.LENGTH_SHORT).show()
                    }
                    Box(
                        modifier = Modifier
                            .size(bottomSize)
                            .background(smallContainer, CircleShape)
                            .combinedClickable(
                                enabled = !hidden,
                                onClick = {
                                    autoHide?.poke()
                                    if (com.sdw.music.player.core.audio.playback.MusicService.instance?.beatJump(1) != true) jumpToast()
                                },
                                onLongClick = {
                                    autoHide?.poke()
                                    if (com.sdw.music.player.core.audio.playback.MusicService.instance?.beatJump(-1) != true) jumpToast()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.SkipNext,
                            stringResource(R.string.beat_jump),
                            tint = onAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            FilledTonalIconButton(
                onClick = { autoHide?.poke(); onShare() },
                enabled = !hidden,
                modifier = Modifier.size(bottomSize),
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = smallContainer,
                    contentColor = smallContent
                )
            ) {
                Icon(Icons.Default.Share, stringResource(R.string.action_share), modifier = Modifier.size(22.dp))
            }
        }
        // 淡出后盖一层只吃点击不干别的：这一下只唤回，不会误触到下面的按钮。
        // 放在 Row 之后，Box 里后加入的子节点命中优先级更高，所以它会先于按钮被选中。
        if (hidden) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { autoHide?.poke() }
                    )
            )
        }
    }
}

/** EQ preset label chip (centered, shown above progress bar). */

internal fun formatDurationPlayer(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) "%d:%02d:%02d".format(minutes / 60, minutes % 60, seconds)
    else "%d:%02d".format(minutes, seconds)
}


// ============================================================================
// V3.3.4: DAC info capsule bar - DAC model | 48kHz / 24bit | Hi-Res gold badge
// Shown only in USB DAC exclusive mode (auto-hides when claim absent)
// ============================================================================


/** 【V8.21】跑马灯文本：单行不换行；文字超过可用宽度时，
 *  静止约 1.2s 后缓慢左滚至句尾停住（直到文字变化重置），完整可读不截断。
 *  不超长时静止居中；固定高度不影响布局。
 */
