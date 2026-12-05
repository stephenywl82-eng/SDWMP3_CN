@file:OptIn(ExperimentalMaterial3Api::class)

package com.sdw.music.player.ui.screens

import androidx.compose.material3.MaterialTheme
import com.sdw.music.player.core.audio.dsp.EqualizerManager
import com.sdw.music.player.core.audio.dsp.MsebCalculator
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.metadata.SongSpecReader

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.util.Log
import android.provider.Settings
import com.sdw.music.player.BuildConfig
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.BlurredEdgeTreatment
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.ui.graphics.Canvas as ComposeGraphicsCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.alpha
import coil.compose.AsyncImagePainter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.os.Build
import android.os.Bundle
import android.content.res.Configuration
import android.content.Context
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.WindowInsets
import com.sdw.music.player.R
import com.sdw.music.player.util.DeviceMapper
import com.sdw.music.player.ui.components.LyricViewCompose
import com.sdw.music.player.core.lyrics.LyricLine
import com.sdw.music.player.core.lyrics.LrcParser
import com.sdw.music.player.core.audio.analysis.BpmKeyCache
import com.sdw.music.player.core.util.MemoryManager
import android.os.PowerManager
import android.os.SystemClock
import com.sdw.music.player.ui.theme.*

import com.sdw.music.player.ui.components.PlayerVisualMode
import com.sdw.music.player.ui.components.VuMeter
import com.sdw.music.player.ui.components.VuMeterStyle
import com.sdw.music.player.ui.components.PlayerUiTicker   // 【V8.428】玩家页统一 ticker
import com.sdw.music.player.ui.components.AddToPlaylistSheet
import com.sdw.music.player.ui.components.rememberSharedCoverPainter
import com.sdw.music.player.ui.components.SheetImmersiveStatusBar
import com.sdw.music.player.ui.components.ImmersiveSystemBars
import com.sdw.music.player.ui.components.KeepScreenOnRefCounter
import com.sdw.music.player.ui.components.findHostActivity
import androidx.compose.ui.platform.LocalView
import com.sdw.music.player.Song
import com.sdw.music.player.core.data.SongRepository
import com.sdw.music.player.ui.viewmodel.PlayerState
import com.sdw.music.player.ui.animation.CoverPosition
import com.sdw.music.player.ui.animation.SharedCoverState
import androidx.media3.common.Player

// 【V8.174】bandsL/bandsR = Oboe 里左右声道各自那条 8 频段级联的输出（未压到 1.0，
// 上限 4.0）。Mixer VU 表的 14 根柱子靠它画真正的 L/R 两列 —— 以前只有混音后的
// 单声道值，右列只能是左列乘个常数，所以"右边的永远低"。
@Composable
internal fun FoldableLayout(coverUri: String?,
    immersive: Boolean = false, 
    hideSongInfo: Boolean = false,
    hideSpec: Boolean = false,
    hideBottom: Boolean = false,
    state: PlayerState,
    sharedCoverState: SharedCoverState?,
    accentColor: Color,
    textAccentColor: Color,
    isPlaying: Boolean,
    rotation: () -> Float,
    progressFraction: Float,
    positionMs: Long,
    durationMs: Long,
    eqPresetName: String?,
    eqEnabled: Boolean,
    lyricsLines: List<LyricLine>,
    // [V8.135] 播放界面逐字高亮（与全屏歌词页共用 lyric_word_by_word 开关）
    wordByWord: Boolean = false,
    showMenu: Boolean,
    // 【V8.4】Crossfade 封面交叉淡化透传
    fadeOverlayUri: String? = null,
    fadeOverlayDurationMs: Int = 5000,
    // 【V8.139】同相过渡进度 0..1
    fadeOverlayProgress: Float = 0f,
    // 【V8.207】ACTIVE 阶段帧时钟下沉所需的两个量（透传给 PlayerCoverArt）
    fadeOverlayActive: Boolean = false,
    fadeOverlayStartMs: Long = 0L,
    // 【V8.5】crossfade 交接期间换碟瞬时完成
    instantCoverSwitch: Boolean = false,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onNavigateBack: () -> Unit,
    onDeleteSong: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    // 【V8.357】false = plain player surface: no ⚡ / ⏭ buttons, hard cuts only
    djEnabled: Boolean = false,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNavigateToAlbum: (String) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleEqualizer: () -> Unit,
    onShare: () -> Unit,
    onNavigateToLyrics: () -> Unit,
    onSleepTimer: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onNavigateToAudioDiagnostic: () -> Unit = {},
    onNavigateToTapeDeck: () -> Unit = {},
    onNavigateToMseb: () -> Unit = {},
    // 【V8.19】DTS 环绕快捷开关
    dtsOn: Boolean = false,
    onToggleDts: () -> Unit = {},
    directPassthrough: Boolean = false,
    onToggleDirectPassthrough: () -> Unit = {},
    agcEnabled: Boolean = false,
    onToggleAgc: () -> Unit = {},
    // 【V8.274】三行歌词（封面下、频谱表上那三行）开关，与设置页共用 settings/player_inline_lyrics
    inlineLyrics: Boolean = true,
    onToggleInlineLyrics: () -> Unit = {},
    // 【VU 表开关】VU 表开关，与进度条上方 VuMeter 共用 player_visual_mode（VU ↔ NONE）
    vuEnabled: Boolean = false,
    onToggleVu: () -> Unit = {},
    // 【V9.20t】沉浸模式开关回调（当前值走已有的 immersive 参数）
    onToggleImmersive: () -> Unit = {},
    // 【V8.21】歌曲规格显示（分段着色）
    songSpec: com.sdw.music.player.core.audio.metadata.SongSpecReader.Spec? = null,
    /** 底部四键自动隐藏控制器（null = 四键常驻）。 */
    bottomAutoHide: BottomAutoHide? = null,
    // 【Lyrico 联动】三点菜单「用 Lyrico 编辑」返回后的回调，透传给 PlayerTopBar
    onLyricoExternalEditReturned: (songId: Long, filePath: String, extras: Bundle?) -> Unit = { _, _, _ -> }
) {
    val hasCoverColor = state.accentColor != 0L && coverUri?.isNotEmpty() == true
    // [V8.99] Insets parity with PortraitLayout: this page has no Scaffold, so the
    // navigation-bar inset must be consumed here or bottom-anchored controls sit under
    // the 3-button navigation bar. PortraitLayout already did this; Foldable/Landscape
    // were missed, which is exactly the inconsistency this unifies.
    Row(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .navigationBarsPadding()
    ) {
        // Left: player controls
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PlayerTopBar(
                showMenu = showMenu,
                onToggleMenu = onToggleMenu,
                onDismissMenu = onDismissMenu,
                onNavigateBack = onNavigateBack,
                onDelete = onDeleteSong,
                currentSongPath = state.currentSongFilePath,
                onLyricoEditReturned = { extras ->
                    onLyricoExternalEditReturned(state.currentSongId, state.currentSongFilePath, extras)
                },
                onAddToPlaylist = onAddToPlaylist,
                onSleepTimer = onSleepTimer,
                onNavigateToQueue = onNavigateToQueue,
                isCurrentSongFavorite = state.isCurrentSongFavorite,
                onToggleFavorite = onToggleFavorite,
                onShare = onShare,
                onToggleEqualizer = onToggleEqualizer,
                dtsEnabled = dtsOn,
                onToggleDts = onToggleDts,
                directPassthrough = directPassthrough,
                onToggleDirectPassthrough = onToggleDirectPassthrough,
                agcEnabled = agcEnabled,
                onToggleAgc = onToggleAgc,
                inlineLyrics = inlineLyrics,
                onToggleInlineLyrics = onToggleInlineLyrics,
                vuEnabled = vuEnabled,
                onToggleVu = onToggleVu,
                immersivePlayer = immersive,
                onToggleImmersive = onToggleImmersive,
                onNavigateToAudioDiagnostic = onNavigateToAudioDiagnostic,
                onNavigateToTapeDeck = onNavigateToTapeDeck,
                accentColor = accentColor,
                modifier = Modifier.padding(horizontal = 0.dp, vertical = 4.dp)
            )

            // Center: cover + song info
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Cover (fixed position, outside AnimatedContent)
                // [V8.140] 沉浸模式：折叠屏横屏封面由固定 130dp 放大到左栏可用空间的
                // min(宽*0.60, 高*0.62)（上限 300dp）；普通模式保持 130dp 不变。
                BoxWithConstraints {
                  val foldArt = if (immersive)
                      minOf(maxWidth * 0.60f, maxHeight * 0.62f).coerceAtLeast(130.dp).coerceAtMost(300.dp)
                  else 140.dp
                  Box(
                    modifier = Modifier
                        .size(foldArt)
                        .graphicsLayer { alpha = 1f }
                        .clickable(
                            indication = ripple(bounded = false, radius = foldArt / 2),
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onNavigateToAlbum(state.currentSongAlbum) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(foldArt).clip(CircleShape).background(accentColor.copy(alpha = 0.08f)))
                    PlayerCoverArt(
                        artUri = coverUri,
                        songTitle = state.currentSongTitle,
                        songArtist = state.currentSongArtist,
                        accentColor = accentColor,
                        isPlaying = isPlaying,
                        rotation = rotation,
                        sizeDp = if (immersive) foldArt else 130.dp,
                        glowSizeDp = if (immersive) foldArt else 140.dp,
                        onCoverPositioned = { offset, size ->
                            sharedCoverState?.fullCoverPosition = CoverPosition(windowOffset = offset, size = size)
                        },
                        onClick = { onNavigateToAlbum(state.currentSongAlbum) },
                        onDoubleTap = { if (isPlaying) onPause() else onPlay() },
                        onSwipePrevious = onPrevious,
                        onSwipeNext = onNext,
                        fadeOverlayUri = fadeOverlayUri,
                        instantCoverSwitch = instantCoverSwitch,
                        fadeOverlayDurationMs = fadeOverlayDurationMs,
                        fadeOverlayProgress = fadeOverlayProgress,
                        fadeOverlayActive = fadeOverlayActive,
                        fadeOverlayStartMs = fadeOverlayStartMs,
                        squareCover = immersive,
                        noRotation = immersive,
                    )
                }
                }

                Spacer(Modifier.height(12.dp))

                // Song info animated on track change
                AnimatedContent(
                                    targetState = state.currentSongId,
                                    // [V8.84] Track change: the title block travels a short
                                    // distance instead of merely cross-fading. Displacement
                                    // only (no size/geometry animation) per approved scope.
                                    transitionSpec = {
                                        (fadeIn(tween(350, easing = FastOutSlowInEasing)) +
                                            slideInVertically(tween(350, easing = FastOutSlowInEasing)) { it / 7 })
                                            .togetherWith(
                                                fadeOut(tween(250, easing = FastOutSlowInEasing)) +
                                                    slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { -it / 7 }
                                            )
                                    }
                                ) { _ ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        state.currentSongTitle.ifEmpty { stringResource(R.string.player_not_playing) },
                                        // [V8.115] 歌名调小调细：titleMedium -> titleSmall + Light，
                                        // 颜色从纯白降到 0.88，去掉"纯白太亮、字体太粗"的观感。
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Light),
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                                    )
                                    if (!hideSongInfo) {
                                        PlayerSongInfo(
                                            artist = state.currentSongArtist,
                                            format = state.currentSongFormat,
                                            textAccentColor = textAccentColor
                                        )
                                    }
                                }
                                }
                            

            }

            // Bottom: controls
            Spacer(Modifier.height(4.dp))
            DacInfoBar(accentColor, textAccentColor, isPlaying,
                onClick = onNavigateToAudioDiagnostic,
                show = !immersive,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            OutputDeviceBar(accentColor, textAccentColor, isPlaying,
                show = !immersive,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(4.dp))

            PlayerProgress(
                progressFraction, durationMs, positionMs, accentColor,
                isPlaying = isPlaying,
                onSeekTo = { bottomAutoHide?.poke(); onSeekTo((durationMs * it).toLong()) },
                // 【V8.184】规格并入进度条下方的时间行，与「时长」同水平、右对齐
                specSlot = { if (!hideSpec) SongSpecLabel(songSpec, accentColor, textAccentColor) },
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(2.dp))

                // 【V8.19】DTS 环绕快捷开关 — 播放条上方左侧
                // [V8.71] hidden in immersive mode
                if (!immersive) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        PlayerDtsToggle(
                            dtsOn = dtsOn,
                            accentColor = accentColor,
                            textAccentColor = textAccentColor,
                            onClick = onToggleDts,
                            locked = directPassthrough
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
            if (djEnabled) {
                // 【V8.380】DJ 模式：只有播放 / 暂停 / 下一曲三个键
                DjTransportBar(
                    isPlaying = isPlaying,
                    accentColor = accentColor,
                    onPlay = onPlay,
                    onPause = onPause,
                    // 【V8.362】DJ 模式的切歌键 = DJ 切歌：先走交叉淡化（triggerCrossfadeNow），
                    // 仅当"失败且未排队"（暂停中/无曲目等）才回退普通硬切，保证键永远可用。
                    hasCoverColor = hasCoverColor,
                    radioProgress = state.radioProgress,
                    onNext = djCutOrFallbackNext(onNext),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SDWTransport.Gutter),
                    onInteract = { bottomAutoHide?.poke() }
                )
            } else {
        PlayerControlBar(
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                isPlaying = isPlaying,
                accentColor = accentColor,
                hasCoverColor = hasCoverColor,
                onToggleShuffle = onToggleShuffle,
                onPrevious = onPrevious,
                onPlay = onPlay,
                onPause = onPause,
                onNext = onNext,
                onCycleRepeat = onCycleRepeat,
                // [SDWTransport] 五键尺寸/铺法统一契约，沉浸与非沉浸完全同一套
                canSkip = state.songCount != 1,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SDWTransport.Gutter),
                onInteract = { bottomAutoHide?.poke() }
            )
            }
            Spacer(Modifier.height(4.dp))

            if (!hideBottom) {
                PlayerBottomActions(
                    eqEnabled = eqEnabled,
                    isCurrentSongFavorite = state.isCurrentSongFavorite,
                    onNavigateToLyrics = onNavigateToLyrics,
                    onToggleEqualizer = onToggleEqualizer,
                    onToggleFavorite = onToggleFavorite,
                    onShare = onShare,
                    accentColor = accentColor,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    autoHide = bottomAutoHide
                )
            }

            MotorolaWatermark(accentColor = accentColor)
        }

        // Divider
        Box(
            modifier = Modifier.fillMaxHeight().width(0.5.dp)
                .background(accentColor.copy(alpha = 0.15f))
        )

        // Right: full-screen lyrics
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Lyrics - ${state.currentSongTitle.ifEmpty { "Lyrics" }}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(onClick = onNavigateToLyrics, modifier = Modifier.size(32.dp), shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Default.Search, stringResource(R.string.action_search), tint = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                }

            if (lyricsLines.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.player_no_lyrics), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                } else {
                LyricViewCompose(
                    lyrics = lyricsLines,
                    positionMs = positionMs,
                    themeColor = accentColor.value.toInt(),
                    onLineClick = { line -> onSeekTo(line.timeMs) },
                    // [V8.135] 折叠屏右栏全屏歌词同样跟随逐字开关
                    wordByWord = wordByWord,
                    isPlaying = isPlaying,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
            }
        }
    }
    }

/**
 * 【V8.486 省电】VU 表包装：把 BandLevels 的 60Hz 读取收敛到 VU 自身作用域，
 * 不让外层整页布局因频段变化而 60fps 重组。频段由播放页统一 ticker 以 60Hz 写入
 * bandLevelsState；这里只在 VU 自己的帧时钟（VuMixer 内部 60fps）驱动的重绘里读最新值，
 * VU 平滑度不受影响。外层只传稳定的 State 引用，频段变化不再触发整页重组。
 */
@Composable
internal fun LiveVuMeter(
    bandLevelsState: State<BandLevels>,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    style: VuMeterStyle,
    accentColor: Color,
    coverColors: List<Int>,
    /** 转场进行中：让 VU 60fps 帧时钟让位给共享元素转场（见 VuMeter）。 */
    isAnimating: Boolean = false
) {
    val bl = bandLevelsState.value
    VuMeter(
        sub = bl.sub, bass = bl.bass, mid = bl.mid, high = bl.high, rms = bl.rms,
        bandsL = bl.bandsL, bandsR = bl.bandsR,
        isActive = isActive, style = style, accentColor = accentColor,
        coverColors = coverColors, modifier = modifier, isAnimating = isAnimating
    )
}

@Composable
internal fun LandscapeLayout(coverUri: String?,
    immersive: Boolean = false, 
    hideSongInfo: Boolean = false,
    hideSpec: Boolean = false,
    hideBottom: Boolean = false,
    state: PlayerState,
    // 【V8.178】交叉淡化期间直接用 B 轨预读调色板（VU 表颜色跟 B 轨走）
    vuCoverColors: List<Int>,
    accentColor: Color,
    textAccentColor: Color,
    isPlaying: Boolean,
    rotation: () -> Float,
    artSize: androidx.compose.ui.unit.Dp,
    progressFraction: Float,
    positionMs: Long,
    durationMs: Long,
    eqPresetName: String?,
    eqEnabled: Boolean,
    //【V8.439】进度条上方显示什么（VU 表 / 整曲波形 / 两者 / 都不显示）
    visualMode: PlayerVisualMode,
    bandLevelsState: State<BandLevels>,
    vuStyleIdx: Int,
    /** 转场（飞进/飞出）进行中：让 VU 60fps 帧时钟让位给共享元素转场（见 LiveVuMeter）。 */
    isAnimating: Boolean = false,
    currentLyricLine: String?,
    // [V8.135] 播放界面逐字高亮（与全屏歌词页共用 lyric_word_by_word 开关）
    wordByWord: Boolean = false,
    lyricsLines: List<LyricLine> = emptyList(),
    currentLyricIdx: Int = -1,
    showMenu: Boolean,
    // 【V8.4】Crossfade 封面交叉淡化透传
    fadeOverlayUri: String? = null,
    fadeOverlayDurationMs: Int = 5000,
    // 【V8.139】同相过渡进度 0..1
    fadeOverlayProgress: Float = 0f,
    // 【V8.207】ACTIVE 阶段帧时钟下沉所需的两个量（透传给 PlayerCoverArt）
    fadeOverlayActive: Boolean = false,
    fadeOverlayStartMs: Long = 0L,
    // 【V8.5】crossfade 交接期间换碟瞬时完成
    instantCoverSwitch: Boolean = false,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onNavigateBack: () -> Unit,
    onDeleteSong: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    // 【V8.357】false = plain player surface: no ⚡ / ⏭ buttons, hard cuts only
    djEnabled: Boolean = false,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNavigateToAlbum: (String) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleEqualizer: () -> Unit,
    onShare: () -> Unit,
    onNavigateToLyrics: () -> Unit,
    onSleepTimer: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onNavigateToAudioDiagnostic: () -> Unit = {},
    onNavigateToTapeDeck: () -> Unit = {},
    onNavigateToMseb: () -> Unit = {},
    // 【V8.19】DTS 环绕快捷开关
    dtsOn: Boolean = false,
    onToggleDts: () -> Unit = {},
    directPassthrough: Boolean = false,
    onToggleDirectPassthrough: () -> Unit = {},
    agcEnabled: Boolean = false,
    onToggleAgc: () -> Unit = {},
    // 【V8.274】三行歌词（封面下、频谱表上那三行）开关，与设置页共用 settings/player_inline_lyrics
    inlineLyrics: Boolean = true,
    onToggleInlineLyrics: () -> Unit = {},
    // 【VU 表开关】VU 表开关，与进度条上方 VuMeter 共用 player_visual_mode（VU ↔ NONE）
    vuEnabled: Boolean = false,
    onToggleVu: () -> Unit = {},
    // 【V9.20t】沉浸模式开关回调（当前值走已有的 immersive 参数）
    onToggleImmersive: () -> Unit = {},
    // 【V8.21】歌曲规格显示（分段着色）
    songSpec: com.sdw.music.player.core.audio.metadata.SongSpecReader.Spec? = null,
    /** 底部四键自动隐藏控制器（null = 四键常驻）。 */
    bottomAutoHide: BottomAutoHide? = null,
    // 【Lyrico 联动】三点菜单「用 Lyrico 编辑」返回后的回调，透传给 PlayerTopBar
    onLyricoExternalEditReturned: (songId: Long, filePath: String, extras: Bundle?) -> Unit = { _, _, _ -> },
    // 【V10.7】平板横屏标识：平板歌词区大，用更大字号/更松行距；手机横屏保持原样。
    isTablet: Boolean = false
) {
    val hasCoverColor = state.accentColor != 0L && coverUri?.isNotEmpty() == true
    // 【V8.380】DJ 模式不再走独立界面。
    // 之前给 DJ 做了横屏卡片 / 竖屏卡片 / 彩虹频谱 / 整曲波形 / 切片 / BPM 读数，
    // 用户反馈「太复杂」—— DJ 的价值在**引擎自动混音**，界面只需能播、能停、能切下一首。
    // 现在：复用普通播放界面 + 强制沉浸样式（见上方 immersivePlayer），
    // 底部走带换成「播放 / 暂停 / 下一曲」三键（DjTransportBar）。

    // [V8.99] Insets parity with PortraitLayout: this page has no Scaffold, so the
    // navigation-bar inset must be consumed here or bottom-anchored controls sit under
    // the 3-button navigation bar. PortraitLayout already did this; Foldable/Landscape
    // were missed, which is exactly the inconsistency this unifies.
    Row(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .navigationBarsPadding()
    ) {
        // Left: controls — top bar fixed, content scrollable
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Fixed top bar (always visible)
            PlayerTopBar(
                showMenu = showMenu,
                onToggleMenu = onToggleMenu,
                onDismissMenu = onDismissMenu,
                onNavigateBack = onNavigateBack,
                onDelete = onDeleteSong,
                currentSongPath = state.currentSongFilePath,
                onLyricoEditReturned = { extras ->
                    onLyricoExternalEditReturned(state.currentSongId, state.currentSongFilePath, extras)
                },
                onAddToPlaylist = onAddToPlaylist,
                onSleepTimer = onSleepTimer,
                onNavigateToQueue = onNavigateToQueue,
                isCurrentSongFavorite = state.isCurrentSongFavorite,
                onToggleFavorite = onToggleFavorite,
                onShare = onShare,
                onToggleEqualizer = onToggleEqualizer,
                dtsEnabled = dtsOn,
                onToggleDts = onToggleDts,
                directPassthrough = directPassthrough,
                onToggleDirectPassthrough = onToggleDirectPassthrough,
                agcEnabled = agcEnabled,
                onToggleAgc = onToggleAgc,
                inlineLyrics = inlineLyrics,
                onToggleInlineLyrics = onToggleInlineLyrics,
                vuEnabled = vuEnabled,
                onToggleVu = onToggleVu,
                immersivePlayer = immersive,
                onToggleImmersive = onToggleImmersive,
                onNavigateToAudioDiagnostic = onNavigateToAudioDiagnostic,
                onNavigateToTapeDeck = onNavigateToTapeDeck,
                accentColor = accentColor
            )

            // 【V10.3 平板横屏布局重排】标题/歌手留在顶部；中间用多行歌词填满(平板空间大,
            // 单行歌词浪费半屏)；VU 表 + DAC/输出条贴底部进度条上方。
            // 容器由 verticalScroll 改为普通 Column：中间歌词区用 weight(1f) 撑开,
            // verticalScroll 下给无限约束、weight 无效,故不再滚动。
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── 顶部：标题 / 歌手（切歌淡入淡出）──
                Spacer(Modifier.height(10.dp))
                AnimatedContent(
                    targetState = state.currentSongId,
                    transitionSpec = {
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 7 })
                            .togetherWith(
                                fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 7 }
                            )
                    }
                ) { _ ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            state.currentSongTitle.ifEmpty { stringResource(R.string.player_not_playing) },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Light),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        if (!hideSongInfo) {
                            PlayerSongInfo(
                                artist = state.currentSongArtist,
                                format = state.currentSongFormat,
                                textAccentColor = textAccentColor,
                                onArtistClick = { name -> onNavigateToArtist(name) }
                            )
                        }
                    }
                }

                // ── 中间：多行歌词（复用全屏歌词组件，占满剩余空间）──
                Spacer(Modifier.height(6.dp))
                if (lyricsLines.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().clickable { onNavigateToLyrics() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(R.string.player_no_lyrics),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else if (!isTablet) {
                    // 【V10.8b】手机横屏歌词区高度只够约1.5行，多行 LyricViewCompose 的边缘行
                    // 无论如何都会被 clipToBounds 裁成半截（减行数/淡出都不解决）。恢复单行歌词：
                    // 当前行完整居中显示、绝不被裁，回到 V10.3 之前手机横屏的原样。点歌词进全屏。
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().clickable { onNavigateToLyrics() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (wordByWord && currentLyricIdx in lyricsLines.indices) {
                            InlineLyricWord(
                                line = lyricsLines[currentLyricIdx],
                                lineEndMs = lyricsLines.getOrNull(currentLyricIdx + 1)?.timeMs ?: Long.MAX_VALUE,
                                positionMs = positionMs,
                                color = textAccentColor,
                                isPlaying = isPlaying,
                                onClick = onNavigateToLyrics
                            )
                        } else {
                            PlayerInlineLyric(currentLyricLine ?: "", textAccentColor, onClick = onNavigateToLyrics)
                        }
                    }
                } else {
                    // 【V10.7】平板歌词区大：字号/行距加大更耐看，6 行保证完整放下。
                    LyricViewCompose(
                        lyrics = lyricsLines,
                        positionMs = positionMs,
                        themeColor = accentColor.value.toInt(),
                        // 【V10.4】播放页的多行歌词是预览，点任意行进全屏歌词页。
                        onLineClick = { onNavigateToLyrics() },
                        wordByWord = wordByWord,
                        isPlaying = isPlaying,
                        fontSize = 26,
                        visibleLines = 6,
                        // 【V10.3】关掉上下渐变遮罩：实色 fade 在模糊封面上会显出两条矩形分割线。
                        showTopFade = false,
                        showBottomFade = false,
                        linePadding = 8.dp,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                // ── 底部：VU 表 + DAC/输出条，紧贴下方进度条 ──
                val dacActive = rememberDacActive()
                if (visualMode.showVu && !dacActive) {
                    LiveVuMeter(bandLevelsState = bandLevelsState, isActive = isPlaying, style = VuMeterStyle.entries[vuStyleIdx.coerceIn(0, VuMeterStyle.entries.lastIndex)], accentColor = accentColor, coverColors = vuCoverColors, isAnimating = isAnimating, modifier = Modifier.padding(horizontal = 8.dp).heightIn(max = 50.dp))
                    Spacer(Modifier.height(6.dp))
                }
                DacInfoBar(accentColor, textAccentColor, isPlaying,
                    onClick = onNavigateToAudioDiagnostic,
                    show = !immersive,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
                OutputDeviceBar(accentColor, textAccentColor, isPlaying,
                    show = !immersive,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(4.dp))
            } // close inner Column（标题/多行歌词/VU/DAC条/输出条）

            // 【V8.21 fix】固定底部控制区：进度/规格/DTS/控制键/底部操作 旋转后始终可见
            PlayerProgress(
                progressFraction, durationMs, positionMs, accentColor,
                isPlaying = isPlaying,
                onSeekTo = { bottomAutoHide?.poke(); onSeekTo((durationMs * it).toLong()) },
                // 【V8.184】规格并入进度条下方的时间行，与「时长」同水平、右对齐
                specSlot = { if (!hideSpec) SongSpecLabel(songSpec, accentColor, textAccentColor) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(2.dp))
            // [V8.71] hidden in immersive mode
            if (!immersive) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    PlayerDtsToggle(
                        dtsOn = dtsOn,
                        accentColor = accentColor,
                        textAccentColor = textAccentColor,
                        onClick = onToggleDts,
                        locked = directPassthrough
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
            if (djEnabled) {
                // 【V8.380】DJ 模式：只有播放 / 暂停 / 下一曲三个键
                DjTransportBar(
                    isPlaying = isPlaying,
                    accentColor = accentColor,
                    onPlay = onPlay,
                    onPause = onPause,
                    // 【V8.362】DJ 模式的切歌键 = DJ 切歌：先走交叉淡化（triggerCrossfadeNow），
                    // 仅当"失败且未排队"（暂停中/无曲目等）才回退普通硬切，保证键永远可用。
                    hasCoverColor = hasCoverColor,
                    radioProgress = state.radioProgress,
                    onNext = djCutOrFallbackNext(onNext),
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    onInteract = { bottomAutoHide?.poke() }
                )
            } else {
        PlayerControlBar(
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                isPlaying = isPlaying,
                accentColor = accentColor,
                hasCoverColor = hasCoverColor,
                // 【V10.6】平板横屏底部走带键缩小 + 去圆形背景：compact 把播放/切歌键缩一档,
                // flatIcons 让容器透明只留封面色图标(不再是大块亮圆压在画面上)。只影响横屏,竖屏不传。
                compact = true,
                flatIcons = true,
                onToggleShuffle = onToggleShuffle,
                onPrevious = onPrevious,
                onPlay = onPlay,
                onPause = onPause,
                onNext = onNext,
                onCycleRepeat = onCycleRepeat,
                canSkip = state.songCount != 1,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                onInteract = { bottomAutoHide?.poke() }
            )
            }
            Spacer(Modifier.height(2.dp))

            if (!hideBottom) {
                PlayerBottomActions(
                    eqEnabled = eqEnabled,
                    isCurrentSongFavorite = state.isCurrentSongFavorite,
                    onNavigateToLyrics = onNavigateToLyrics,
                    onToggleEqualizer = onToggleEqualizer,
                    onToggleFavorite = onToggleFavorite,
                    onShare = onShare,
                    accentColor = accentColor,
                    modifier = Modifier.fillMaxWidth(),
                    autoHide = bottomAutoHide
                )
            }

            MotorolaWatermark(accentColor = accentColor)
        } // close outer left Column

        // Right: album art — height capped by artSize, centered vertically
        // [V8.140] 沉浸模式：旋转后封面放大到右栏可用空间的 ~96%（解除 artSize 0.55h 上限），
        // 与竖屏沉浸同一规则；普通模式保持原尺寸与居中留白。
        Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(if (immersive) 12.dp else 24.dp), contentAlignment = Alignment.Center) {
            BoxWithConstraints {
                val artDp = if (immersive)
                    minOf(maxWidth * 0.96f, maxHeight * 0.96f).coerceAtLeast(120.dp)
                else artSize
                PlayerCoverArt(
                    artUri = coverUri,
                    songTitle = state.currentSongTitle,
                    songArtist = state.currentSongArtist,
                    accentColor = accentColor,
                    isPlaying = isPlaying,
                    rotation = rotation,
                    sizeDp = artDp,
                    glowSizeDp = artDp + if (immersive) 0.dp else 32.dp,
                    onClick = { onNavigateToAlbum(state.currentSongAlbum) },
                    onDoubleTap = { if (isPlaying) onPause() else onPlay() },
                    onSwipePrevious = onPrevious,
                    onSwipeNext = onNext,
                    fadeOverlayUri = fadeOverlayUri,
                    instantCoverSwitch = instantCoverSwitch,
                    fadeOverlayDurationMs = fadeOverlayDurationMs,
                    fadeOverlayProgress = fadeOverlayProgress,
                    fadeOverlayActive = fadeOverlayActive,
                    fadeOverlayStartMs = fadeOverlayStartMs,
                    squareCover = immersive,
                    noRotation = immersive,
                )
            }
            }
        }
    }

@Composable
internal fun PortraitLayout(coverUri: String?,
    immersive: Boolean = false, 
    hideSongInfo: Boolean = false,
    hideSpec: Boolean = false,
    hideBottom: Boolean = false,
    state: PlayerState,
    // 【V8.178】交叉淡化期间直接用 B 轨预读调色板（VU 表颜色跟 B 轨走）
    vuCoverColors: List<Int>,
    accentColor: Color,
    textAccentColor: Color,
    isPlaying: Boolean,
    rotation: () -> Float,
    artSize: androidx.compose.ui.unit.Dp,
    isCompact: Boolean,
    isRazrOuter: Boolean = false,
    progressFraction: Float,
    positionMs: Long,
    durationMs: Long,
    eqPresetName: String?,
    eqEnabled: Boolean,
    //【V8.439】进度条上方显示什么（VU 表 / 整曲波形 / 两者 / 都不显示）
    visualMode: PlayerVisualMode,
    bandLevelsState: State<BandLevels>,
    vuStyleIdx: Int,
    /** 转场（飞进/飞出）进行中：让 VU 60fps 帧时钟让位给共享元素转场（见 LiveVuMeter）。 */
    isAnimating: Boolean = false,
    currentLyricLine: String?,
    lyricsLines: List<LyricLine>,
    currentLyricIdx: Int,
    // [V8.135] 播放界面逐字高亮（与全屏歌词页共用 lyric_word_by_word 开关）
    wordByWord: Boolean = false,
    showMenu: Boolean,
    portraitModifier: Modifier,
    // 【V8.4】Crossfade 封面交叉淡化透传
    fadeOverlayUri: String? = null,
    fadeOverlayDurationMs: Int = 5000,
    // 【V8.139】同相过渡进度 0..1
    fadeOverlayProgress: Float = 0f,
    // 【V8.207】ACTIVE 阶段帧时钟下沉所需的两个量（透传给 PlayerCoverArt）
    fadeOverlayActive: Boolean = false,
    fadeOverlayStartMs: Long = 0L,
    // 【V8.5】crossfade 交接期间换碟瞬时完成
    instantCoverSwitch: Boolean = false,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onNavigateBack: () -> Unit,
    onDeleteSong: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    // 【V8.357】false = plain player surface: no ⚡ / ⏭ buttons, hard cuts only
    djEnabled: Boolean = false,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNavigateToAlbum: (String) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleEqualizer: () -> Unit,
    onShare: () -> Unit,
    onNavigateToLyrics: () -> Unit,
    onSleepTimer: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onNavigateToAudioDiagnostic: () -> Unit = {},
    onNavigateToTapeDeck: () -> Unit = {},
    onNavigateToMseb: () -> Unit = {},
    // 【V8.19】DTS 环绕快捷开关
    dtsOn: Boolean = false,
    onToggleDts: () -> Unit = {},
    directPassthrough: Boolean = false,
    onToggleDirectPassthrough: () -> Unit = {},
    agcEnabled: Boolean = false,
    onToggleAgc: () -> Unit = {},
    // 【V8.274】三行歌词（封面下、频谱表上那三行）开关，与设置页共用 settings/player_inline_lyrics
    inlineLyrics: Boolean = true,
    onToggleInlineLyrics: () -> Unit = {},
    // 【VU 表开关】VU 表开关，与进度条上方 VuMeter 共用 player_visual_mode（VU ↔ NONE）
    vuEnabled: Boolean = false,
    onToggleVu: () -> Unit = {},
    // 【V9.20t】沉浸模式开关回调（当前值走已有的 immersive 参数）
    onToggleImmersive: () -> Unit = {},
    // 【V8.21】歌曲规格显示（分段着色）
    songSpec: com.sdw.music.player.core.audio.metadata.SongSpecReader.Spec? = null,
    /** 底部四键自动隐藏控制器（null = 四键常驻）。 */
    bottomAutoHide: BottomAutoHide? = null,
    // 【Lyrico 联动】三点菜单「用 Lyrico 编辑」返回后的回调，透传给 PlayerTopBar
    onLyricoExternalEditReturned: (songId: Long, filePath: String, extras: Bundle?) -> Unit = { _, _, _ -> }
) {
    val hasCoverColor = state.accentColor != 0L && coverUri?.isNotEmpty() == true
    val hPadding = if (isRazrOuter) 12.dp else if (isCompact) 24.dp else 48.dp
    val infoPadding = if (isRazrOuter) 14.dp else if (isCompact) 20.dp else 32.dp

    Column(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .navigationBarsPadding()
    ) {
        // [UI-TIDY] 与 PlayerComponents.kt 的 PlayerTopBar 是同一套实现，这里改为直接复用，删掉逐字重复的三份菜单。
        PlayerTopBar(
            showMenu = showMenu,
            onToggleMenu = onToggleMenu,
            onDismissMenu = onDismissMenu,
            onNavigateBack = onNavigateBack,
            onDelete = onDeleteSong,
            currentSongPath = state.currentSongFilePath,
            onLyricoEditReturned = { extras ->
                onLyricoExternalEditReturned(state.currentSongId, state.currentSongFilePath, extras)
            },
            onAddToPlaylist = onAddToPlaylist,
            onSleepTimer = onSleepTimer,
            onNavigateToQueue = onNavigateToQueue,
            isCurrentSongFavorite = state.isCurrentSongFavorite,
            onToggleFavorite = onToggleFavorite,
            onShare = onShare,
            onToggleEqualizer = onToggleEqualizer,
            dtsEnabled = dtsOn,
            onToggleDts = onToggleDts,
            directPassthrough = directPassthrough,
            onToggleDirectPassthrough = onToggleDirectPassthrough,
                agcEnabled = agcEnabled,
                onToggleAgc = onToggleAgc,
                inlineLyrics = inlineLyrics,
                onToggleInlineLyrics = onToggleInlineLyrics,
                vuEnabled = vuEnabled,
                onToggleVu = onToggleVu,
                immersivePlayer = immersive,
                onToggleImmersive = onToggleImmersive,
                onNavigateToAudioDiagnostic = onNavigateToAudioDiagnostic,
                onNavigateToTapeDeck = onNavigateToTapeDeck,
                accentColor = accentColor,
                verticalPadding = 0.dp,
            backIconSize = 32.dp,
            modifier = Modifier.then(portraitModifier)
        )

        Spacer(Modifier.height(2.dp))

        // Song header
        // [V8.125] 沉浸模式下歌名/歌手整体上移 10dp，顶部更紧凑，也给封面让出高度。
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = infoPadding)
                .offset(y = if (immersive) (-10).dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 【V8.5】切歌时标题/歌手淡入淡出过渡
            AnimatedContent(
                            targetState = state.currentSongId,
                            transitionSpec = {
                                // [V8.84] Displacement on track change instead of a
                                // pure crossfade (slide out up, in from below).
                                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 7 })
                                    .togetherWith(
                                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 7 }
                                    )
                            }
                        ) { _ ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                state.currentSongTitle.ifEmpty { stringResource(R.string.player_not_playing) },
                                // [V8.115] 歌名调小调细：headlineMedium(22/Bold) -> titleMedium(16/Light)，
                                // Razr 外屏 titleLarge -> titleSmall；颜色降到 0.88 的柔和白。
                                style = if (isRazrOuter) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Light)
                                        else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Light),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f), maxLines = if (isRazrOuter) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                            )
                            if (!hideSongInfo) {
                                PlayerSongInfo(
                                    artist = state.currentSongArtist,
                                    format = state.currentSongFormat,
                                    textAccentColor = textAccentColor,
                                    onArtistClick = { name -> onNavigateToArtist(name) }
                                )
                            }
                        }
                        }
                    

            // 【V8.7】Analog 模式歌词保持原位置（封面上方单行）；Mixer 模式歌词移到封面下三行
            if (vuStyleIdx == VuMeterStyle.ANALOG_NEEDLE.ordinal) {
                Spacer(Modifier.height(14.dp))
                // [V8.135] 逐字开启且当前行有效时用逐字高亮，否则保持原单行跑马灯
                if (wordByWord && currentLyricIdx in lyricsLines.indices) {
                    InlineLyricWord(
                        line = lyricsLines[currentLyricIdx],
                        lineEndMs = lyricsLines.getOrNull(currentLyricIdx + 1)?.timeMs ?: Long.MAX_VALUE,
                        positionMs = positionMs,
                        color = textAccentColor,
                        isPlaying = isPlaying,
                        onClick = onNavigateToLyrics
                    )
                } else {
                    PlayerInlineLyric(currentLyricLine, textAccentColor, onClick = onNavigateToLyrics)
                }
        }

        }
        // [V8.48] Breathing room between the song header (title/artist) and the
        // artwork. The old flat 8.dp gap made the title look glued to the cover;
        // compact and Razr-outer layouts keep the tight value (height is scarce).
        // [V8.125] 沉浸模式把这段留白收窄到 12dp，空间全部让给更大的封面。
        Spacer(Modifier.height(if (isRazrOuter) 8.dp else if (isCompact) 20.dp else if (immersive) 12.dp else 34.dp))

        // Album art — fixed position, does not move with lyrics
        // 【V8.8】Razr 方形外屏：封面占剩余空间（weight 弹性 + BoxWithConstraints 动态算大小），
        // 底部控制/进度/操作固定可见，封面大小随剩余空间自适应，永不溢出。
        if (isRazrOuter) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints {
                    val maxArt = minOf(maxWidth * 0.72f, maxHeight, 190.dp)
                    PlayerCoverArt(
                        artUri = coverUri,
                        songTitle = state.currentSongTitle,
                        songArtist = state.currentSongArtist,
                        accentColor = accentColor,
                        isPlaying = isPlaying,
                        rotation = rotation,
                        sizeDp = maxArt,
                        glowSizeDp = maxArt + 24.dp,
                        onClick = { onNavigateToAlbum(state.currentSongAlbum) },
                        onDoubleTap = { if (isPlaying) onPause() else onPlay() },
                        onSwipePrevious = onPrevious,
                        onSwipeNext = onNext,
                        fadeOverlayUri = fadeOverlayUri,
                        instantCoverSwitch = instantCoverSwitch,
                        fadeOverlayDurationMs = fadeOverlayDurationMs,
                        fadeOverlayProgress = fadeOverlayProgress,
                        fadeOverlayActive = fadeOverlayActive,
                        fadeOverlayStartMs = fadeOverlayStartMs,
                        squareCover = immersive,
                        noRotation = immersive,
                        modifier = Modifier.size(maxArt + 24.dp)
                    )
                }
            }
        } else {
            // [V8.45] The cover takes the leftover space and is capped by the height that
            // is ACTUALLY available (not just by screenWidth). On short / squarish screens
            // the fixed stack below used to spill past the bottom edge, cutting off the
            // last children (bottom actions / Motorola watermark).
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                BoxWithConstraints {
                    // [V8.125] 沉浸模式：封面放大到接近满宽（左右各留约 3%），且不再受
                    // artSize(0.55w) 上限约束；普通模式保持原尺寸与居中留白。
                    val maxArt = if (immersive) {
                        // 【V9.33】封面卡片完整显示（不再 ×1.2 溢出屏幕）：取屏宽 0.88 与
                        // 可用高度中较小者，正方形卡片完整呈现、四周留出虚化背景光晕，
                        // 封面主体不再被裁切撑满全屏，恢复参考图那种"完整封面 + 融合背景"。
                        minOf(maxWidth * 0.88f, maxHeight - 24.dp).coerceAtLeast(120.dp)
                    } else {
                        minOf(maxWidth * 0.72f, maxHeight - 36.dp, artSize).coerceAtLeast(96.dp)
                    }
                    val glowPad = if (immersive) 0.dp else 36.dp
                    // 普通模式这个框的尺寸 = 封面本体尺寸（maxArt + 36dp），内容居中，
                    // 与改动前**完全一致**（原来 BoxWithConstraints 里直接放的就是它）。
                    Box(
                        // 过渡范围：沉浸模式 64dp（封面本体边缘羽化淡出 + 模糊光晕溶解，两层各占一半）；
                        // 普通模式保持原来的 36dp，**一行不变**。
                        modifier = Modifier.size(maxArt + if (immersive) 64.dp else 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (immersive) {
                            // 【V9.34】封面已由底层「完整不裁切满屏封面」呈现，这里不再画独立卡片。
                            // 中间区域透明、透出底层大图；只保留透明手势层承接点击/双击/横滑。
                            Box(
                                modifier = Modifier.size(maxArt),
                                contentAlignment = Alignment.Center
                            ) {
                                // 手势层：透明，仅承接点击/双击/横滑（进专辑、播放暂停、切歌）
                                PlayerCoverArt(
                                    artUri = coverUri,
                                    songTitle = state.currentSongTitle,
                                    songArtist = state.currentSongArtist,
                                    accentColor = accentColor,
                                    isPlaying = isPlaying,
                                    rotation = rotation,
                                    sizeDp = maxArt,
                                    glowSizeDp = maxArt,
                                    onClick = { onNavigateToAlbum(state.currentSongAlbum) },
                                    onDoubleTap = { if (isPlaying) onPause() else onPlay() },
                                    onSwipePrevious = onPrevious,
                                    onSwipeNext = onNext,
                                    fadeOverlayUri = fadeOverlayUri,
                                    instantCoverSwitch = instantCoverSwitch,
                                    fadeOverlayDurationMs = fadeOverlayDurationMs,
                                    fadeOverlayProgress = fadeOverlayProgress,
                                    fadeOverlayActive = fadeOverlayActive,
                                    fadeOverlayStartMs = fadeOverlayStartMs,
                                    squareCover = true,
                                    noRotation = true,
                                    modifier = Modifier.size(maxArt).alpha(0f)
                                )
                            }
                        }
                        else {
                            // ② 普通模式：保持原样（完整方封面 + 边缘辉光），一行未动。
                            PlayerCoverArt(
                                artUri = coverUri,
                                songTitle = state.currentSongTitle,
                                songArtist = state.currentSongArtist,
                                accentColor = accentColor,
                                isPlaying = isPlaying,
                                rotation = rotation,
                                sizeDp = maxArt,
                                glowSizeDp = maxArt + glowPad,
                                onClick = { onNavigateToAlbum(state.currentSongAlbum) },
                                onDoubleTap = { if (isPlaying) onPause() else onPlay() },
                                onSwipePrevious = onPrevious,
                                onSwipeNext = onNext,
                                fadeOverlayUri = fadeOverlayUri,
                                instantCoverSwitch = instantCoverSwitch,
                                fadeOverlayDurationMs = fadeOverlayDurationMs,
                                fadeOverlayProgress = fadeOverlayProgress,
                                fadeOverlayActive = fadeOverlayActive,
                                fadeOverlayStartMs = fadeOverlayStartMs,
                                squareCover = immersive,
                                noRotation = immersive,
                                modifier = Modifier.size(maxArt + glowPad)
                            )
                        }
                    }
                }
        }

        // 【V8.7】Mixer 模式：封面下、频谱表上，三行歌词（中间行高亮当前歌词）
        // 【V8.8】Razr 方形外屏：不显示三行（空间不足），统一用顶部单行歌词
        // 【V8.274】三点菜单里的「三行歌词」开关关掉后整块（含上下留白）收起，封面自动变大
        if (vuStyleIdx != VuMeterStyle.ANALOG_NEEDLE.ordinal && !isRazrOuter && inlineLyrics) {
            Spacer(Modifier.height(10.dp))
            InlineLyric3(
                lyricsLines = lyricsLines,
                currentIdx = currentLyricIdx,
                highlight = true,
                color = textAccentColor,
                modifier = Modifier.fillMaxWidth().padding(horizontal = infoPadding),
                // [V8.126] 点三行歌词进全屏歌词页
                onClick = onNavigateToLyrics,
                // [V8.135] 逐字开关透传：中间行按词渐亮
                wordByWord = wordByWord,
                positionMs = positionMs,
                isPlaying = isPlaying
            )
            // [V8.58] This spacer absorbs the lyric block's growth (64->80dp) so the
            // cover size and everything below stay exactly where V8.48/V8.49 put them.
            // [V8.49] 歌词整体上提：歌词块下方补一段留白，把封面上方弹性区里那一大片空档
            // 收窄。控件顺序是从底部往上排的，所以只有歌词会上移 50dp，
            // 下方 VU 表/进度条/控制条/机型水印的绝对位置不变（封面按 maxHeight 自适应，
            // 空间不足时会自动缩小，不会和歌词重叠）。
            // 【V9.43】打开 VU 表后三行歌词压在封面人像下半部（见用户截图）——减小这段下方
            // 留白，让歌词往下移约 20dp 离开封面主体；下方 VU 表/进度/控制位置不变，
            // weight(1f) 的封面 Box 自动长高补齐，歌词与 VU 表仍有 14dp 间距不会重叠。
            Spacer(Modifier.height(14.dp))
        }

        // [V8.45] Both branches now give the cover weight(1f), so a second flex spacer
        // would split the leftover and shrink the cover. It is gone entirely.

        // VU 表 / 整曲波形
        // 【V8.280】DAC 独占模式下不画 VU 表（dacActive 时让位给 DAC 设备胶囊）
        val dacActive = rememberDacActive()
        if (!isRazrOuter && visualMode.showVu && !dacActive) {
                LiveVuMeter(bandLevelsState = bandLevelsState, isActive = isPlaying, style = VuMeterStyle.entries[vuStyleIdx.coerceIn(0, VuMeterStyle.entries.lastIndex)], accentColor = accentColor, coverColors = vuCoverColors, isAnimating = isAnimating, modifier = Modifier.padding(horizontal = infoPadding))
            Spacer(Modifier.height(6.dp))
        }

            Spacer(Modifier.height(8.dp))

        // V3.3.4: DAC info capsule (visible only in USB DAC exclusive mode)
        if (!isRazrOuter) {
            DacInfoBar(accentColor, textAccentColor, isPlaying,
                onClick = onNavigateToAudioDiagnostic,
                show = !immersive,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            OutputDeviceBar(accentColor, textAccentColor, isPlaying,
                show = !immersive,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
        }
        // Progress
            PlayerProgress(
                progressFraction, durationMs, positionMs, accentColor,
                isPlaying = isPlaying,
                onSeekTo = { bottomAutoHide?.poke(); onSeekTo((durationMs * it).toLong()) },
                // 【V8.184】规格并入进度条下方的时间行，与「时长」同水平、右对齐
                specSlot = { if (!hideSpec) SongSpecLabel(songSpec, accentColor, textAccentColor) },
                modifier = Modifier.padding(horizontal = infoPadding)
            )
            Spacer(Modifier.height(6.dp))

        // 【V8.19】DTS 环绕快捷开关 — 播放条上方左侧
        // [V8.71] hidden in immersive mode
        if (!immersive) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                PlayerDtsToggle(
                    dtsOn = dtsOn,
                    accentColor = accentColor,
                    textAccentColor = textAccentColor,
                    onClick = onToggleDts,
                    locked = directPassthrough
                )
            }
            Spacer(Modifier.height(2.dp))
        }
        // Controls
        if (djEnabled) {
            // 【V8.380】DJ 模式：只有播放 / 暂停 / 下一曲三个键
            DjTransportBar(
                isPlaying = isPlaying,
                accentColor = accentColor,
                onPlay = onPlay,
                onPause = onPause,
                // 【V8.362】同上：切歌键 = DJ 切歌，失败且未排队才回退普通硬切。
                hasCoverColor = hasCoverColor,
                radioProgress = state.radioProgress,
                onNext = djCutOrFallbackNext(onNext),
                modifier = Modifier.fillMaxWidth().padding(horizontal = SDWTransport.Gutter),
                onInteract = { bottomAutoHide?.poke() }
            )
        } else {
        PlayerControlBar(
            shuffleEnabled = state.shuffleEnabled,
            repeatMode = state.repeatMode,
            isPlaying = isPlaying,
            accentColor = accentColor,
            hasCoverColor = hasCoverColor,
            onToggleShuffle = onToggleShuffle,
            onPrevious = onPrevious,
            onPlay = onPlay,
            onPause = onPause,
            onNext = onNext,
            onCycleRepeat = onCycleRepeat,
            // [SDWTransport] 五键尺寸/铺法统一契约，沉浸与非沉浸完全同一套
            modifier = Modifier.fillMaxWidth().padding(horizontal = SDWTransport.Gutter),
            canSkip = state.songCount != 1,
            playButtonSize = if (isRazrOuter) 48.dp else SDWTransport.Play,
            // 【V9.38】沉浸模式按键去圆底、只留封面色图标；普通模式保持原样
            flatIcons = immersive,
            onInteract = { bottomAutoHide?.poke() }
        )
        }
        Spacer(Modifier.height(8.dp))

        // Bottom actions
        if (!hideBottom) {
            PlayerBottomActions(
                eqEnabled = eqEnabled,
                isCurrentSongFavorite = state.isCurrentSongFavorite,
                onNavigateToLyrics = onNavigateToLyrics,
                onToggleEqualizer = onToggleEqualizer,
                onToggleFavorite = onToggleFavorite,
                onShare = onShare,
                accentColor = accentColor,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = hPadding),
                    autoHide = bottomAutoHide
            )
        }

        if (!isRazrOuter) {
            MotorolaWatermark(accentColor = accentColor)
        }
    }
}

// ============================================================================
}
// Motorola Device Detection & Branding — delegates to DeviceMapper singleton
// ============================================================================

internal fun getMotorolaDeviceName(): String? {
    val manufacturer = Build.MANUFACTURER.lowercase()
    if (!manufacturer.contains("motorola")) return null
    val model = Build.MODEL
    return DeviceMapper.getDisplayName(model) ?: model
}

@Composable
private fun MotorolaWatermark(accentColor: Color) {
    val deviceName = remember { getMotorolaDeviceName() } ?: return
    val montserrat = remember { FontFamily(Font(R.font.montserrat_regular)) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Motorola $deviceName",
            fontFamily = montserrat,
            fontSize = MaterialTheme.typography.titleMedium.fontSize,
            color = lerp(accentColor, Color.White, 0.65f),
            modifier = Modifier.padding(bottom = 12.dp)
        )
    }
}

// ═════════════════════════════════════════════════════════════════
// InkBloom — 封面模糊背景扰动晕开（墨滴入水），V8.37
// 3 个低 alpha 大半径径向光晕缓慢漂移 + 呼吸，色相跟随封面/accent，
// 叠加在封面模糊背景上制造"边缘流动晕开"的液态感。纯 Canvas，帧开销可忽略。
// ═════════════════════════════════════════════════════════════════
@Composable
internal fun InkBloomOverlay(accentColor: Color, modifier: Modifier = Modifier) {
    val baseHue = remember(accentColor) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(
            android.graphics.Color.argb(
                (accentColor.alpha * 255).toInt(), (accentColor.red * 255).toInt(),
                (accentColor.green * 255).toInt(), (accentColor.blue * 255).toInt()
            ), hsv
        )
        hsv[0]
    }
    // 3 个墨滴：漂移周期 26~44s（极慢），初始位置/半径/相位各异
    data class Bloom(val px: Float, val py: Float, val pr: Float, val periodMs: Int, val phase: Float, val sat: Float)
    val blooms = remember {
        listOf(
            Bloom(0.22f, 0.30f, 0.55f, 28000, 0.0f, 0.45f),
            Bloom(0.80f, 0.22f, 0.48f, 36000, 2.1f, 0.38f),
            Bloom(0.55f, 0.85f, 0.60f, 44000, 4.2f, 0.50f)
        )
    }
    // V8.67 These blooms drift over 28-44s, so repainting them every vsync was pure
    // waste: three screen-sized radial gradients refilled 60x a second for motion far too
    // slow to perceive. A 20fps ticker is indistinguishable here and cuts that fill 3x.
    // The canvas is also drawn at 0.34 scale and blown back up; after the 28dp blur the
    // gradients are visually identical either way.
    // [V9.20u] 用户要求「保留模糊但去掉流动」：墨滴相位钉死为常量，不再读 PlayerUiTicker。
    // 这层从此是纯静态氛围（固定位置/半径/透明度），不参与任何周期重组与重绘。
    val flow = 0f
    val breathe = 0f

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Canvas(
        modifier = Modifier
            .fillMaxSize(0.34f)
            .graphicsLayer { scaleX = 2.95f; scaleY = 2.95f }
    ) {
        val w = size.width; val h = size.height
        if (w <= 10f || h <= 10f) return@Canvas
        // 每个墨滴：沿 (px,py) 起点做小幅圆形漂移 + 半径脉动
        blooms.forEachIndexed { idx, b ->
            val ang = (flow * 6.2832f + b.phase)
            val dx = kotlin.math.sin(ang) * 0.06f
            val dy = kotlin.math.cos(ang * 0.77f) * 0.05f
            val cx = (b.px + dx).coerceIn(0f, 1f) * w
            val cy = (b.py + dy).coerceIn(0f, 1f) * h
            val pulse = 1f + 0.10f * kotlin.math.sin(flow * 6.2832f * 0.5f + b.phase * 2f)
            val r = b.pr * pulse * minOf(w, h)
            val alphaBase = 0.10f + 0.05f * breathe + (idx * 0.012f)
            val hue = (baseHue + b.phase * 18f) % 360f
            val c1 = android.graphics.Color.HSVToColor(
                floatArrayOf(hue, b.sat, 0.85f)
            )
            val c2 = android.graphics.Color.HSVToColor(
                floatArrayOf((hue + 24f) % 360f, b.sat * 0.7f, 0.55f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(c1).copy(alpha = alphaBase),
                        Color(c2).copy(alpha = alphaBase * 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = r
                ),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
    }
}

// ═════════════════════════════════════════════════════════════════
// Edge Pulse Band — 随机呼吸效果的光带贴着屏幕边缘，非节拍驱动
// ═════════════════════════════════════════════════════════════════
// V8.67 Scratch object for the edge band. These fields are written from inside the draw
// phase, so they are intentionally plain (not snapshot state): writing state there would
// invalidate the layer every frame and defeat the whole point of the caching.
private class EdgeBandCache {
    var shader: android.graphics.SweepGradient? = null
    var angleKey: Float = -1f
    var cornerKey: Float = -1f
    // 【V8.381 横屏修复】旋转下 minDim 不变导致 cornerKey 不变、路径不重建 ->
    // 竖屏形状的路径被画进横屏画布，出现"竖屏框 + 中间竖条"。改用 w/h 本身做闸门。
    var wKey: Float = -1f
    var hKey: Float = -1f
}

    @Composable
    internal fun EdgePulseBand(
        coverColors: List<Int>,
        accentColor: Color
    ) {
    val accentHue = remember(accentColor) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(android.graphics.Color.rgb(
            (accentColor.red * 255).toInt().coerceIn(0, 255),
            (accentColor.green * 255).toInt().coerceIn(0, 255),
            (accentColor.blue * 255).toInt().coerceIn(0, 255)), hsv)
        hsv[0]
    }
    // 【V9.40】边缘灯色相统一走 accentColor（与按钮/歌词高亮/VU 表同一个封面主色源）：
    // 原来优先用 coverColors.firstOrNull（调色板第一个色，可能是封面里某个偏红的小区域），
    // 导致边缘发红光而按钮/歌词是绿色 —— 同一首歌出现两种"封面色"。accentColor 已经过
    // CoverTone.calm 收敛、色相保留，用它才真正"对齐封面取色"。
    val hueBase = (accentHue + 360f) % 360f

    // 流动：色相沿边缘绕圈（极慢，近乎静止）
    // V8.67 The sweep gradient rotates once per 25s and the breathe cycle is 8s, yet both
    // were driven at 60fps. Rebuilding an android SweepGradient, two Paints and a
    // BlurMaskFilter sixty times a second is what actually blew the frame budget (the mask
    // filter especially - it re-tessellates the glow on every frame). 20fps for a 25s
    // rotation is invisible, and the breathe curve is reproduced from the same keyframes.
    // 【V8.428】同上游：相位来自统一 ticker（原来这里是第二个独立的 20Hz 环）。
    // keyframes 0.30@0 → 1.00@4000 → 0.30@8000 的缓动已在 PlayerUiTicker 里算好（breathe8）。
    val uiFrame2 = PlayerUiTicker.frame.value
    val flow = uiFrame2.flowAlt
    val breathe = uiFrame2.breathe8

    // Hoisted: Paint, SweepGradient and the Path are built once, not per frame. The gauge
    // angle is committed via setLocalMatrix only when the ticker actually moved it.
    val glowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND } }
    val corePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND } }
    val sweepMatrix = remember { android.graphics.Matrix() }
    val ringPathAndroid = remember { android.graphics.Path() }
    val cache = remember { EdgeBandCache() }

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        if (w <= 50f || h <= 50f) return@Canvas
        val minDim = minOf(w, h)
        val tk = minDim * 0.010f          // 线宽基准（比原 0.014 更细）
        // ★【2026-11-01】贴边：原来 inset = 1% 屏宽（约 12px），光带和屏幕边缘之间
        //   有一道明显空隙。现在 inset = 线宽的一半，描边正好压在屏幕边缘上（0 起）。
        val inset = tk / 2f
        // 【V8.113+】只保留两条长边、删除两条短边：
        // 竖屏（高≥宽）长边为左右两条竖边；横屏长边为上下两条横边。
        // 软头（Cap.ROUND）让长边两端柔和收尾，不再画圆角整框。
        val longVertical = h >= w
        // 几何仅在尺寸/旋转变化时重建，其余帧复用同一条 Path。
        // 闸门用 w/h：90° 旋转时 minDim 不变，仅靠 cornerKey 不会触发重建。
        if (w != cache.wKey || h != cache.hKey) {
            ringPathAndroid.reset()
            if (longVertical) {
                // 左右两条长竖边
                ringPathAndroid.moveTo(inset, inset)
                ringPathAndroid.lineTo(inset, h - inset)
                ringPathAndroid.moveTo(w - inset, inset)
                ringPathAndroid.lineTo(w - inset, h - inset)
            } else {
                // 上下两条长横边
                ringPathAndroid.moveTo(inset, inset)
                ringPathAndroid.lineTo(w - inset, inset)
                ringPathAndroid.moveTo(inset, h - inset)
                ringPathAndroid.lineTo(w - inset, h - inset)
            }
            cache.wKey = w
            cache.hKey = h
            cache.cornerKey = -1f
        }

        val breatheAmp = breathe.coerceIn(0f, 1f)
        val cx = w / 2f; val cy = h / 2f

        drawIntoCanvas { canvas ->
            val c = 0.55f
            val vBright = 0.95f
            val vDim = 0.32f
            // The sweep gradient depends only on the hue and the gauge angle. Both are
            // quantised, so on the vast majority of frames the existing shader is reused.
            val angle = (flow * 360f)
            val key = hueBase * 0.01f + angle
            val sh = cache.shader
            val grad = if (sh == null || key != cache.angleKey) {
                val c1 = android.graphics.Color.HSVToColor(floatArrayOf(hueBase, c, vBright))
                val c2 = android.graphics.Color.HSVToColor(floatArrayOf(hueBase + 30f, c, vDim))
                val c3 = android.graphics.Color.HSVToColor(floatArrayOf(hueBase, c, vBright))
                val c4 = android.graphics.Color.HSVToColor(floatArrayOf((hueBase - 30f + 360f) % 360f, c, vDim))
                val c5 = android.graphics.Color.HSVToColor(floatArrayOf(hueBase, c, vBright))
                android.graphics.SweepGradient(
                    cx, cy,
                    intArrayOf(c1, c2, c3, c4, c5),
                    floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1.0f)
                ).also { cache.shader = it; cache.angleKey = key }
            } else sh
            sweepMatrix.setRotate(angle, cx, cy)
            grad.setLocalMatrix(sweepMatrix)

            glowPaint.strokeWidth = tk * 3.0f
            glowPaint.shader = grad
            glowPaint.alpha = (breatheAmp * 255).toInt().coerceIn(0, 255)
            if (glowPaint.maskFilter == null) {
                glowPaint.maskFilter = BlurMaskFilter(tk * 1.8f, BlurMaskFilter.Blur.NORMAL)
            }
            corePaint.strokeWidth = tk * 0.9f
            corePaint.shader = grad
            corePaint.alpha = (breatheAmp * 255).toInt().coerceIn(0, 255)

            canvas.nativeCanvas.drawPath(ringPathAndroid, glowPaint)
            canvas.nativeCanvas.drawPath(ringPathAndroid, corePaint)
        }
    }
    }


// 【V8.182 过渡可视化】DJ 交叉淡化的现场反馈：一条进度条 + A/B 两轨电平。
// 只在过渡 ACTIVE 期出现（MusicService 会把非过渡期的数值归零），结束后自动收起。
@Composable
internal fun XfadeVisualizer(
    progress: Float,
    rmsA: Float,
    rmsB: Float,
    accentColor: Color
) {
    val p = progress.coerceIn(0f, 1f)
    val a = rmsA.coerceIn(0f, 1f)
    val b = rmsB.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp, vertical = 6.dp)
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(accentColor.copy(alpha = 0.14f))
    ) {
        // A 轨：从左端向右退去（过渡起点满，终点空）
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(1f - p)
                .background(accentColor.copy(alpha = 0.35f + 0.55f * a))
        )
        // B 轨：从右端向左进入（过渡终点满）
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(p)
                .align(Alignment.CenterEnd)
                .background(Color.White.copy(alpha = 0.70f + 0.30f * b))
        )
        // 中点标记：等功率交叉的响度平衡点
        Box(
            Modifier
                .fillMaxHeight(0.35f)
                .width(2.dp)
                .align(Alignment.Center)
                .background(accentColor.copy(alpha = 0.9f))
        )
    }
}

/**
 * 【V8.280】轮询 USB 独占（新引擎）是否已占用 DAC。
 * 占用时 VU 表自动让位给 DAC 设备胶囊（DacInfoBar），判定与 DacInfoBar 完全一致
 * （UsbDacManager.isClaimed()），故两者天然互斥、不会同时出现。
 * 以 helper 形式提供，便于在播放页各子 composable 的 VU 渲染处就近取用
 * （dacActive 无法跨子 composable 作用域共享，故各自就近轮询，开销极低）。
 */
@Composable
private fun rememberDacActive(): Boolean {
    var dacActive by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            dacActive = try {
                com.sdw.music.player.core.audio.engine.UsbDacManager.isClaimed()
            } catch (_: Throwable) { false }
            kotlinx.coroutines.delay(if (dacActive) 1000L else 3000L)
        }
    }
    return dacActive
}

