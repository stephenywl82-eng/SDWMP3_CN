package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.dsp.DeviceDspAdvice
import com.sdw.music.player.core.audio.dsp.DspSnapshot
import com.sdw.music.player.core.audio.dsp.MsebParams
import com.sdw.music.player.core.audio.dsp.MsebPreset
import com.sdw.music.player.core.audio.engine.BtCodecTracker
import com.sdw.music.player.core.audio.dsp.MsebCalculator
import com.sdw.music.player.ui.theme.SDWShapes
import com.sdw.music.player.core.audio.dsp.MsebDeviceAdapt
import com.sdw.music.player.core.audio.dsp.MsebPresets
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.engine.OboeDirectPlayer

import android.util.Log
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Tune
import com.sdw.music.player.R
import com.sdw.music.player.ui.components.ExpressiveSwitch
import com.sdw.music.player.ui.components.SDWDivider
import com.sdw.music.player.ui.components.SDWTopBar
import com.sdw.music.player.ui.components.SDWAlertDialog
import com.sdw.music.player.ui.components.glassSurface
import kotlinx.coroutines.delay
import java.util.Timer
import java.util.TimerTask

/**
 * 【真·双耳环绕】声场拖动手柄：水平拖动 = 方位旋转(±180°)，垂直拖动 = 俯仰(±90°)。
 * 拖动时把归一化坐标换算成 yaw/pitch 回调出去，native 据此旋转整圈虚拟音箱。
 */
/**
 * 【V8.172】DTS 链路状态条。
 *
 * 环绕效果好不好，一半不取决于算法，而取决于链路还剩多少带宽：
 * SBC 把高频砍到 ~16kHz 还带噪底，环绕线索（扩散、空气、耳廓共振）全无着落；
 * AAC 稍好；LDAC / LHDC / aptX Adaptive 才接近透明。native 侧会按 codec 收敛高频
 * 反射量，这里再用三格带宽指示把瓶颈摆出来 —— 用户一眼能看出"效果一般"是不是
 * 被蓝牙自己卡住了，而不是参数没调对。
 */
@Composable
internal fun DtsLinkRow(bluetooth: Boolean, codec: String, modifier: Modifier = Modifier) {
    val raw = codec.trim()
    val name = when {
        !bluetooth -> stringResource(R.string.mseb_dts_link_wired)
        raw.isEmpty() || raw == "—" -> stringResource(R.string.mseb_dts_link_bt)
        else -> raw
    }
    // 三格 = 高频线索还剩多少：SBC 1 格、AAC 2 格、高码率 3 格、有线 3 格。
    val bars = when {
        !bluetooth -> 3
        raw.contains("LDAC", true) || raw.contains("LHDC", true) -> 3
        raw.contains("aptX", true) -> 3
        raw.contains("AAC", true) -> 2
        raw.contains("SBC", true) -> 1
        // 【V8.174】读不到编码（多半是缺权限）时不假装有数，按"未知"算中间档
        else -> 2
    }
    // 少一格就把瓶颈写在脸上：环绕的高频线索就是被链路砍掉的，不是参数没调对。
    val hint = when (bars) {
        3 -> null
        else -> stringResource(R.string.mseb_dts_link_hint)
    }
    val tone = when (bars) {
        3 -> MaterialTheme.colorScheme.primary
        2 -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.error
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = tone,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                Box(
                    modifier = Modifier
                        .size(width = 14.dp, height = 6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (i < bars) tone else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f))
                )
            }
        }
    }
    if (hint != null) {
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

// ── 通用 DSP 模块卡（开关 + 可选参数区）──
//
// 【M3 Expressive · Phase 5】与设置页同一套「父子 + 有颜色」：
//   父 = 模块卡本体（开 → 该模块的容器色实心块，关 → 中性 surfaceContainerHigh）
//   子 = 内嵌的参数小卡（滑块各占一块，色调取自父模块，层级靠圆角与明度区分）

internal enum class MsebTone { Primary, Secondary, Tertiary, Error }

/** 子层（滑块小卡）通过它拿到所属模块的色调，无需每个调用点显式传参。 */
private val LocalMsebTone = staticCompositionLocalOf { MsebTone.Primary }

@Composable
private fun msebContainerColor(tone: MsebTone): Color = when (tone) {
    MsebTone.Primary -> MaterialTheme.colorScheme.primaryContainer
    MsebTone.Secondary -> MaterialTheme.colorScheme.secondaryContainer
    MsebTone.Tertiary -> MaterialTheme.colorScheme.tertiaryContainer
    MsebTone.Error -> MaterialTheme.colorScheme.errorContainer
}

@Composable
private fun msebOnColor(tone: MsebTone): Color = when (tone) {
    MsebTone.Primary -> MaterialTheme.colorScheme.onPrimaryContainer
    MsebTone.Secondary -> MaterialTheme.colorScheme.onSecondaryContainer
    MsebTone.Tertiary -> MaterialTheme.colorScheme.onTertiaryContainer
    MsebTone.Error -> MaterialTheme.colorScheme.onErrorContainer
}

// [P1 · M3 Expressive] 滑块子卡改走 glassSurface 后，原先为它算实色底的
// msebSubCardColor()/blendMseb() 已无调用点，一并删掉，不留只写不读的死代码。

@Composable
internal fun DspModuleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
    dimmed: Boolean = false,
    dimmedNote: String? = null,
    /** 【Phase 5】模块配色：决定父卡实心色与子卡色调。 */
    tone: MsebTone = MsebTone.Primary,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val active = checked && !dimmed
    val container = if (active) msebContainerColor(tone) else MaterialTheme.colorScheme.surfaceContainerHigh
    val onContainer = if (active) msebOnColor(tone) else MaterialTheme.colorScheme.onSurface
    val subAlpha = if (active) 1f else 0.5f
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = container,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 【V8.171】dimmed（DAC 独占）只锁操作，不再把开关强改成「关」。
                // 以前写的是 checked && !dimmed，USB DAC 插着时哪怕 DTS 真的开着也显示关，
                // 看上去就是「状态没同步」。现在照实显示真实状态，靠 enabled 锁住，
                // 再靠下面那行红色说明解释为什么点不动。
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (active) onContainer else onContainer.copy(alpha = 0.85f)
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = onContainer.copy(alpha = 0.75f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                ExpressiveSwitch(
                    checked = checked,
                    enabled = !dimmed,
                    onCheckedChange = onCheckedChange
                )
            }
            if (dimmed && dimmedNote != null) {
                Text(
                    dimmedNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            // 子层：参数区整体是"嵌在父卡里"的一块，关闭的模块降透明度但仍可见可操作
            CompositionLocalProvider(LocalMsebTone provides tone) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(subAlpha)
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

// ── 写盘防抖：Slider 拖动时合并成一次落盘 ──

internal class DebouncedWriter(private val delayMs: Long) {
    private val timer = Timer(true)
    private var task: TimerTask? = null

    fun post(block: () -> Unit) {
        task?.cancel()
        task = object : TimerTask() {
            override fun run() {
                try { block() } catch (_: Throwable) {}
            }
        }
        timer.schedule(task, delayMs)
    }

    fun cancel() {
        task?.cancel()
        task = null
    }
}

// ── FFT Bars ──

// 【V8.3】开发者调试视图：实时显示 10 段实际增益值（MSEB 映射表输出）。
// 展示每个主观滑块如何被映射到 10 个频点，直观看到映射表在跑。
@Composable
internal fun MsebBandGainsDebug(gains: FloatArray) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(shape = SDWShapes.Row, fillBoost = 0f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.mseb_band_gains),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            // 增益条：以 0 dB 为中心，正增益向上、负增益向下（-6..+6 dB）
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (i in gains.indices) {
                    val g = gains[i].coerceIn(-6f, 6f)
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 【V8.170-BUGFIX】上/下半区对称：正增益从基线向上长，负增益向下长。
                        // 原实现 3 个 Box 挤在 Center 排列里，柱子全在基线下方。
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (g >= 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.6f)
                                        .height((kotlin.math.abs(g) / 6f * 24f).dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                        // 0 dB 基线
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (g < 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.6f)
                                        .height((kotlin.math.abs(g) / 6f * 24f).dp)
                                        .background(
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                            RoundedCornerShape(2.dp)
                                        )
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            // 频点标签 + 增益数值
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                gains.forEachIndexed { i, g ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            freqLabel(MsebCalculator.BAND_FREQS[i]),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            String.format("%+.1f", g),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (g >= 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

private fun freqLabel(hz: Float): String = when {
    hz >= 1000f -> String.format("%.1fk", hz / 1000f)
    else -> String.format("%.0f", hz)
}

@Composable
internal fun MsebFftBars(levels: FloatArray) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(shape = SDWShapes.Row, fillBoost = 0f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.mseb_realtime_spectrum),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            // FFT bars — fixed-height container, bars animate; labels stay still
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                for (i in levels.indices) {
                    val level = levels[i].coerceIn(0f, 1f)
                    val animatedLevel by animateFloatAsState(
                        targetValue = level.coerceIn(0.04f, 1f),
                        animationSpec = tween(120),
                        label = "fft_$i"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(animatedLevel)
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(
                                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    )
                                )
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            // Static frequency labels — 本地化，零 recomposition
            val labels = listOf("60", "120", "250", "500", "2k", "6k", "12k", "20k")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                labels.forEach { lb ->
                    Text(
                        stringResource(R.string.mseb_spectrum_hz, lb),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

// ── Slider ──

@Composable
internal fun MsebSlider(
    label: String,
    leftLabel: String,
    rightLabel: String,
    description: String,
    value: Float,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit
) {
    MsebSlider(label, leftLabel, rightLabel, description, value, -10f..10f, 1, enabled, onValueChange)
}

@Composable
internal fun MsebSlider(
    label: String,
    leftLabel: String,
    rightLabel: String,
    description: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    decimals: Int,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit
) {
    // 【Phase 5】每个滑块自成一个子卡（父模块色调的弱化版），不再是一堆浮在卡上的裸滑块。
    // [P1 · M3 Expressive] 子卡原来是「实色 background + 手写 18dp 圆角」，跟同页其它卡片
    // （DspModuleCard / 预设行走的 glassSurface）是两套语言：别的卡是玻璃，滑块是死板色块。
    // 改成全站唯一的 glassSurface：
    //   · 圆角 18dp 这一「第五种圆角」收敛到 SDWShapes.Row(20)；
    //   · accentEdge=true 让顶边高光取模块色调，子卡一眼看得出属于哪个模块；
    //   · 轨道未激活段也带上模块色调，整条滑块跟子卡同色系。
    val toneColor = msebOnColor(LocalMsebTone.current)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(shape = SDWShapes.Row, accent = toneColor, accentEdge = true)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                String.format("%+.${decimals}f", value),
                style = MaterialTheme.typography.labelLarge,
                color = if (value == 0f) MaterialTheme.colorScheme.onSurfaceVariant else toneColor
            )
        }
        Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                activeTrackColor = toneColor,
                inactiveTrackColor = toneColor.copy(alpha = 0.22f),
                thumbColor = toneColor
            )
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── DSP ──

internal fun applyMseb(
    context: Context,
    params: MsebParams,
    // 【V8.172】DTS 高级参数。默认取"标准档"，保证别处（预设/建议）调用时行为不变。
    dtsEx: MsebCalculator.DtsStageEx = MsebCalculator.DtsStageEx()
) {
    val svc = MusicService.instance ?: return
    svc.applyMsebEq(
        MsebCalculator.calculateGains(params),
        MsebCalculator.BAND_FREQS,
        MsebCalculator.BAND_QS
    )
    // 【V8.3】M/S 声场（跨声道矩阵）独立应用 — V8.19 受 DTS 快捷开关门控：
    // 播放页 DTS 开关关闭时，这里不应用声场（避免开 MSEB 总开关强开环绕）
    if (MsebCalculator.isDtsEnabled(context)) {
        svc.applyMsStage(params.soundstage, params.imaging, dtsEx.surround, dtsEx.height)
    } else {
        svc.resetMsStage()
    }
    // 【V8.3】瞬态整形（时域，impulseResponse 维度映射，-1..+1）
    svc.applyTransient(params.impulseResponse / 10f)
}
