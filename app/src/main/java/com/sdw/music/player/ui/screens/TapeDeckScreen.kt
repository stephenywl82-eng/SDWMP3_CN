package com.sdw.music.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sdw.music.player.R
import com.sdw.music.player.ui.components.ImmersiveSystemBars
import com.sdw.music.player.core.audio.dsp.TapeDeckManager
import com.sdw.music.player.core.audio.playback.MusicService
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// [V9.62] 磁带滤镜 (Tape Deck) 独立页面 —— 复古磁带机主题 UI
// 立体机身 / 金属复古走带键 / 真实 RMS VU 表 / 三种机身主题 / 多语言跟随。
// 音效作用于本播放器音源；UI 仅负责参数下发与视觉，不动音频链算法。
// ============================================================================

/** 机身主题：经典银 / 午夜黑 / 复古红。每套含面板渐变、强调色、磁带窗色。 */
private enum class DeckTheme(val key: String, val panelTop: Color, val panelBottom: Color, val bezel: Color,
                             val accent: Color, val window: Color, val label: androidx.compose.ui.text.AnnotatedString) {
    SILVER("silver", Color(0xFF4A4E52), Color(0xFF26292C), Color(0xFF6E7479), Color(0xFFE8C15A), Color(0xFF0E1113),
        androidx.compose.ui.text.buildAnnotatedString { append("SILVER") }),
    MIDNIGHT("midnight", Color(0xFF2B3138), Color(0xFF12161B), Color(0xFF46505A), Color(0xFF4FD1B0), Color(0xFF080B0E),
        androidx.compose.ui.text.buildAnnotatedString { append("MIDNIGHT") }),
    RED("red", Color(0xFF5A2C2C), Color(0xFF2A1414), Color(0xFF7E4242), Color(0xFFF0A24B), Color(0xFF160C0C),
        androidx.compose.ui.text.buildAnnotatedString { append("VINTAGE") });

    companion object { fun fromKey(k: String) = values().firstOrNull { it.key == k } ?: SILVER }
}

private val TapeBg = Color(0xFF0E1012)
private val TapeText = Color(0xFFE6ECEA)
private val TapeTextDim = Color(0xFF8A9694)
private val TapeRed = Color(0xFFE05A47)
private val TapeTeal = Color(0xFF4FD1B0)
private val TapeAmber = Color(0xFFE8A33D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapeDeckScreen(onBack: () -> Unit, lyrics: String? = null) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(TapeDeckManager.isEnabled(context)) }
    var tapeType by remember { mutableStateOf(TapeDeckManager.getType(context)) }
    var params by remember { mutableStateOf(TapeDeckManager.getParams(context)) }
    var playing by remember { mutableStateOf(MusicService.instance?.isPlaying() == true) }

    // 机身主题（持久化）；[V9.66] 首次进入时根据当前语言自动选主题，之后尊重用户手动选择。
    val themePrefs = remember { context.getSharedPreferences("tape_deck_dsp", android.content.Context.MODE_PRIVATE) }
    val themeAuto = remember {
        val lang = try { com.sdw.music.player.core.config.AppLanguageManager.getCurrent(context) } catch (_: Throwable) { "" }
        when {
            lang.startsWith("zh") -> "red"       // 中文 → 复古红（VINTAGE）
            lang == "ja" -> "midnight"           // 日文 → 午夜黑
            lang == "en" || lang.isEmpty() -> "silver"  // 英文/跟随系统 → 经典银
            else -> "silver"
        }
    }
    var theme by remember {
        mutableStateOf(DeckTheme.fromKey(themePrefs.getString("deck_theme", themeAuto) ?: themeAuto))
    }

    // [V9.64] 全屏沉浸：隐藏状态栏+导航栏，页面铺满整屏。
    ImmersiveSystemBars(hideNavigationBar = true)
    DisposableEffect(Unit) {
        TapeDeckManager.restore(context)
        onDispose { }
    }
    BackHandler { onBack() }

    // 实时 RMS + 当前歌名
    // [V9.73] 电平直接对接音频诊断的 readBandLevels：[21]=rmsL [22]=rmsR [16]=低频(0-60Hz)能量
    var rmsL by remember { mutableStateOf(0f) }
    var rmsR by remember { mutableStateOf(0f) }
    // [V9.90] 复古电平灯包络：快起慢落 + 峰值保持（像老录音机跟鼓点一蹦一蹦）
    var envL by remember { mutableStateOf(0f) }     // 包络后的电平（驱动灯）
    var envR by remember { mutableStateOf(0f) }
    var peakHoldL by remember { mutableStateOf(0f) } // 峰值保持（红灯挂住）
    var peakHoldR by remember { mutableStateOf(0f) }
    var peakTimerL by remember { mutableStateOf(0) } // 峰值保持倒计时（60ms 一帧）
    var peakTimerR by remember { mutableStateOf(0) }
    val levelBuf = remember { FloatArray(25) }
    var nowTitle by remember { mutableStateOf("") }
    var nowArtist by remember { mutableStateOf("") }
    var nowCover by remember { mutableStateOf("") }
    // [V9.86] 单行歌词：解析 LRC，按播放进度找当前行（歌名右侧显示）
    var nowPosition by remember { mutableStateOf(0L) }
    val lyricLines = remember(lyrics) {
        try { if (!lyrics.isNullOrBlank()) com.sdw.music.player.core.lyrics.LrcParser.parse(lyrics) else emptyList() }
        catch (_: Throwable) { emptyList() }
    }

    // [V9.85] 切歌动画：磁带弹出→换封面→插入。displayXxx 是磁带贴纸上"当前显示"的内容，
    // 在磁带弹出到顶点时才切换；eject=0 在带仓内，=1 完全抽出。
    var displayTitle by remember { mutableStateOf("") }
    var displayCover by remember { mutableStateOf("") }
    val ejectAnim = remember { Animatable(0f) }
    LaunchedEffect(nowTitle) {
        if (nowTitle.isBlank()) return@LaunchedEffect
        if (displayTitle.isBlank()) {          // 首次进入：直接贴好，不放动画
            displayTitle = nowTitle
            displayCover = nowCover
            return@LaunchedEffect
        }
        if (nowTitle == displayTitle) return@LaunchedEffect
        // [V9.86] 切歌过渡优化：抽出用较硬弹簧(干脆利落)，插回用低阻尼弹簧(轻轻卡入的回弹感)，
        // 顶点淡出到几乎透明再换贴纸，避免封面突变露馅。
        ejectAnim.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium))
        displayTitle = nowTitle
        displayCover = nowCover
        kotlinx.coroutines.delay(90)                       // 顶点稍停，让"抽出"动作到位
        ejectAnim.animateTo(0f, spring(0.62f, Spring.StiffnessMediumLow))
    }

    LaunchedEffect(Unit) {
        while (true) {
            val oboe = try { MusicService.instance?.oboeDirectPlayer } catch (_: Throwable) { null }
            // [V9.73] 用音频诊断同源的 25 段电平缓冲：L/R 独立 RMS，LED 灯随声道跳动
            // [V9.69] 播放状态只用 isPlaying() 判定：暂停后必须立即停齿轮，不再掺 RMS
            // （RMS 平滑残留会让暂停后 playing 仍 true，齿轮继续转）
            playing = try { MusicService.instance?.isPlaying() == true } catch (_: Throwable) { false }
            // [V9.75] 电平灯：只有正在播放时读电平；暂停/停止时 native 残留旧值不清零，
            // 直接强制归零，避免 STOP 状态 LED 还亮着 -16dB（用户反馈"不准"）。
            if (playing) {
                val got = try { oboe?.readBandLevels(levelBuf) ?: false } catch (_: Throwable) { false }
                if (got) {
                    rmsL = levelBuf.getOrElse(21) { 0f }
                    rmsR = levelBuf.getOrElse(22) { 0f }
                    // [V9.90] 低频(0-60Hz, [16])加权到鼓点：低频强时把电平抬高，制造"跟 kick 蹦"的感觉。
                    // band 能量范围 0~4，RMS 0~1，低频权重 0.35 混合后仍是合理幅度。
                    val bass = (levelBuf.getOrElse(16) { 0f } / 4f).coerceIn(0f, 1f)
                    val kick = bass * 0.35f
                    val targetL = (rmsL + kick).coerceIn(0f, 1f)
                    val targetR = (rmsR + kick).coerceIn(0f, 1f)
                    // 快起慢落包络：上升直接用目标(瞬间弹起)，下降每帧衰减 12%(约 0.5s 落)
                    envL = if (targetL > envL) targetL else envL * 0.88f
                    envR = if (targetR > envR) targetR else envR * 0.88f
                    // 峰值保持：新峰值刷新并重置 ~0.8s 倒计时，倒计时结束缓慢回落
                    if (envL >= peakHoldL) { peakHoldL = envL; peakTimerL = 14 }
                    else if (peakTimerL > 0) peakTimerL-- else peakHoldL = maxOf(envL, peakHoldL - 0.012f)
                    if (envR >= peakHoldR) { peakHoldR = envR; peakTimerR = 14 }
                    else if (peakTimerR > 0) peakTimerR-- else peakHoldR = maxOf(envR, peakHoldR - 0.012f)
                }
            } else {
                rmsL = 0f; rmsR = 0f
                envL = 0f; envR = 0f
                peakHoldL = 0f; peakHoldR = 0f
                peakTimerL = 0; peakTimerR = 0
            }
            val s = try { MusicService.currentSong } catch (_: Throwable) { null }
            if (s != null) { nowTitle = s.title; nowArtist = s.artist; nowCover = s.albumArtUri }
            // [V9.86] 播放进度（驱动单行歌词）
            nowPosition = try { MusicService.instance?.getCurrentPosition() ?: 0L } catch (_: Throwable) { 0L }
            kotlinx.coroutines.delay(60L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TapeBg)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        // ---- 顶栏 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "返回", tint = TapeText)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.tape_title), color = TapeText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(TapeRed.copy(alpha = 0.18f))
                            .border(1.dp, TapeRed.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) { Text("DSP", color = TapeRed, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                Text("TAPE DECK DSP  //  WM-FX84", color = TapeTextDim, fontSize = 11.sp, letterSpacing = 1.2.sp)
            }
            Text("◉ SES #6369", color = TapeTeal, fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(TapeTeal.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp))
        }

        Spacer(Modifier.height(14.dp))

        // ---- 状态卡 + BYPASS ----
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TapePanelBg)
            .border(1.dp, TapePanelBorder, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(if (enabled) TapeTeal else TapeTextDim))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (enabled) stringResource(R.string.tape_on) else stringResource(R.string.tape_off),
                    color = TapeText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("WM-84  ·  LO-FI  ·  LPF ${params.lpfHz.toInt()} Hz  ·  DY+", color = TapeTextDim, fontSize = 11.sp)
            }
            // [V9.67] 按钮语义明确化：原来恒显示"BYPASS"会让用户误以为点它是开旁通(原声)，
            // 实际却是开启滤镜 —— 这是"开启bypass从没正常出声"的真凶。现在文字随状态变。
            Button(onClick = { enabled = !enabled; TapeDeckManager.setEnabled(context, enabled, params) },
                colors = ButtonDefaults.buttonColors(containerColor = if (enabled) TapeAmber else TapePanelBorder,
                    contentColor = if (enabled) TapeBg else TapeText), shape = RoundedCornerShape(12.dp)) {
                Text(if (enabled) "⏻ ${stringResource(R.string.tape_filter_off)}" else "⏻ ${stringResource(R.string.tape_filter_on)}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---- 机身主题切换 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tape_theme), color = TapeTextDim, fontSize = 11.sp,
                modifier = Modifier.width(64.dp))
            DeckTheme.entries.forEach { t ->
                val sel = theme == t
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (sel) t.accent.copy(alpha = 0.22f) else Color(0xFF1B2023))
                        .border(1.dp, if (sel) t.accent else Color(0xFF2E383C), RoundedCornerShape(10.dp))
                        .clickable {
                            theme = t
                            themePrefs.edit().putString("deck_theme", t.key).apply()
                        },
                    contentAlignment = Alignment.Center
                ) { Text(t.label, color = if (sel) t.accent else TapeTextDim, fontSize = 10.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                Spacer(Modifier.width(6.dp))
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---- 立体磁带机本体（[V9.85] 切歌时整盘磁带抽出→换贴纸→插回）----
        // graphicsLayer 只作用于卡带本体，电平灯/歌名/按键不受影响。
        Box(
            Modifier.graphicsLayer {
                val e = ejectAnim.value
                // [V9.87] 去掉倾斜/透视，纯垂直抽出插入（用户不要斜的动画）
                translationY = -e * 150f              // 向上抽出
                scaleX = 1f + e * 0.04f
                scaleY = 1f + e * 0.04f
                alpha = 1f - e * 0.92f                // 顶点几乎全透明，换封面无突变
            }
        ) {
            TapeTransportVisual(enabled = enabled, playing = playing, tapeType = tapeType, theme = theme, rms = rmsL, coverUri = displayCover)
        }

        Spacer(Modifier.height(12.dp))

        // [V9.73] 复古 LED 电平灯（替代 VU 表，数据对接音频诊断 readBandLevels）
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LedLevelMeter("L", envL, peakHoldL, theme.accent)
            LedLevelMeter("R", envR, peakHoldR, theme.accent)
        }

        Spacer(Modifier.height(14.dp))

        // ---- 播放控制（歌名 + 复古走带键）----
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TapePanelBg)
            .border(1.dp, TapePanelBorder, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            // [V9.86] 当前歌词行：按播放进度匹配 LRC，歌名右侧单行显示
            val currentLyricLine by remember(lyricLines) {
                derivedStateOf {
                    if (lyricLines.isEmpty()) null
                    else {
                        val idx = com.sdw.music.player.core.lyrics.LrcParser.findCurrentLineIndex(lyricLines, nowPosition)
                        if (idx in lyricLines.indices) lyricLines[idx].text.takeIf { it.isNotBlank() } else null
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Audiotrack, null, tint = theme.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (nowTitle.isNotBlank()) nowTitle else stringResource(R.string.tape_not_playing),
                        color = TapeText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (nowArtist.isNotBlank()) Text(nowArtist, color = TapeTextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // [V9.87] 复古 LED 跑马灯歌词：黑底点阵屏 + 文字无缝循环滚动（替代右侧斜体单行）
            Spacer(Modifier.height(8.dp))
            RetroMarqueeLyric(currentLyricLine ?: "♪  ${stringResource(R.string.tape_not_playing)}", theme.accent)
            Spacer(Modifier.height(10.dp))
            RetroTransportRow(
                playing = playing,
                accent = theme.accent,
                onPrev = { MusicService.instance?.playPrevious(false); playing = true },
                onPlay = { MusicService.instance?.resume(); playing = true },     // [V9.69] 播放键只做播放
                onPause = { MusicService.instance?.pause(); playing = false },   // [V9.69] 暂停键只做暂停
                onNext = { MusicService.instance?.playNext(false); playing = true }
            )
        }

        Spacer(Modifier.height(18.dp))

        // ---- 磁带类型预设 ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tape_presets), color = TapeText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.tape_presets_sub), color = TapeTextDim, fontSize = 10.sp)
            }
            // [V9.70] 已删除"播放试听"按钮（用户不需要，直接用下面的磁带类型切换即可听效果）
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TapeDeckManager.TapeType.entries.forEach { t ->
                TapeTypeCard(type = t, selected = tapeType == t, modifier = Modifier.weight(1f), onClick = {
                    tapeType = t
                    params = TapeDeckManager.Params.from(t)
                    TapeDeckManager.setType(context, t)
                })
            }
        }

        Spacer(Modifier.height(18.dp))

        // ---- 参数调节 ----
        Text(stringResource(R.string.tape_filter_sat), color = TapeText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("01 // LOW-PASS FILTER & MAGNETIC SATURATION", color = TapeTextDim, fontSize = 10.sp)
        Spacer(Modifier.height(6.dp))
        TapeSlider(stringResource(R.string.tape_lpf), params.lpfHz, 500f, 16000f, "${params.lpfHz.toInt()} Hz", theme.accent) {
            params = params.copy(lpfHz = it); TapeDeckManager.setCustomParams(context, params)
        }
        TapeSlider(stringResource(R.string.tape_noise), params.noise, 0f, 1f, "${(params.noise * 100).toInt()}%", TapeAmber) {
            params = params.copy(noise = it); TapeDeckManager.setCustomParams(context, params)
        }
        TapeSlider(stringResource(R.string.tape_wow), params.wow, 0f, 1f, "${(params.wow * 100).toInt()}%", TapeAmber) {
            params = params.copy(wow = it); TapeDeckManager.setCustomParams(context, params)
        }
        TapeSlider(stringResource(R.string.tape_sat), params.sat, 0f, 1f, "${(params.sat * 100).toInt()}%", TapeRed) {
            params = params.copy(sat = it); TapeDeckManager.setCustomParams(context, params)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private val TapePanelBg = Color(0xFF191E21)
private val TapePanelBorder = Color(0xFF2E383C)

/**
 * [V9.78] 照周杰伦《依然范特西》绿色磁带实物重构 —— 三段式：
 * ① 上部纸标签贴封面；② 中部透明磁带仓（两个卷轴窗 + 中间可见的深褐色磁带绷带，绝无封面）；
 * ③ 底部塑料带（磁头开口 / 定位孔 / 防滑纹）。
 * 用户明确要求：两个齿轮之间必须是「磁带可见的地方」，不是封面。
 */
@Composable
private fun TapeTransportVisual(enabled: Boolean, playing: Boolean, tapeType: TapeDeckManager.TapeType, theme: DeckTheme, rms: Float, coverUri: String) {
    val infinite = rememberInfiniteTransition(label = "reel")
    // [V9.79] 修复后台切回齿轮变慢：InfiniteTransition 的 animationSpec 在动画运行中改动不会重启，
    // 原来 tween(if(playing) 2400 else 60000) 在重建时 playing=false 用 60000ms 慢速启动，
    // 之后 playing 变 true 仍按 60000ms 跑。改为 spec 固定正常速度，停止冻结交给下面的
    // `if (playing) angle else 0f`，这样后台切回 playing=true 时立即是正常转速。
    val angleL by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), "reelL")
    val angleR by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(2000, easing = LinearEasing)), "reelR")

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(theme.panelTop, theme.panelBottom)))
            .border(1.dp, theme.bezel, RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("♪ STEREO CASSETTE PLAYER", color = theme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            Text("C-90", color = theme.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))

        // ===== 透明塑料卡带壳（横向约 1.6:1），带主题色 =====
        val shellTint = theme.accent
        Box(
            Modifier.fillMaxWidth().height(226.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(
                    shellTint.copy(alpha = 0.30f), Color(0xFF10191A), shellTint.copy(alpha = 0.20f), Color(0xFF070B0C))))
                .border(2.dp, shellTint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
        ) {
            Text("MEGA CLEAR  ·  TYPE ${tapeType.name}", color = Color(0xFF8A9698), fontSize = 8.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp))

            Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
                // [V9.81] 照实物重做：封面占满卡带正面主体（能看到人物脸和文字），
                // 两个卷轴窗嵌在封面上，两卷之间只留一个小窗口露出磁带
                // —— 这就是参考图的样子，也满足"齿轮中间是磁带可见的地方"。
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(3.dp))) {
                    if (coverUri.isNotBlank()) {
                        AsyncImage(model = coverUri, contentDescription = "磁带封面", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.04f)))
                    } else {
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(shellTint.copy(alpha = 0.35f), Color(0xFF1A1D20)))))
                    }
                    // 封面顶部细标签条：曲目 + SIDE A（仿实物印字）
                    Row(
                        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(nowTitleIfBlank(coverUri, stringResource(tapeType.labelRes), stringResource(R.string.tape_insert_cover)), color = Color.White.copy(alpha = 0.92f),
                            fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        Text("SIDE A", color = shellTint, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    // [V9.83] 1:1 复刻真实卡带几何（量自实物俯拍图）：
                    // 卡带宽高比 1.58:1；两个卷轴直径≈带宽 11%，圆心横向在带宽 30% / 72%
                    // —— 圆心距正好是带宽 42%（之前 SpaceBetween≈74% 太散、spacedBy6dp≈25% 太挤）；
                    // 圆心纵向≈带高 43%，即封面区内偏上。用 BoxWithConstraints 百分比绝对定位。
                    BoxWithConstraints(Modifier.align(Alignment.Center).fillMaxWidth().fillMaxHeight()) {
                        val cw = maxWidth
                        val ch = maxHeight
                        val reelSize = cw * 0.19f          // 卷轴直径 ≈ 封面区宽 19%（≈卡带全宽 11% 在窄屏下的可视尺寸）
                        val reelR = reelSize / 2
                        val cy = ch * 0.50f                // 封面区内垂直居中
                        val cxL = cw * 0.30f               // 左卷圆心 30%
                        val cxR = cw * 0.72f               // 右卷圆心 72%（圆心距 42%）
                        // 中间磁带可见窗：以两卷轴中点为中心，不能贴着某一侧
                        // [V9.84] 修正：之前用 cxL+reelR 为基准导致小窗偏左，改为 (cxL+cxR)/2 正中
                        val bandW = (cxR - cxL) - reelSize
                        val bandCenterX = (cxL + cxR) / 2f
                        Box(Modifier.offset(x = bandCenterX - bandW / 2, y = cy - 11.dp)) {
                            TapeBandWindow(bandW.coerceAtLeast(20.dp))
                        }
                        Box(Modifier.offset(x = cxL - reelR, y = cy - reelR)) {
                            ReelWindowDark(if (playing) angleL else 0f, playing, reelSize)
                        }
                        Box(Modifier.offset(x = cxR - reelR, y = cy - reelR)) {
                            ReelWindowDark(if (playing) angleR else 0f, playing, reelSize)
                        }
                    }
                }

                Spacer(Modifier.height(5.dp))

                // ============ ③ 底部：塑料带（磁头开口 + 定位孔 + 防滑纹）============
                Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                    val w = size.width; val h = size.height
                    val ow = w * 0.44f; val ol = (w - ow) / 2f; val ot = h * 0.12f
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF040506), Color(0xFF161C1E))),
                        Offset(ol, ot), Size(ow, h * 0.56f), CornerRadius(4f, 4f))
                    for (gx in listOf(ol + ow * 0.28f, ol + ow * 0.72f)) {
                        drawRoundRect(Color(0x3A4E585E), Offset(gx - 5f, ot + h * 0.14f), Size(10f, h * 0.32f), CornerRadius(2f, 2f))
                    }
                    for (hx in listOf(w * 0.16f, w * 0.50f, w * 0.84f)) {
                        drawCircle(Color(0xFF000000), radius = 8f, center = Offset(hx, h * 0.70f))
                        drawCircle(Color(0x30404A), radius = 8f, center = Offset(hx, h * 0.70f), style = Stroke(1.5f))
                    }
                    for (k in 0..3) {
                        val yy = h * 0.52f + k * 5f
                        drawLine(Color.White.copy(alpha = 0.06f), Offset(10f, yy), Offset(w * 0.13f, yy), strokeWidth = 1f)
                        drawLine(Color.White.copy(alpha = 0.06f), Offset(w * 0.87f, yy), Offset(w - 10f, yy), strokeWidth = 1f)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(if (enabled) "▶ PLAY  ·  ${stringResource(tapeType.labelRes)}" else "■ STOP  ·  STANDBY",
                color = theme.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50))
                .background(if (enabled && rms > 0.02f) TapeRed else Color(0x33444444)))
        }
    }
}

/** [V9.81] 两个卷轴之间的小磁带可见窗：露出深褐色磁带 + 细纹理，仿实物中间的透明观察窗。 */
@Composable
private fun TapeBandWindow(width: androidx.compose.ui.unit.Dp = 30.dp) {
    Box(
        Modifier.size(width = width, height = 22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF0A0806))
            .border(1.dp, Color(0x66B9B0A0), RoundedCornerShape(3.dp))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF24160B), Color(0xFF5A3C20), Color(0xFF2A1A0D))),
                Offset.Zero, Size(w, h))
            for (k in 0..3) {
                val yy = h * (0.18f + k * 0.21f)
                drawLine(Color(0xFF98703F).copy(alpha = 0.5f), Offset(2f, yy), Offset(w - 2f, yy), strokeWidth = 1f)
            }
        }
    }
}

/** 曲目信息条文案（有封面时显示磁带类型，无封面时提示贴封面）。 */
private fun nowTitleIfBlank(coverUri: String, typeLabel: String, insertCover: String): String =
    if (coverUri.isNotBlank()) "SIDE A   ·   $typeLabel   ·   C-90   ·   STEREO" else "— $insertCover —"

/**
 * [V9.92] 复古 LED 歌词屏：歌词能完整放下就静态居中显示（不裁切）；
 * 只有超长歌词才跑马灯无缝循环左滚（标准 marquee 行为，同 Android TextView）。
 */
@Composable
private fun RetroMarqueeLyric(text: String, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp
    )
    val decor = " ◆ $text ◆ "
    val decorPx = try { measurer.measure(decor, style).size.width.toFloat() } catch (_: Throwable) { 0f }
    // 滚动段（超长时用）：段间紧凑，measure 加 6% 余量
    val segPx = decorPx * 1.06f
    val infinite = rememberInfiniteTransition(label = "marquee")
    val durationMs = (segPx / 45f * 1000f).coerceIn(5000f, 22000f).toInt()
    val offsetX by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -segPx,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing)),
        label = "marqueeX"
    )
    BoxWithConstraints(
        modifier.fillMaxWidth().height(30.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFF04080A))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        val vpPx = with(density) { maxWidth.toPx() }
        val fits = decorPx > 0f && decorPx <= vpPx * 0.98f
        if (fits) {
            // [V9.92] 歌词能完整放下：静态居中完整显示，一眼看全不再裁切
            Text(decor, style = style, maxLines = 1, softWrap = false)
        } else {
            // 超长歌词才滚动：生成足够段铺满视口，无缝循环
            val copies = if (segPx <= 0f) 4 else (kotlin.math.ceil(vpPx / segPx).toInt() + 3).coerceAtLeast(4)
            Row(
                Modifier.fillMaxWidth().graphicsLayer { translationX = offsetX },
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(copies) { Text(decor, style = style, maxLines = 1, softWrap = false) }
            }
            // 左右窄渐隐（仅滚动时），像 LED 屏边缘暗角
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF04080A), Color.Transparent)),
                    size = Size(10f, size.height))
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF04080A))),
                    topLeft = Offset(size.width - 10f, 0f), size = Size(10f, size.height))
            }
        }
    }
}

/** [V9.77] 嵌在封面上的小卷轴窗：深色磁带卷 + 中心齿轮，直径小、无外溢装饰。 */
@Composable
private fun ReelWindowDark(angle: Float, active: Boolean, reelDp: androidx.compose.ui.unit.Dp = 56.dp) {
    Canvas(Modifier.size(reelDp)) {
        val cx = size.width / 2; val cy = size.height / 2
        val r = size.minDimension * 0.47f
        // 窗口金属压边
        drawCircle(Color(0xAA08090A), radius = r * 1.14f, center = Offset(cx, cy))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF7E858A), Color(0xFF3A4044), Color(0xFF14181A))),
            radius = r * 1.08f, center = Offset(cx, cy), style = Stroke(width = 3f))
        // 窗内磁带卷
        drawCircle(Brush.radialGradient(listOf(Color(0xFF513A24), Color(0xFF2A1D12), Color(0xFF120C08)), radius = r),
            radius = r, center = Offset(cx, cy))
        for (k in 0 until 6) {
            drawCircle(Color(0x8A6B48).copy(alpha = 0.14f), radius = r * (0.45f + k*0.09f),
                center = Offset(cx, cy), style = Stroke(1f))
        }
        // 中心齿轮（随转动）
        rotate(angle) {
            val hub = r * 0.44f
            for (k in 0 until 6) {
                val a = (k * 60 * PI / 180).toFloat()
                drawCircle(Color(0xFFD8D4C4),
                    radius = hub * 0.32f,
                    center = Offset(cx + cos(a) * hub * 0.70f, cy + sin(a) * hub * 0.70f))
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE6E2D2), Color(0xFF9E9988)), radius = hub),
                radius = hub * 0.8f, center = Offset(cx, cy))
            for (k in 0 until 3) {
                val a = (k * 120 * PI / 180).toFloat()
                drawCircle(Color(0xFF3A3228), radius = hub * 0.18f,
                    center = Offset(cx + cos(a) * hub * 0.45f, cy + sin(a) * hub * 0.45f))
            }
        }
        drawCircle(Color(0xFF1A1712), radius = r * 0.12f, center = Offset(cx, cy))
        if (active) drawCircle(Color(0x66E8C15A), radius = r * 1.08f, center = Offset(cx, cy), style = Stroke(1.5f))
    }
}

@Composable
private fun Screw() {
    Canvas(Modifier.size(12.dp)) {
        drawCircle(Color(0xAA777777), radius = size.minDimension * 0.42f, center = Offset(size.width/2, size.height/2))
        drawCircle(Color(0xFF2A2E30), radius = size.minDimension * 0.32f, center = Offset(size.width/2, size.height/2))
        drawLine(Color(0xAA999999), Offset(size.width*0.3f, size.height/2), Offset(size.width*0.7f, size.height/2), strokeWidth = 1.2f)
    }
}

/**
 * [V9.74] 真实卡带卷轴：窗口里是深褐色磁带一圈圈缠绕 + 中心米白齿轮盘（6 齿）。
 * 磁带卷随播放同向转动；齿轮盘的 6 个齿跟着转，中心轴孔固定。
 */
@Composable
private fun Reel(angle: Float, active: Boolean, accent: Color) {
    Canvas(Modifier.size(88.dp)) {
        val cx = size.width / 2; val cy = size.height / 2
        val r = size.minDimension * 0.47f
        // 窗口深底
        drawCircle(Color(0xFF050706), radius = r * 1.06f, center = Offset(cx, cy))
        // 磁带缠绕：深褐色同心圆纹理（越靠中心越亮，模拟卷绕层次）
        drawCircle(Brush.radialGradient(listOf(Color(0xFF4A3320), Color(0xFF2A1C11), Color(0xFF150E08)), radius = r),
            radius = r, center = Offset(cx, cy))
        for (k in 0 until 7) {
            val rr = r * (0.42f + k * 0.085f)
            drawCircle(Color(0x8A6B48).copy(alpha = 0.16f), radius = rr, center = Offset(cx, cy), style = Stroke(width = 1.2f))
        }
        // 磁带高光弧（顶光反射，随卷轴转）
        rotate(angle) {
            drawArc(Color(0xBFA07A).copy(alpha = 0.18f), -120f, 90f, useCenter = false,
                topLeft = Offset(cx - r*0.9f, cy - r*0.9f), size = Size(r*1.8f, r*1.8f), style = Stroke(width = 5f))
        }
        // —— 中心米白齿轮盘（6 齿，随卷轴转）——
        val hub = r * 0.40f
        rotate(angle) {
            // 6 个齿
            for (k in 0 until 6) {
                val a = (k * 60 * PI / 180).toFloat()
                val hx = cx + cos(a) * hub * 0.72f
                val hy = cy + sin(a) * hub * 0.72f
                drawCircle(Color(0xFFDCD8C8), radius = hub * 0.30f, center = Offset(hx, hy))
                drawCircle(Color(0xFF8C8778), radius = hub * 0.30f, center = Offset(hx, hy), style = Stroke(width = 1f))
            }
            // 齿轮盘主体
            drawCircle(Brush.radialGradient(listOf(Color(0xFFECE8D8), Color(0xFFB8B3A2), Color(0xFF8E8979)), radius = hub),
                radius = hub * 0.82f, center = Offset(cx, cy))
            // 三个辐条孔
            for (k in 0 until 3) {
                val a = (k * 120 * PI / 180).toFloat()
                val hx = cx + cos(a) * hub * 0.45f
                val hy = cy + sin(a) * hub * 0.45f
                drawCircle(Color(0xFF3A3228), radius = hub * 0.17f, center = Offset(hx, hy))
            }
        }
        // 中心轴孔（固定不转）
        drawCircle(Color(0xFF1A1712), radius = hub * 0.26f, center = Offset(cx, cy))
        drawCircle(Color(0xFFC9C4B4), radius = hub * 0.26f, center = Offset(cx, cy), style = Stroke(width = 1.5f))
        // 播放时齿轮盘边缘泛光
        if (active) drawCircle(accent.copy(alpha = 0.5f), radius = r * 0.97f, center = Offset(cx, cy), style = Stroke(width = 1.5f))
    }
}

/** [V9.66] 90 年代录音机机械琴键：⏮ ⏸ ⏭ 三颗长方形键并排，带键槽 + 斜面 + 按下位移。 */
@Composable
private fun RetroTransportRow(playing: Boolean, accent: Color, onPrev: () -> Unit, onPlay: () -> Unit, onPause: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 键槽底板（按键嵌在凹槽里，像真录音机）
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0C0F11), Color(0xFF1A1F22))))
                .border(1.dp, Color(0xFF3A4246), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ⏮ 快退/上一首
            RetroMechanicalKey("◀◀", "上一首", accent, active = false, onPrev)
            // [V9.69] 播放键/暂停键独立：播放键正在播时高亮，暂停键暂停时高亮
            RetroMechanicalKey("▶", "播放", accent, active = playing, onPlay)
            RetroMechanicalKey("❚❚", "暂停", accent, active = !playing, onPause)
            RetroMechanicalKey("▶▶", "下一首", accent, active = false, onNext)
        }
        Text("◀ REW    PLAY    PAUSE    FF ▶", color = TapeTextDim, fontSize = 8.sp, letterSpacing = 1.sp)
    }
}

/** 单颗机械琴键：长方形、上亮下暗斜面、按下时下沉、键面刻符号。 */
@Composable
private fun RetroMechanicalKey(glyph: String, desc: String, accent: Color, active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val down = pressed || active
    Box(
        Modifier
            .size(width = 54.dp, height = 44.dp)
            .offset(y = if (down) 2.dp else 0.dp)
            .clip(RoundedCornerShape(6.dp))
            // 键体：按下时整体变暗，未按时顶部亮
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (down) Color(0xFF454C50) else Color(0xFF767E82),
                        if (down) Color(0xFF2B3033) else Color(0xFF4A5155),
                        Color(0xFF1E2326)
                    )
                )
            )
            .border(1.dp, Color(0xFF8B9498), RoundedCornerShape(6.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // 键面顶部高光条（立体斜面）
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .align(Alignment.TopCenter)
                .background(if (down) Color(0x22555555) else Color(0x66FFFFFF))
        )
        Text(
            glyph,
            color = if (active) accent else Color(0xFFD8DEDA),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * [V9.90] 复古 LED 电平灯（替代 VU 表）：快起慢落包络跟鼓点 + 峰值保持。
 * level=包络电平（快起慢落），peakHold=峰值保持电平（红灯短暂挂住）。
 * 线性幅度 → dBFS → 14 颗灯（前 10 绿、中 3 黄、末 1 红）。
 */
@Composable
private fun LedLevelMeter(label: String, level: Float, peakHold: Float, accent: Color, modifier: Modifier = Modifier) {
    fun toLit(v: Float): Int {
        val db = if (v > 0.0001f) 20f * kotlin.math.log10(v) else -60f
        val norm = ((db + 60f) / 60f).coerceIn(0f, 1f)
        return (norm * 14f).toInt().coerceIn(0, 14)
    }
    val litCount = toLit(level)
    val peakLit = toLit(peakHold)          // 峰值保持：比当前灯高的那几颗以"余晖"状态亮着
    val db = if (level > 0.0001f) 20f * kotlin.math.log10(level) else -60f
    val isPeak = litCount >= 13

    Column(modifier.clip(RoundedCornerShape(12.dp)).background(TapePanelBg)
        .border(1.dp, TapePanelBorder, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(16.dp))
            // 14 颗 LED
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0 until 14) {
                    val on = i < litCount
                    val hold = !on && i < peakLit   // 峰值余晖：鼓点回落后灯慢慢熄灭
                    val ledColor = when {
                        i >= 13 -> Color(0xFFE0483A)   // 红（削波）
                        i >= 10 -> Color(0xFFE8B23D)   // 黄
                        else -> Color(0xFF54C98A)      // 绿
                    }
                    Box(
                        Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (on) ledColor else if (hold) ledColor.copy(alpha = 0.42f) else ledColor.copy(alpha = 0.13f))
                            .border(1.dp, if (on) ledColor.copy(alpha = 0.9f) else Color(0x33FFFFFF), RoundedCornerShape(2.dp))
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (level > 0.0001f) "${db.toInt()}dB" else "-∞",
                color = if (isPeak) TapeRed else TapeTextDim, fontSize = 10.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                modifier = Modifier.width(42.dp), textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun TapeTypeCard(type: TapeDeckManager.TapeType, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = when (type) {
        TapeDeckManager.TapeType.FERRIC -> TapeRed
        TapeDeckManager.TapeType.CHROME -> TapeTeal
        TapeDeckManager.TapeType.METAL -> TapeAmber
    }
    Column(modifier.clip(RoundedCornerShape(14.dp))
        .background(if (selected) accent.copy(alpha = 0.14f) else TapePanelBg)
        .border(1.dp, if (selected) accent else TapePanelBorder, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick).padding(12.dp)) {
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Spacer(Modifier.height(10.dp))
        Text(stringResource(type.labelRes), color = TapeText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(type.sub, color = TapeTextDim, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun TapeSlider(label: String, value: Float, min: Float, max: Float, display: String, color: Color, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = TapeText, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(display, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = TapePanelBorder))
    }
}
