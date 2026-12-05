package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.analysis.AnalysisProgress
import com.sdw.music.player.core.audio.analysis.BpmKeyCache
import com.sdw.music.player.core.data.SongRepository
import com.sdw.music.player.core.util.CrashHandler
import com.sdw.music.player.ui.theme.ThemeManager
import com.sdw.music.player.core.audio.analysis.BpmScanner
import com.sdw.music.player.core.audio.dsp.LoudnessNormalizer
import com.sdw.music.player.core.audio.dsp.MasterSyncShadow
import com.sdw.music.player.core.audio.dsp.MsebCalculator
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.engine.OboeDirectPlayer
import com.sdw.music.player.core.audio.engine.UsbDacManager
import com.sdw.music.player.core.audio.engine.DacProfile
import com.sdw.music.player.core.audio.engine.NeriUsbReport
import com.sdw.music.player.core.audio.engine.UsbExclusivePrefs
import com.sdw.music.player.core.audio.engine.UsbExclusivePreferences
import com.sdw.music.player.core.audio.engine.UsbExclusiveSampleRateMode
import com.sdw.music.player.core.audio.engine.UsbExclusiveBitDepthMode
import com.sdw.music.player.core.audio.engine.UsbExclusiveBufferProfile
import com.sdw.music.player.core.audio.engine.UsbExclusiveUnsupportedFormatPolicy
import com.sdw.music.player.core.audio.engine.USB_EX_DEFAULT_BIT_PERFECT
import com.sdw.music.player.core.audio.engine.USB_EX_DEFAULT_SAMPLE_RATE_COMPATIBILITY
import com.sdw.music.player.core.audio.engine.USB_EX_DEFAULT_BIT_DEPTH_COMPATIBILITY
import com.sdw.music.player.core.audio.engine.USB_EX_DEFAULT_CHANNEL_COMPATIBILITY
import com.sdw.music.player.core.audio.engine.USB_EX_MIN_FOREGROUND_BUFFER_MS
import com.sdw.music.player.core.audio.engine.USB_EX_MAX_FOREGROUND_BUFFER_MS
import com.sdw.music.player.core.audio.engine.USB_EX_MIN_BACKGROUND_BUFFER_MS
import com.sdw.music.player.core.audio.engine.USB_EX_MAX_BACKGROUND_BUFFER_MS
import com.sdw.music.player.core.audio.engine.USB_EX_MIN_VOLUME_RISK_THRESHOLD_DBFS
import com.sdw.music.player.core.audio.engine.USB_EX_MAX_VOLUME_RISK_THRESHOLD_DBFS
import com.sdw.music.player.core.audio.engine.USB_EX_DEFAULT_RESPOND_TO_ATTACH
import com.sdw.music.player.core.audio.engine.normalizeUsbExclusiveForegroundBufferMs
import com.sdw.music.player.core.audio.engine.normalizeUsbExclusiveBackgroundBufferMs
import com.sdw.music.player.core.audio.engine.normalizeUsbExclusiveVolumeRiskThresholdDbfs
import com.sdw.music.player.core.util.floatValue

import androidx.activity.compose.rememberLauncherForActivityResult
import com.sdw.music.player.ui.components.ExpressiveSwitch
import com.sdw.music.player.ui.components.SDWDivider
import com.sdw.music.player.ui.components.SDWTopBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sdw.music.player.ui.theme.SDWShapes
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.sdw.music.player.core.backup.SettingsBackup
import com.sdw.music.player.R
import com.sdw.music.player.core.config.AppLanguageManager
import com.sdw.music.player.ui.theme.WallpaperManager
// 【V8.219】SfxPackManager import 已随"DJ 音效插件"区块移除
import com.sdw.music.player.ui.theme.*
import com.sdw.music.player.ui.components.glassSurface
import com.sdw.music.player.ui.components.springPress
import com.sdw.music.player.ui.components.ExpressiveWavyProgress
import com.sdw.music.player.ui.components.SDWAlertDialog
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.sdw.music.player.BuildConfig

// [M3E] 诊断/状态色统一为一组常量：material3 1.4.0 无 success/warning 角色，故自管，
// 避免散落的魔法数字。绿=正常/激活，橙=警告/强制，红=错误/崩溃。
@Composable
internal fun SettingsSectionTitle(
    title: String,
    collapsible: Boolean = false,
    expanded: Boolean = true,
    itemCount: Int = 0,
    onToggle: (() -> Unit)? = null
) {
    // [V8.115] 分组头统一到主界面语言（V8.83/V8.115）：accent 3dp 竖条 + accent 文字，
    // 与专辑/歌手列表的分组头、队列当前曲标识同源。
    // 【V8.311】加折叠能力：设置项已 17 个分区 / 60+ 条目，全展开是一堵墙。
    // 长分区（条目多）默认折叠并显示条目数，点标题即展开/收起。
    val rot by animateFloatAsState(if (expanded) 0f else -90f, label = "sectionArrow")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(start = 16.dp, top = 22.dp, bottom = 8.dp)
            .then(if (collapsible && onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(MaterialTheme.colorScheme.primary, SDWShapes.Badge)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (itemCount > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                itemCount.toString(),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                style = MaterialTheme.typography.labelSmall
            )
        }
        if (collapsible && onToggle != null) {
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (expanded) stringResource(R.string.settings_collapse) else stringResource(R.string.settings_expand),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp).rotate(rot)
            )
        }
    }
}

/**
 * 【V8.311】卡内二级分组标题。用于一张卡里塞了多组不同语义条目的情况
 * （典型是「DJ 效果」那张卡：效果总线 / 频段/变速/模板 / 分轨 混在一起），
 * 给每组一个视觉锚点，避免用户在一张长卡里迷失。
 */
@Composable
internal fun SettingsGroupLabel(text: String) {
    // 【M3 Expressive · Phase 5】卡内二级分组也带上板块色（读不到就退回中性灰）。
    val tone = LocalSectionTone.current
    val onTone = sectionOnContainer(tone)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 12.dp)
                .background(onTone.copy(alpha = 0.75f), RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = onTone.copy(alpha = 0.92f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 【M3 Expressive · Phase 5】全站板块「有颜色 + 有父子」体系
//
// 之前只有「引擎 DSP」一块是 Hero 主卡 + 内嵌子卡，其余板块还是
// 「灰标题 + 一块近乎透明的玻璃卡 + 素行」，颜色全无、层级全平。
// 这里把 DSP 那套推广到全站：
//   父 —— 板块头：实心容器色（primary / secondary / tertiary 轮换，全部来自动态取色）
//   子 —— 板块卡：父色调弱化版实心块（仍是看得见的实心色，不是薄纱）
//   孙 —— 卡内条目：小色块，开关打开时加深一档（与 DSP 子卡同一套语言）
// ─────────────────────────────────────────────────────────────────────────────

internal enum class SectionTone { Primary, Secondary, Tertiary }

/** 子层通过它拿到所属板块的色调，无需每个调用点显式传参。 */
private val LocalSectionTone = staticCompositionLocalOf { SectionTone.Primary }

/**
 * 【V9.23 设置页去杂乱】全站板块色系统一为 primary 一套。
 *
 * 之前 21 个板块头按 Primary→Secondary→Tertiary 机械轮换，一页里棕/黄绿/青三种容器色
 * 来回撞（真机截图确认：相邻两块就是棕和黄绿），是"设置页杂乱"的第一元凶。
 * M3 Expressive 设置页的正解是克制用色：所有板块头同一主色，层级靠图标 + 标题 + 留白
 * 建立，而不是靠换色。这里保留 tone 参数只是为了将来局部强调，当前一律返回 primary。
 */
@Composable
private fun sectionContainerColor(tone: SectionTone): Color =
    MaterialTheme.colorScheme.primaryContainer

@Composable
private fun sectionOnContainer(tone: SectionTone): Color =
    MaterialTheme.colorScheme.onPrimaryContainer

/** 两个颜色按比例混合（用来做"父色调的弱化版"，避免整页三原色对撞）。 */
private fun blendColor(from: Color, to: Color, t: Float): Color = Color(
    red = from.red + (to.red - from.red) * t,
    green = from.green + (to.green - from.green) * t,
    blue = from.blue + (to.blue - from.blue) * t,
    alpha = from.alpha + (to.alpha - from.alpha) * t
)

/** 父：板块主头 —— 实心容器色 + 色调徽标里的图标 + 加粗标题。 */
@Composable
internal fun ExpressiveGroupHeader(
    title: String,
    icon: ImageVector,
    tone: SectionTone = SectionTone.Primary,
    subtitle: String? = null
) {
    val container = sectionContainerColor(tone)
    val onContainer = sectionOnContainer(tone)
    Surface(
        // 父：上圆下方——像一块"盖"压在下面几张子卡上，父子关系靠形状就能读出来
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 10.dp, bottomEnd = 10.dp),
        color = container,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 图标坐在同色系更深一点的"徽标"里，避免图标直接压在容器色上糊成一团
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = onContainer.copy(alpha = 0.14f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = onContainer, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = onContainer,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        color = onContainer.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * 孙：卡内条目的小色块底色。
 * 开关打开 → 板块色占比提高（"激活"更浓）；关闭 → 只留一点点色调，退到背景里。
 */
@Composable
private fun subRowColor(active: Boolean): Color {
    val tone = LocalSectionTone.current
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    return blendColor(base, sectionContainerColor(tone), if (active) 0.34f else 0.13f)
}

/** 子：条目外壳形状（卡内条目统一这个圆角，和 DSP 子卡同形）。 */
private val SubRowShape = RoundedCornerShape(18.dp)

/**
 * V8.164 分组玻璃卡：一组相关条目共用一块玻璃面，组内用发丝线分隔。
 * 之前每个条目各自一小块玻璃 + 一堆 Spacer/Divider，滚动时看起来是"碎片列表"。
 */
@Composable
internal fun SettingsCard(
    /** 【Phase 5】所属板块色调：卡面取该色调的弱化版，卡内条目再往下一档。 */
    tone: SectionTone = SectionTone.Primary,
    content: @Composable ColumnScope.() -> Unit
) {
    // [M3 Expressive · Phase 2] 拉开 Surface 色阶：卡片必须是**看得见的实心色块**
    // （surfaceContainer），而不是一层几乎透明的薄纱。旧实现只有 glassSurface 的
    // 0.30/0.15 scrim，卡片和页面底色糊成一片——正是"素雅过头的伪高级"的根源。
    // 实心色块打底 + 玻璃光泽盖面：既分得清层次，又保留质感。
    // [Phase 5] 底色从"中性灰"改成"板块主色的弱化版"——整页每个板块都有自己的颜色身份，
    // 同时明度仍压在父头之下，父子关系靠明度差而不是靠分隔线表达。
    val wallpaper = WallpaperManager.hasWallpaper()
    // 【V9.23 去杂乱】壁纸下卡片从 0.52 提到 0.92：真机截图确认 0.52 时背后的封面/M 标志
    // 大面积透出，文字底脏、像没擦干净的玻璃。0.92 只留一丝壁纸气息，文字清晰、层级干净。
    val cardTone = blendColor(
        MaterialTheme.colorScheme.surfaceContainer,
        sectionContainerColor(tone),
        0.22f
    ).copy(alpha = if (wallpaper) 0.92f else 0.96f)
    CompositionLocalProvider(LocalSectionTone provides tone) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 子：比父头再往里缩一点（16 vs 12），圆角更小（20 vs 26）——
                // 视觉上就"嵌在父头下面"的一格，而不是和父头平起平坐的另一块板。
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .background(color = cardTone, shape = RoundedCornerShape(20.dp))
                .glassSurface(shape = RoundedCornerShape(20.dp), fillBoost = 0f)
                // 线条已被 Spacer 取代，组内分区靠留白撑开
                .padding(vertical = 10.dp),
            content = content
        )
    }
}

/** 卡片内的条目外壳：inCard=true 时只做内缩，外层卡片已经提供玻璃面。 */
@Composable
private fun Modifier.settingsShell(inCard: Boolean): Modifier =
    if (inCard) Modifier.fillMaxWidth().padding(horizontal = 8.dp)
    else Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 3.dp)
        .glassSurface(shape = SDWShapes.Row, fillBoost = 0f)

@Composable
internal fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    inCard: Boolean = false
) {
    // [V8.115] 设置项统一到主界面玻璃语言：可点击项走弹簧按压，与主界面列表行同形。
    // [Phase 5] 卡内条目不再是素行：套一层板块色调的小色块（导航项按未激活档着色）。
    val interaction = remember { MutableInteractionSource() }
    val rowBg = if (inCard) subRowColor(active = false) else Color.Unspecified
    Row(
        modifier = Modifier
            .settingsShell(inCard)
            .then(if (inCard) Modifier.background(rowBg, SubRowShape) else Modifier)
            .then(
                if (onClick != null)
                    Modifier.springPress(interaction, pressedScale = 0.975f)
                        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = if (inCard) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    inCard: Boolean = false,
    enabled: Boolean = true
) {
    val dim = if (enabled) 1f else 0.38f
    // [Phase 5] 开关行做成小色块：开 → 板块色浓一档（一眼看到"哪些是开着的"），
    // 关 → 只留一点色调。图标与标题同步上色，和 DSP 子卡同一套视觉语言。
    val rowBg = if (inCard) subRowColor(active = checked) else Color.Unspecified
    val rowTint = if (inCard && checked) sectionOnContainer(LocalSectionTone.current)
    else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .settingsShell(inCard)
            .then(if (inCard) Modifier.background(rowBg, SubRowShape) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (inCard) 10.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = rowTint.copy(alpha = dim), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = (if (inCard && checked) sectionOnContainer(LocalSectionTone.current)
                else MaterialTheme.colorScheme.onBackground).copy(alpha = dim),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (inCard && checked) FontWeight.SemiBold else FontWeight.Normal
            )
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = dim), style = MaterialTheme.typography.bodySmall)
        }
        ExpressiveSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            // [M3 Expressive · 配色统一] 开态轨道/对勾跟随板块色，与同页 Slider 的 activeTrack/thumb 一致
            trackOnColor = if (inCard) sectionOnContainer(LocalSectionTone.current)
            else MaterialTheme.colorScheme.primary,
            iconOnColor = if (inCard) sectionOnContainer(LocalSectionTone.current)
            else MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * 【V8.170】响度统一管理：落偏好 + 立刻按当前曲目重算增益并下发，
 * 这样在设置里拨开关/切档位当场就能听到效果，不用等下一首。
 */
internal fun pushNormalization(
    context: android.content.Context,
    songPath: String?,
    cfg: LoudnessNormalizer.Config
) {
    LoudnessNormalizer.save(context, cfg)
    val db = if (songPath.isNullOrBlank()) 0f else LoudnessNormalizer.gainFor(songPath, cfg)
    MusicService.instance?.applyNormalization(db)
}

/**
 * V8.164 「SharedPreferences 布尔值 → 开关」一行封装：读写 pref、副标题随状态切换、
 * 刷新界面、可选副作用回调。设置页里十几处重复代码收敛到这里。
 */
@Composable
internal fun SettingsPrefSwitch(
    refreshKey: Int,
    bump: () -> Unit,
    prefs: android.content.SharedPreferences,
    key: String,
    icon: ImageVector,
    title: String,
    subtitleOn: String,
    subtitleOff: String,
    /**
     * 固定在标题下方的说明行，不随开关状态切换。
     * 用于「开了会绕过某层保护」这类必须提前讲清的副作用 —— 只写进 _on/_off 两句里，
     * 用户永远看不到，当初「开了直通反而更响」就是因为副标题没说清限幅被旁路了。
     */
    note: String? = null,
    defaultValue: Boolean = false,
    enabled: Boolean = true,
    onChange: ((Boolean) -> Unit)? = null
) {
    var checked by remember(refreshKey) { mutableStateOf(prefs.getBoolean(key, defaultValue)) }
    Column {
        SettingsSwitchItem(
            icon = icon,
            title = title,
            subtitle = if (checked) subtitleOn else subtitleOff,
            checked = checked,
            inCard = true,
            enabled = enabled,
            onCheckedChange = { value ->
                checked = value
                prefs.edit().putBoolean(key, value).apply()
                onChange?.invoke(value)
                bump()
            }
        )
        if (note != null) {
            Text(
                note,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 54.dp, vertical = 4.dp)
            )
        }
    }
}

/**
 * [M3 Expressive · Phase 4] 创意 DSP 主控卡（Hero Container）。
 *
 * 「引擎 DSP」是整条创意处理链的总闸，和它下面的 6 个子开关不该平起平坐。这里把它做成
 * 一张超大外层卡片：总闸开 → primaryContainer 高亮 + 内层展开子卡片；总闸关 →
 * surfaceContainerHigh 中性色 + 子项折叠收起（机械舱门式展开）。
 */
@Composable
internal fun SettingsDspMasterCard(
    refreshKey: Int,
    bump: () -> Unit,
    prefs: android.content.SharedPreferences,
    key: String,
    icon: ImageVector,
    title: String,
    subtitleOn: String,
    subtitleOff: String,
    note: String? = null,
    defaultValue: Boolean = true,
    enabled: Boolean = true,
    onChange: ((Boolean) -> Unit)? = null,
    subItems: @Composable ColumnScope.() -> Unit
) {
    var checked by remember(refreshKey) { mutableStateOf(prefs.getBoolean(key, defaultValue)) }
    // 被原声直通锁住时整组禁用，子项一并收起
    val expanded = checked && enabled
    // [M3 Expressive · Hero 主开关] 激活时整卡用 primary 实色 + 白字（onPrimary），
    // 与全站「带色卡片 + 白字」的 Expressive 规范统一；未激活保持中性 surfaceContainerHigh。
    val containerColor = if (checked) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val onContainer = if (checked) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurface
    val contentAlpha = if (enabled) 1f else 0.38f

    Surface(
        shape = MotoExpressiveShapes.large,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon, null,
                    tint = onContainer.copy(alpha = contentAlpha),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        color = onContainer.copy(alpha = contentAlpha),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (checked) subtitleOn else subtitleOff,
                        color = onContainer.copy(alpha = 0.78f * contentAlpha),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.width(12.dp))
                ExpressiveSwitch(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = { value ->
                        checked = value
                        prefs.edit().putBoolean(key, value).apply()
                        onChange?.invoke(value)
                        bump()
                    }
                )
            }
            if (note != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    note,
                    color = onContainer.copy(alpha = 0.7f * contentAlpha),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subItems()
                }
            }
        }
    }
}

/**
 * [M3 Expressive · Phase 2] 创意 DSP 大卡片：每个开关独立成一张高反差表面卡。
 * 顶层卡片：激活 → primaryContainer（高对比强调色），未激活 → surfaceVariant（中性灰）。
 * [Phase 4] `nested = true` 时作为主控卡内部的子卡片：圆角收到 20.dp、留白 16.dp，
 * 底色下沉一档（未激活 surfaceContainerLowest / 激活 surfaceContainerHighest），
 * 做出「嵌进主控卡里」的凹陷层次，而不是和父卡抢色。
 */
@Composable
internal fun SettingsDspSwitchCard(
    refreshKey: Int,
    bump: () -> Unit,
    prefs: android.content.SharedPreferences,
    key: String,
    icon: ImageVector,
    title: String,
    subtitleOn: String,
    subtitleOff: String,
    note: String? = null,
    defaultValue: Boolean = false,
    enabled: Boolean = true,
    nested: Boolean = false,
    onChange: ((Boolean) -> Unit)? = null
) {
    var checked by remember(refreshKey) { mutableStateOf(prefs.getBoolean(key, defaultValue)) }
    val containerColor = when {
        !nested && checked -> MaterialTheme.colorScheme.primaryContainer
        !nested -> MaterialTheme.colorScheme.surfaceVariant
        // 嵌套子卡：父卡已经很亮，子卡下沉一档，靠明度差而不是色相差区分开关状态
        checked -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val onContainer = when {
        !nested && checked -> MaterialTheme.colorScheme.onPrimaryContainer
        !nested -> MaterialTheme.colorScheme.onSurfaceVariant
        checked -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val contentAlpha = if (enabled) 1f else 0.38f
    Surface(
        shape = if (nested) RoundedCornerShape(20.dp) else MotoExpressiveShapes.large,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            // 嵌套时父卡已提供左右留白，子卡只留纵向间距（并比顶层更紧：6 → 4）
            .padding(horizontal = if (nested) 0.dp else 12.dp, vertical = if (nested) 0.dp else 6.dp)
    ) {
        Column(modifier = Modifier.padding(if (nested) 16.dp else 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon, null,
                    tint = onContainer.copy(alpha = contentAlpha),
                    modifier = Modifier.size(if (nested) 24.dp else 28.dp)
                )
                Spacer(Modifier.width(if (nested) 14.dp else 16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        color = onContainer.copy(alpha = contentAlpha),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (nested) FontWeight.SemiBold else FontWeight.Medium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (checked) subtitleOn else subtitleOff,
                        color = onContainer.copy(alpha = 0.75f * contentAlpha),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.width(if (nested) 12.dp else 16.dp))
                ExpressiveSwitch(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = { value ->
                        checked = value
                        prefs.edit().putBoolean(key, value).apply()
                        onChange?.invoke(value)
                        bump()
                    }
                )
            }
            if (note != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    note,
                    color = onContainer.copy(alpha = 0.7f * contentAlpha),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/** V8.164 卡片内的选项组：标题 + 自动换行的 chip 组（窄屏不再挤成一行溢出）。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsOptionRow(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(Modifier.height(8.dp))
        SettingsChipFlow(options, selectedKey, onSelect)
    }
}

/**
 * [NeriPlayer 引擎] USB 独占输出画质卡：选项集与 NeriPlayer 的
 * UsbExclusiveQualityContent 一致（采样率/位深/缓冲/不支持格式策略 +
 * 比特完美 + 三项兼容 + 前后台缓冲 + 音量风险阈值 + 设备能力/运行状态）。
 */
@Composable
internal fun UsbExclusiveQualityCard(bump: () -> Unit) {
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(UsbExclusivePrefs.read(context)) }

    fun save(next: com.sdw.music.player.core.audio.engine.UsbExclusivePreferences) {
        prefs = next
        UsbExclusivePrefs.write(context, next)
        bump()
    }

    // ── 采样率策略 ──
    SettingsOptionRow(
        title = stringResource(R.string.settings_usb_ex_rate_policy),
        options = listOf(
            "follow_source" to stringResource(R.string.settings_usb_ex_rate_follow),
            "44100" to "44.1 kHz", "48000" to "48 kHz",
            "88200" to "88.2 kHz", "96000" to "96 kHz",
            "176400" to "176.4 kHz", "192000" to "192 kHz",
            "352800" to "352.8 kHz", "384000" to "384 kHz",
        ),
        selectedKey = prefs.sampleRateMode.storageValue,
        onSelect = { key ->
            save(prefs.copy(sampleRateMode = UsbExclusiveSampleRateMode.fromStorageValue(key)))
        }
    )
    SettingsNoteRow(stringResource(R.string.settings_usb_ex_rate_follow_desc))
    SDWDivider()

    // ── 位深策略 ──
    SettingsOptionRow(
        title = stringResource(R.string.settings_usb_ex_bits_policy),
        options = listOf(
            "auto" to stringResource(R.string.settings_usb_ex_bits_auto),
            "16" to "16 bit", "24" to "24 bit", "32" to "32 bit",
        ),
        selectedKey = prefs.bitDepthMode.storageValue,
        onSelect = { key ->
            save(prefs.copy(bitDepthMode = UsbExclusiveBitDepthMode.fromStorageValue(key)))
        }
    )
    SDWDivider()

    // ── 缓冲策略 ──
    SettingsOptionRow(
        title = stringResource(R.string.settings_usb_ex_buffer_policy),
        options = listOf(
            "low_latency" to stringResource(R.string.settings_usb_ex_buf_low_latency),
            "balanced" to stringResource(R.string.settings_usb_ex_buf_balanced),
            "stable" to stringResource(R.string.settings_usb_ex_buf_stable),
        ),
        selectedKey = prefs.bufferProfile.storageValue,
        onSelect = { key ->
            save(prefs.copy(bufferProfile = UsbExclusiveBufferProfile.fromStorageValue(key)))
        }
    )
    SDWDivider()

    // ── 不支持格式时策略 ──
    SettingsOptionRow(
        title = stringResource(R.string.settings_usb_ex_unsupported_policy),
        options = listOf(
            "closest_supported" to stringResource(R.string.settings_usb_ex_unsupported_closest),
            "system_fallback" to stringResource(R.string.settings_usb_ex_unsupported_fallback),
        ),
        selectedKey = prefs.unsupportedFormatPolicy.storageValue,
        onSelect = { key ->
            save(prefs.copy(unsupportedFormatPolicy = UsbExclusiveUnsupportedFormatPolicy.fromStorageValue(key)))
        }
    )
    SDWDivider()

    // ── 比特完美 ──
    SettingsPrefSwitch(
        refreshKey = 0, bump = bump, prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE),
        key = UsbExclusivePrefs.KEY_BIT_PERFECT,
        defaultValue = USB_EX_DEFAULT_BIT_PERFECT, icon = Icons.Default.HighQuality,
        title = stringResource(R.string.settings_usb_ex_bit_perfect),
        subtitleOn = stringResource(R.string.settings_usb_ex_bit_perfect_on),
        subtitleOff = stringResource(R.string.settings_usb_ex_bit_perfect_off),
        onChange = { enabled ->
            save(prefs.copy(bitPerfect = enabled))
            UsbDacManager.neriSession.setBitPerfect(enabled)
        }
    )
    SDWDivider()

    // ── 三项兼容开关 ──
    SettingsPrefSwitch(
        refreshKey = 0, bump = bump, prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE),
        key = UsbExclusivePrefs.KEY_RATE_COMPAT,
        defaultValue = USB_EX_DEFAULT_SAMPLE_RATE_COMPATIBILITY, icon = Icons.Default.Sync,
        title = stringResource(R.string.settings_usb_ex_rate_compat),
        subtitleOn = stringResource(R.string.settings_usb_ex_rate_compat_on),
        subtitleOff = stringResource(R.string.settings_usb_ex_rate_compat_off),
        onChange = { enabled -> save(prefs.copy(sampleRateCompatibilityEnabled = enabled)) }
    )
    SDWDivider()
    SettingsPrefSwitch(
        refreshKey = 0, bump = bump, prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE),
        key = UsbExclusivePrefs.KEY_BITS_COMPAT,
        defaultValue = USB_EX_DEFAULT_BIT_DEPTH_COMPATIBILITY, icon = Icons.Default.GraphicEq,
        title = stringResource(R.string.settings_usb_ex_bits_compat),
        subtitleOn = stringResource(R.string.settings_usb_ex_bits_compat_on),
        subtitleOff = stringResource(R.string.settings_usb_ex_bits_compat_off),
        onChange = { enabled -> save(prefs.copy(bitDepthCompatibilityEnabled = enabled)) }
    )
    SDWDivider()
    SettingsPrefSwitch(
        refreshKey = 0, bump = bump, prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE),
        key = UsbExclusivePrefs.KEY_CH_COMPAT,
        defaultValue = USB_EX_DEFAULT_CHANNEL_COMPATIBILITY, icon = Icons.Default.SurroundSound,
        title = stringResource(R.string.settings_usb_ex_ch_compat),
        subtitleOn = stringResource(R.string.settings_usb_ex_ch_compat_on),
        subtitleOff = stringResource(R.string.settings_usb_ex_ch_compat_off),
        onChange = { enabled -> save(prefs.copy(channelCompatibilityEnabled = enabled)) }
    )
    SDWDivider()

    // ── 前台缓冲 ──
    var fgBuf by remember { mutableFloatStateOf(prefs.foregroundBufferMs.toFloat()) }
    SettingsSliderRow(
        title = stringResource(R.string.settings_usb_ex_fg_buffer),
        value = fgBuf,
        valueRange = USB_EX_MIN_FOREGROUND_BUFFER_MS.toFloat()..USB_EX_MAX_FOREGROUND_BUFFER_MS.toFloat(),
        valueText = stringResource(R.string.settings_usb_ex_ms, normalizeUsbExclusiveForegroundBufferMs(fgBuf.toInt())),
        onValueChange = { fgBuf = it },
        onValueChangeFinished = {
            save(prefs.copy(foregroundBufferMs = normalizeUsbExclusiveForegroundBufferMs(fgBuf.toInt())))
            UsbDacManager.neriSession.configureBufferDuration(prefs.reservedBufferDurationMs())
        }
    )
    SDWDivider()

    // ── 后台缓冲 ──
    var bgBuf by remember { mutableFloatStateOf(prefs.backgroundBufferMs.toFloat()) }
    SettingsSliderRow(
        title = stringResource(R.string.settings_usb_ex_bg_buffer),
        value = bgBuf,
        valueRange = USB_EX_MIN_BACKGROUND_BUFFER_MS.toFloat()..USB_EX_MAX_BACKGROUND_BUFFER_MS.toFloat(),
        valueText = stringResource(R.string.settings_usb_ex_ms, normalizeUsbExclusiveBackgroundBufferMs(bgBuf.toInt())),
        onValueChange = { bgBuf = it },
        onValueChangeFinished = {
            save(prefs.copy(backgroundBufferMs = normalizeUsbExclusiveBackgroundBufferMs(bgBuf.toInt())))
            UsbDacManager.neriSession.configureBufferDuration(prefs.reservedBufferDurationMs())
        }
    )
    SDWDivider()

    // ── 高音量风险阈值 ──
    var riskDb by remember { mutableFloatStateOf(prefs.volumeRiskThresholdDbfs.toFloat()) }
    SettingsSliderRow(
        title = stringResource(R.string.settings_usb_ex_volume_risk),
        value = riskDb,
        valueRange = USB_EX_MIN_VOLUME_RISK_THRESHOLD_DBFS.toFloat()..USB_EX_MAX_VOLUME_RISK_THRESHOLD_DBFS.toFloat(),
        valueText = stringResource(R.string.settings_usb_ex_dbfs, normalizeUsbExclusiveVolumeRiskThresholdDbfs(riskDb.toInt())),
        onValueChange = { riskDb = it },
        onValueChangeFinished = {
            save(prefs.copy(volumeRiskThresholdDbfs = normalizeUsbExclusiveVolumeRiskThresholdDbfs(riskDb.toInt())))
        }
    )
    SDWDivider()

    // ── 设备能力 / 运行状态（来自原生 runtimeReport） ──
    val reportText = remember { UsbDacManager.neriRuntimeReport() }
    if (reportText.isNotEmpty()) {
        val fields = remember(reportText) { NeriUsbReport.parseFields(reportText) }
        SettingsItem(
            icon = Icons.Default.Usb,
            title = stringResource(R.string.settings_usb_ex_cap_rates),
            subtitle = fields["descriptorRates"]?.takeIf { it.isNotBlank() && it != "none" }
                ?: stringResource(R.string.settings_usb_ex_not_reported)
        )
        SDWDivider()
        SettingsItem(
            icon = Icons.Default.SurroundSound,
            title = stringResource(R.string.settings_usb_ex_cap_channels),
            subtitle = fields["channels"]?.let { stringResource(R.string.settings_usb_ex_ch_value, it) }
                ?: stringResource(R.string.settings_usb_ex_not_reported)
        )
        SDWDivider()
        SettingsItem(
            icon = Icons.Default.GraphicEq,
            title = stringResource(R.string.settings_usb_ex_cap_bits),
            subtitle = fields["bits"]?.let { stringResource(R.string.settings_usb_ex_bits_value, it) }
                ?: stringResource(R.string.settings_usb_ex_not_reported)
        )
        SDWDivider()
        SettingsItem(
            icon = Icons.Default.Info,
            title = stringResource(R.string.settings_usb_ex_status),
            subtitle = buildString {
                append(fields["feedbackMode"] ?: "-")
                append(" / ")
                append(fields["feedbackState"] ?: "-")
                append(" · ppm=")
                append(fields["feedbackRatePpm"] ?: "-")
                append(" · fifo=")
                append(fields["fifoMs"] ?: "-")
                append("ms · ")
                append(fields["errorCode"] ?: "-")
            }
        )
    } else {
        SettingsItem(
            icon = Icons.Default.Info,
            title = stringResource(R.string.settings_usb_ex_status),
            subtitle = stringResource(R.string.settings_usb_ex_no_session)
        )
    }
    SDWDivider()

    // ── 响应设备插入（NeriPlayer "响应 USB_DEVICE_ATTACHED" 开关）──
    SettingsPrefSwitch(
        refreshKey = 0, bump = bump, prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE),
        key = UsbExclusivePrefs.KEY_RESPOND_ATTACH,
        defaultValue = USB_EX_DEFAULT_RESPOND_TO_ATTACH, icon = Icons.Default.Usb,
        title = stringResource(R.string.settings_usb_ex_respond_attach),
        subtitleOn = stringResource(R.string.settings_usb_ex_respond_attach_on),
        subtitleOff = stringResource(R.string.settings_usb_ex_respond_attach_off),
        onChange = { enabled -> save(prefs.copy(respondToAttach = enabled)) }
    )
    SDWDivider()

    // ── USB 授权（NeriPlayer 设备卡 "USB 授权" 项）──
    val dacDevice = UsbDacManager.getDacDevice()
    val usbPermGranted = dacDevice != null && UsbDacManager.hasUsbPermission()
    SettingsItem(
        icon = Icons.Default.VerifiedUser,
        title = stringResource(R.string.settings_usb_ex_usb_permission),
        subtitle = when {
            dacDevice == null -> stringResource(R.string.settings_usb_ex_usb_permission_none)
            usbPermGranted -> stringResource(R.string.settings_usb_ex_usb_permission_granted)
            else -> stringResource(R.string.settings_usb_ex_usb_permission_needed)
        },
        inCard = true,
        onClick = {
            if (dacDevice != null && !usbPermGranted) UsbDacManager.requestUsbPermission(context)
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsChipGroup(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    label: String? = null,     // 【V8.281】可选分组标题（同一节里有多组 chip 时用它区分）
    /** 【V8.318】置灰：当前条件下这组选项不生效（如分轨模式下 DJ 轨级模板被跳过）。
     *  置灰 + 在下方说明原因，比"可选但静默失效"好得多。 */
    enabled: Boolean = true,
    disabledHint: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (!label.isNullOrEmpty()) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        SettingsChipFlow(options, selectedKey, onSelect, enabled)
        if (!enabled && !disabledHint.isNullOrEmpty()) {
            Text(
                disabledHint!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsChipFlow(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    enabled: Boolean = true
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (optKey, label) ->
            val selected = optKey == selectedKey
            FilterChip(
                selected = selected,
                enabled = enabled,          // 【V8.318】置灰（分轨模式下模板不生效）
                onClick = { onSelect(optKey) },
                label = {
                    Text(
                        label,
                        color = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                else if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    // [Phase 5] 选中态改用所属板块的容器色（实心），整页每个板块的 chip 各有其色
                    selectedContainerColor = sectionContainerColor(LocalSectionTone.current),
                    selectedLabelColor = sectionOnContainer(LocalSectionTone.current),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    labelColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.height(32.dp)
            )
        }
    }
}

/** V8.164 卡片内的滑块行：标题 + 数值 + 滑块，数值右对齐不再被滑块顶走。 */
@Composable
internal fun SettingsSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null
) {
    // [Phase 5] 滑块行也进小色块（按"有值"当激活档，视觉上和开关行同级）
    val rowBg = subRowColor(active = value != valueRange.start)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .background(rowBg, SubRowShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                valueText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                activeTrackColor = sectionOnContainer(LocalSectionTone.current),
                thumbColor = sectionOnContainer(LocalSectionTone.current),
                inactiveTrackColor = sectionOnContainer(LocalSectionTone.current).copy(alpha = 0.3f)
            )
        )
    }
}

/** V8.164 卡片内的「说明 + 右侧按钮」行（强制重扫 / 修复媒体库），可选 extra 放进度条。 */
@Composable
internal fun SettingsActionRow(
    title: String,
    actionLabel: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            if (extra != null) extra()
        }
        Spacer(Modifier.width(8.dp))
        TextButton(enabled = enabled, onClick = onClick) {
            Text(actionLabel, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * 【V8.195】把备份 JSON 通过系统分享面板发出去（微信 / QQ / 网盘都吃这条路）。
 * 先落到 filesDir 再交 FileProvider —— file_paths.xml 里已经开放 files-path，
 * 所以不需要额外改权限配置，也不用往共享目录写垃圾文件。
 */
/** 把最近一次失败的提示原样存到 files/，方便直接从设备上取回排障。 */
internal fun recordBackupError(context: android.content.Context, text: String) {
    try {
        java.io.File(context.filesDir, "backup_last_error.txt").writeText(text)
    } catch (e: Exception) {
        android.util.Log.w("SDW_BackupUI", "record error file failed", e)
    }
}

/** 把备份暂存到 App 私有目录（SAF 写不进去时的兜底，也是分享前的落盘点）。 */
internal fun saveJsonToInternal(context: android.content.Context, json: String): java.io.File? {
    return try {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.CHINA).format(java.util.Date())
        val file = java.io.File(context.filesDir, "sdwmp3-settings-$stamp.json")
        file.writeText(json)
        file
    } catch (e: Exception) {
        android.util.Log.e("Settings", "save to internal failed", e)
        null
    }
}

/** 调起系统分享面板，把 file 作为 json 附件发出去。 */
internal fun shareFile(context: android.content.Context, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".provider", file)
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        android.content.Intent.createChooser(
            intent,
            context.getString(R.string.settings_backup_chooser)
        )
    )
}

internal fun shareBackupJson(context: android.content.Context, json: String): String {
    return try {
        val file = saveJsonToInternal(context, json)
            ?: return context.getString(R.string.settings_backup_share_tmp_failed)
        shareFile(context, file)
        context.getString(R.string.settings_backup_share_ok)
    } catch (e: Exception) {
        android.util.Log.e("Settings", "share backup failed", e)
        context.getString(R.string.settings_backup_share_failed, e.message ?: "")
    }
}

/** V8.164 卡片内的小字提示行（DAC 已连接、随机模式说明等）。 */
@Composable
internal fun SettingsNoteRow(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun InfoChip(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.background(color.copy(alpha = 0.12f), SDWShapes.Thumb).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        Text(value, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

