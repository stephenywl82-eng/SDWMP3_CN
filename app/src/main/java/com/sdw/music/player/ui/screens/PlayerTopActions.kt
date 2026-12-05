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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerTopBar(
    showMenu: Boolean,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onNavigateBack: () -> Unit,
    onDelete: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onSleepTimer: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    // 【V8.139】把底部功能键（收藏 / 分享 / DSP 均衡器）同步进右上角三点菜单
    isCurrentSongFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onShare: () -> Unit = {},
    // 【Lyrico 联动】传入当前歌曲路径，供三点菜单「用 Lyrico 编辑」打开外部标签编辑器；
    // onLyricoEditReturned 在 Lyrico 编辑返回后回调（携带 result extras），由调用方就地刷新封面/标签
    currentSongPath: String = "",
    onLyricoEditReturned: (extras: Bundle?) -> Unit = {},
    onToggleEqualizer: () -> Unit = {},
    // 【DTS-in-menu】三点菜单里的 DTS 环绕开关（开→M/S 声场，关→旁路）
    dtsEnabled: Boolean = false,
    onToggleDts: () -> Unit = {},
    // 【V8.177】三点菜单里的原声直通开关（与设置页同一把 key：settings/direct_passthrough）
    directPassthrough: Boolean = false,
    onToggleDirectPassthrough: () -> Unit = {},
    // 【V8.177】三点菜单里的自动增益（AGC）开关（与设置页同一把 key：settings/agc_enabled）
    agcEnabled: Boolean = false,
    onToggleAgc: () -> Unit = {},
    // 【V8.274】三点菜单里的「三行歌词」开关（封面下、频谱表上那三行）。
    // 存在 settings/player_inline_lyrics（与 DTS / AGC 同一份 prefs），默认开。
    inlineLyrics: Boolean = true,
    onToggleInlineLyrics: () -> Unit = {},
    // 【VU 表开关】三点菜单里的「VU 表」开关，与进度条上方 VuMeter 共用 player_visual_mode（VU ↔ NONE）
    vuEnabled: Boolean = false,
    onToggleVu: () -> Unit = {},
    // 【V9.20t】三点菜单里的「沉浸模式」开关（与设置页同一把 key：sdw_music_prefs/immersive_player）
    immersivePlayer: Boolean = false,
    onToggleImmersive: () -> Unit = {},
    // 【音频诊断】右上角三点菜单入口：跳到 AudioDiagnosticScreen（输出路由 / 采样率 / bit-perfect 实时诊断）
    onNavigateToAudioDiagnostic: () -> Unit = {},
    // 【V9.61】右上角三点菜单入口：跳到磁带滤镜 TapeDeckScreen
    onNavigateToTapeDeck: () -> Unit = {},
    // [UI-TIDY] Razr 外屏 / 紧凑屏的复用出口：占位符换成自定义中间内容、压掉竖向内边距、挂外屏专属 modifier。
    center: @Composable RowScope.() -> Unit = {
        Text("", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
    },
    verticalPadding: Dp = 4.dp,
    backIconSize: Dp = 36.dp,
    // [2026-10-29] 顶栏三颗键（返回 / 队列 / 三点）跟随封面主色，与播放键、走带键、
    // 底部功能键同一套取色；未传时回落主题 primary，行为与改动前一致。
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // 【2026-10-29】顶栏三颗键（返回 / 歌单 / 三点）全部 ghost 透明：无圆形背景，
    // 仅以封面主色 accentColor 着色图标，顶栏不再比内容抢眼，与播放/走带键同一套取色。
    // 【Lyrico 联动】打开 Lyrico 单曲编辑页；返回后把 result extras 抛给 onLyricoEditReturned，
    // 由调用方（PlayerScreen）就地刷新封面/标签（含从被改写文件重新抽封面，绕过平台 albumart 缓存）
    val lyricoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            onLyricoEditReturned(result.data?.extras)
        }
    }
    fun launchLyricoEdit() {
        val intent = buildLyricoEditIntent(context, currentSongPath)
        when {
            intent == null -> Toast.makeText(context, R.string.lyrico_edit_unsupported, Toast.LENGTH_SHORT).show()
            intent.resolveActivity(context.packageManager) == null ->
                Toast.makeText(context, R.string.lyrico_not_installed, Toast.LENGTH_LONG).show()
            else -> lyricoLauncher.launch(intent)
        }
    }
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = verticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(
            onClick = onNavigateBack,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(backIconSize),
            // 【2026-10-29】返回键：背景透明（去圆形底）、图标用封面主色(封面取色)，
            // 与歌单/三点键同走 ghost 透明风，仅显示图标本身。
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = Color.Transparent,
                contentColor = accentColor
            )
        ) {
            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.action_back), modifier = Modifier.size(24.dp))
        }
        center()
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(
                onClick = onNavigateToQueue,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp),
                // 【2026-10-29】歌单(队列)键：背景透明、图标用封面主色(封面取色)，
                // 与返回/三点键的 filled 风格拉开层级，仅这一颗走 ghost 透明风。
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = accentColor
                )
            ) {
                Icon(Icons.Default.QueueMusic, stringResource(R.string.player_queue), modifier = Modifier.size(20.dp))
            }
            Box {
                FilledTonalIconButton(
                    onClick = onToggleMenu,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp),
                    // 【2026-10-29】三点菜单键：背景透明（去圆形底）、图标用封面主色(封面取色)，
                    // 与返回/歌单键同走 ghost 透明风，仅显示图标本身。
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = accentColor
                    )
                ) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.player_menu), modifier = Modifier.size(20.dp))
                }
                // [2026-10-29 · M3 Expressive] 三点菜单：长条 DropdownMenu → 底部抽屉。
                // 旧实现是一根从右上角一直拖到半山腰的硬边窄条，把封面 / 歌名 / 歌词整片盖住；
                // 抽屉从底部滑出，上半屏内容完全不挡，也更贴合单手操作。内部按功能拆成
                // 「快捷操作 / 音频引擎 / 显示与诊断 / 工具 / 危险操作」几张子容器卡片，
                // 不再 14 项密密麻麻排成一长条。
                if (showMenu) {
                    val overflowSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = onDismissMenu,
                        sheetState = overflowSheetState,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        scrimColor = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp)
                                .padding(top = 4.dp, bottom = 24.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            // ① 快捷操作：一排 4 个大图标胶囊（最常用的四个动作）
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                SheetQuickAction(
                                    icon = if (isCurrentSongFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    label = stringResource(if (isCurrentSongFavorite) R.string.action_unfavorite else R.string.action_favorite),
                                    tint = if (isCurrentSongFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    onClick = { onDismissMenu(); onToggleFavorite() }
                                )
                                SheetQuickAction(
                                    icon = Icons.Default.PlaylistAdd,
                                    label = stringResource(R.string.playlist_add_to),
                                    onClick = { onDismissMenu(); onAddToPlaylist() }
                                )
                                SheetQuickAction(
                                    icon = Icons.Default.Timer,
                                    label = stringResource(R.string.title_sleep_timer),
                                    onClick = { onDismissMenu(); onSleepTimer() }
                                )
                                SheetQuickAction(
                                    icon = Icons.Default.Share,
                                    label = stringResource(R.string.action_share),
                                    onClick = { onDismissMenu(); onShare() }
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            // ② 音频引擎（DSP 均衡器 / DTS / 原声直通 / AGC）
                            SheetGroupCard(title = "音频引擎") {
                                SheetActionRow(
                                    icon = Icons.Default.Equalizer,
                                    text = stringResource(R.string.title_dsp_equalizer),
                                    onClick = { onDismissMenu(); onToggleEqualizer() }
                                )
                                // 【V9.61】磁带滤镜入口（复古磁带机音色：低通/底噪/机械抖晃）
                                SheetActionRow(
                                    icon = Icons.Default.Album,
                                    text = stringResource(R.string.tape_title),
                                    onClick = { onDismissMenu(); onNavigateToTapeDeck() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.Audiotrack,
                                    text = stringResource(if (dtsEnabled) R.string.menu_dts_on else R.string.menu_dts_off),
                                    checked = dtsEnabled,
                                    // 【V9.4】原声直通开启时 DTS 被旁路，菜单项一并锁定，避免误导
                                    enabled = !directPassthrough,
                                    onClick = { onDismissMenu(); onToggleDts() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.SurroundSound,
                                    text = stringResource(if (directPassthrough) R.string.menu_direct_passthrough_on else R.string.menu_direct_passthrough_off),
                                    checked = directPassthrough,
                                    onClick = { onDismissMenu(); onToggleDirectPassthrough() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.GraphicEq,
                                    text = stringResource(if (agcEnabled) R.string.menu_agc_on else R.string.menu_agc_off),
                                    checked = agcEnabled,
                                    onClick = { onDismissMenu(); onToggleAgc() }
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            // ③ 显示与诊断
                            SheetGroupCard(title = "显示与诊断") {
                                SheetActionRow(
                                    icon = Icons.Default.Lyrics,
                                    text = stringResource(if (inlineLyrics) R.string.menu_inline_lyrics_on else R.string.menu_inline_lyrics_off),
                                    checked = inlineLyrics,
                                    onClick = { onDismissMenu(); onToggleInlineLyrics() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.BarChart,
                                    text = stringResource(if (vuEnabled) R.string.menu_vu_on else R.string.menu_vu_off),
                                    checked = vuEnabled,
                                    onClick = { onDismissMenu(); onToggleVu() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.Fullscreen,
                                    text = stringResource(if (immersivePlayer) R.string.menu_immersive_on else R.string.menu_immersive_off),
                                    checked = immersivePlayer,
                                    onClick = { onDismissMenu(); onToggleImmersive() }
                                )
                                SheetActionRow(
                                    icon = Icons.Default.QueryStats,
                                    text = stringResource(R.string.settings_audio_diag),
                                    onClick = { onDismissMenu(); onNavigateToAudioDiagnostic() }
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            // ④ 工具
                            SheetGroupCard(title = "工具") {
                                SheetActionRow(
                                    icon = Icons.Default.Edit,
                                    text = stringResource(R.string.action_edit_with_lyrico),
                                    onClick = { onDismissMenu(); launchLyricoEdit() }
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            // ⑤ 破坏性操作：单独一张卡片，整行走 error 色，和上面彻底隔开
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SheetActionRow(
                                    icon = Icons.Default.Delete,
                                    text = stringResource(R.string.player_delete_song),
                                    danger = true,
                                    onClick = { onDismissMenu(); onDelete() }
                                )
                            }
                        }
                    }
                }
                // [2026-10-29] 旧的长条 DropdownMenu 已停用（expanded 恒 false，不会组合）。
                // 新入口是上面的底部抽屉；这段保留仅为回滚参考，后续可整段删除。
                DropdownMenu(
                    expanded = false,
                    onDismissRequest = onDismissMenu
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.title_sleep_timer)) },
                        onClick = { onDismissMenu(); onSleepTimer() },
                        leadingIcon = { Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.playlist_add_to)) },
                        onClick = { onDismissMenu(); onAddToPlaylist() },
                        leadingIcon = { Icon(Icons.Default.QueueMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(if (isCurrentSongFavorite) R.string.action_unfavorite else R.string.action_favorite)) },
                        onClick = { onDismissMenu(); onToggleFavorite() },
                        leadingIcon = { Icon(if (isCurrentSongFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share)) },
                        onClick = { onDismissMenu(); onShare() },
                        leadingIcon = { Icon(Icons.Default.Share, stringResource(R.string.action_share), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit_with_lyrico)) },
                        onClick = { onDismissMenu(); launchLyricoEdit() },
                        leadingIcon = { Icon(Icons.Default.Edit, stringResource(R.string.action_edit_with_lyrico), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.title_dsp_equalizer)) },
                        onClick = { onDismissMenu(); onToggleEqualizer() },
                        leadingIcon = { Icon(Icons.Default.Equalizer, stringResource(R.string.title_dsp_equalizer), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    // 【DTS-in-menu】紧跟 DSP 均衡器（都是音频处理），删除这种破坏性操作留在最后
                    DropdownMenuItem(
                        // 【V9.4】原声直通开启时 DTS 被旁路，菜单项一并锁定，避免误导
                        enabled = !directPassthrough,
                        text = { Text(stringResource(if (dtsEnabled) R.string.menu_dts_on else R.string.menu_dts_off)) },
                        onClick = { onDismissMenu(); onToggleDts() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Audiotrack,
                                stringResource(if (dtsEnabled) R.string.menu_dts_on else R.string.menu_dts_off),
                                tint = if (!directPassthrough && dtsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【V8.177】原声直通：整条 DSP 旁路（限幅/softClip 也旁路），
                    // 状态与设置页共用 settings/direct_passthrough，两边永远一致。
                    DropdownMenuItem(
                        text = { Text(stringResource(if (directPassthrough) R.string.menu_direct_passthrough_on else R.string.menu_direct_passthrough_off)) },
                        onClick = { onDismissMenu(); onToggleDirectPassthrough() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.SurroundSound,
                                stringResource(if (directPassthrough) R.string.menu_direct_passthrough_on else R.string.menu_direct_passthrough_off),
                                tint = if (directPassthrough) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【V8.177】自动增益（AGC）：与设置页共用 settings/agc_enabled。
                    // native 里默认关，之前界面上完全没有开关，只能靠诊断页那一格才知道它存在。
                    DropdownMenuItem(
                        text = { Text(stringResource(if (agcEnabled) R.string.menu_agc_on else R.string.menu_agc_off)) },
                        onClick = { onDismissMenu(); onToggleAgc() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.GraphicEq,
                                stringResource(if (agcEnabled) R.string.menu_agc_on else R.string.menu_agc_off),
                                tint = if (agcEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【V8.274】三行歌词开关：紧跟在歌词/音频处理项后面，删除留在最后。
                    DropdownMenuItem(
                        text = { Text(stringResource(if (inlineLyrics) R.string.menu_inline_lyrics_on else R.string.menu_inline_lyrics_off)) },
                        onClick = { onDismissMenu(); onToggleInlineLyrics() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Lyrics,
                                stringResource(if (inlineLyrics) R.string.menu_inline_lyrics_on else R.string.menu_inline_lyrics_off),
                                tint = if (inlineLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【VU 表开关】VU 表开关：紧跟三行歌词（同属「进度条上方可视化」），删除留在最后。
                    DropdownMenuItem(
                        text = { Text(stringResource(if (vuEnabled) R.string.menu_vu_on else R.string.menu_vu_off)) },
                        onClick = { onDismissMenu(); onToggleVu() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.BarChart,
                                stringResource(if (vuEnabled) R.string.menu_vu_on else R.string.menu_vu_off),
                                tint = if (vuEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【V9.20t】沉浸模式开关：与设置页共用 sdw_music_prefs/immersive_player，两边永远一致。
                    DropdownMenuItem(
                        text = { Text(stringResource(if (immersivePlayer) R.string.menu_immersive_on else R.string.menu_immersive_off)) },
                        onClick = { onDismissMenu(); onToggleImmersive() },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Fullscreen,
                                stringResource(if (immersivePlayer) R.string.menu_immersive_on else R.string.menu_immersive_off),
                                tint = if (immersivePlayer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // 【音频诊断】跳到 AudioDiagnosticScreen：实时显示输出路由 / 采样率 / bit-perfect 状态等。
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings_audio_diag)) },
                        onClick = { onDismissMenu(); onNavigateToAudioDiagnostic() },
                        leadingIcon = { Icon(Icons.Default.QueryStats, stringResource(R.string.settings_audio_diag), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.player_delete_song), color = Color.Red) },
                        onClick = { onDismissMenu(); onDelete() },
                        leadingIcon = { Icon(Icons.Default.Delete, stringResource(R.string.action_delete), tint = Color.Red) }
                    )
                                }
            }
        }

    }
}

/** Album cover art with glow ring and loading/error fallback. */

@Composable
private fun SheetQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = tint,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, label, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(72.dp)
        )
    }
}

/**
 * 分组子容器：一张 24dp 圆角 Surface 卡片里放若干行。
 * 卡片底色比抽屉容器低一级（surfaceContainerLow vs High），形成清晰的层级。
 */

@Composable
private fun SheetGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            content()
        }
    }
}

/**
 * 抽屉里的一行：[checked] 非空表示这是个开关（右侧给 Switch，整行可点切换），
 * [danger] 表示破坏性操作（图标与文字走 error 色）。
 */

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    text: String,
    checked: Boolean? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val disabledTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = when {
                !enabled -> disabledTint
                danger -> MaterialTheme.colorScheme.error
                checked == true -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = when {
                !enabled -> disabledTint
                danger -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (checked != null) {
            ExpressiveSwitch(checked = checked, enabled = enabled, onCheckedChange = { onClick() })
        }
    }
}

