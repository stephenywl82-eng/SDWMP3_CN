package com.sdw.music.player.ui.screens
import com.sdw.music.player.core.audio.dsp.LoudnessNormalizer
import com.sdw.music.player.core.audio.analysis.MediaProbe
import com.sdw.music.player.core.audio.playback.MusicService
import com.sdw.music.player.core.audio.engine.OboeDirectPlayer
import com.sdw.music.player.core.audio.engine.UsbDacManager

import android.media.AudioDeviceInfo
import com.sdw.music.player.ui.components.SDWTopBar
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaExtractor
import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sdw.music.player.ui.theme.SDWShapes
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.sdw.music.player.R
import com.sdw.music.player.ui.theme.*
import com.sdw.music.player.ui.components.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioDiagnosticScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val service = remember { MusicService.instance }
    val oboePlayer = remember { service?.getOboePlayer() }

    // Device native: AudioManager
    val audioManager = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager }
    val deviceNativeRate = remember {
        audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0
    }
    val framesPerBuffer = remember {
        audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0
    }

    // Output device info (snapshot, updated live below)
    val outputDeviceInfoSnapshot = remember {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull()
    }
    val outputDeviceLabelSnapshot = remember(outputDeviceInfoSnapshot) {
        getDeviceLabel(outputDeviceInfoSnapshot)
    }

    // Source rate: Oboe opens at source → getSampleRate(), or extract from file
    // V3.3.4: live-updated in the polling loop below (song can change while screen is open)
    var sourceRate by remember { mutableStateOf(0) }
    var sourcePathTracked by remember { mutableStateOf<String?>(null) }

    val streamRate = remember { oboePlayer?.getStreamSampleRate() ?: 0 }
    val isOboeMode = remember { service?.isOboeDirectMode() == true }

    // V3.3.4: USB DAC exclusive mode live state
    var isUsbDacMode by remember { mutableStateOf(false) }
    var dacStreamRate by remember { mutableStateOf(0) }
    var dacStreamBits by remember { mutableStateOf(0) }
    var dacName by remember { mutableStateOf("") }
    var dacStats by remember { mutableStateOf("") }
    var dacSupportedRates by remember { mutableStateOf("") }
    // 【V10.0】bit-perfect 实际开关状态：banner 绿标据此显示，切歌采样率变化不再误报"被禁用"
    var bitPerfectSetting by remember { mutableStateOf(false) }

    // 【V8.209】Signal Path 与输出电平的遥测全部下沉到叶子组件（SignalPathCard /
    // FreqBars / LevelMonitorCard 等）。原来这些值挂在页面级 State 上，一次刷新就把整页
    // LazyColumn 重组一遍 —— 12.5Hz 的频响条看着「卡卡的」就是这么来的。现在：
    //   · 波形/条形：逐帧从 native 读（进 TwCanvas 内部数组，不进 State），0 重组、60fps；
    //   · 数字读数：单独 10Hz 更新，只有那一行 Text 重组；
    //   · DSP 点阵 / Clip：250ms，变化本来就慢。

    // ── Live SharingMode + Output Device polling ──
    // Initial null → LaunchedEffect fills immediately on first poll
    var isExclusiveLive by remember { mutableStateOf<Boolean?>(null) }
    // [V8.132] Physical route: is the active output Bluetooth (A2DP/SCO)?
    // The sharing-mode label below only knows about the AAudio stream; BT also runs
    // through the Oboe direct path and AAudio happily grants MMAP Exclusive there, so
    // the page used to claim "Oboe Exclusive" while the audio was BT-re-encoded.
    // BT can never be bit-perfect, so the route gates every "exclusive" label.
    var btActive by remember { mutableStateOf(false) }
    var liveOutputDeviceInfo by remember { mutableStateOf<AudioDeviceInfo?>(null) }
    var liveOutputDeviceLabel by remember { mutableStateOf("") }
    var trackFlagsHex by remember { mutableStateOf("—") }
    var trackFlagsLabel by remember { mutableStateOf("") }

    // ── AudioFlinger Track Flags (dumpsys parse) ──

    // ── Audio Focus event log ──
    val focusLog = remember { mutableStateListOf<FocusEvent>() }

    // ── AudioFocus listener: piggyback on MusicService's existing focus handling ──
    // We do NOT request focus ourselves (would fight with the player).
    // Instead, monitor via AudioManager.isMusicActive() and log changes.
    // Poll using fresh references each iteration — NOT stale remember captures.
    LaunchedEffect(Unit) {
        var wasMusicActive = audioManager?.isMusicActive ?: false
        var tick = 0
        while (true) {
            // Fresh reference every poll — avoids stale oboePlayer after re-entry
            val liveOboe = MusicService.instance?.getOboePlayer()
            isExclusiveLive = liveOboe?.isExclusiveMode()

            // V3.3.4: source rate follows current song (always update in DAC mode)
            val curPath = MusicService.currentSong?.path
            // DAC mode: read from controller (true source rate from STREAMINFO/RIFF)
            if (isUsbDacMode) {
                val controller = MusicService.instance?.getUsbDacController()
                val dacSrc = controller?.sourceSampleRate ?: 0
                android.util.Log.d("AudioDiagnostic", "isUsbDacMode=$isUsbDacMode controller=$controller dacSrc=$dacSrc sourceRate=$sourceRate")
                if (dacSrc > 0 && dacSrc != sourceRate) {
                    sourceRate = dacSrc
                    sourcePathTracked = curPath
                    android.util.Log.d("AudioDiagnostic", "Updated sourceRate from DAC: $dacSrc Hz")
                }
            } else if (curPath != sourcePathTracked) {
                sourcePathTracked = curPath
                val oboeSrc = liveOboe?.getSampleRate() ?: 0
                sourceRate = if (oboeSrc > 0) oboeSrc
                else if (!curPath.isNullOrEmpty()) withContext(Dispatchers.IO) { extractSampleRateFromFile(curPath) }
                else 0
            }
            val outDevs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val dev = outDevs?.firstOrNull()
            liveOutputDeviceInfo = dev
            liveOutputDeviceLabel = getDeviceLabel(dev)
            // [V8.132] scan the full output list (firstOrNull can be the builtin speaker
            // while BT is the real route); any A2DP/SCO sink means audio goes over BT.
            btActive = outDevs?.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            } == true

            // V3.3.4: USB DAC exclusive live params
            isUsbDacMode = try { com.sdw.music.player.core.audio.engine.UsbDacManager.isClaimed() } catch (_: Throwable) { false }
            if (isUsbDacMode) {
                // 【V10.0】实时读 bit-perfect 设置开关（轻量级 sp 读），让 banner 绿标反映真实开关
                bitPerfectSetting = try { com.sdw.music.player.core.audio.engine.UsbDacManager.isBitPerfectEnabled() } catch (_: Throwable) { false }
                dacStreamRate = try { com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveSampleRate() } catch (_: Throwable) { 0 }
                dacStreamBits = try { com.sdw.music.player.core.audio.engine.UsbDacManager.queryActiveBits() } catch (_: Throwable) { 0 }
                dacName = try { com.sdw.music.player.core.audio.engine.UsbDacManager.getDacDisplayName() } catch (_: Throwable) { "USB DAC" }
                dacStats = try { com.sdw.music.player.core.audio.engine.UsbDacManager.getStats() ?: "" } catch (_: Throwable) { "" }
                dacSupportedRates = try { com.sdw.music.player.core.audio.engine.UsbDacManager.getSupportedRates() } catch (_: Throwable) { "" }
            }

            // Track audio focus changes without requesting focus
            val nowActive = audioManager?.isMusicActive ?: false
            if (nowActive != wasMusicActive) {
                wasMusicActive = nowActive
                val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val event = if (nowActive) "GAIN" else "LOSS"
                focusLog.add(0, FocusEvent(now, event))
                if (focusLog.size > 20) focusLog.removeAt(focusLog.size - 1)
            }

            // dumpsys is expensive — only poll every 10s
            tick++
            if (tick % 10 == 0) {
                if (isUsbDacMode) {
                    // V3.3.4: USB direct write never touches AudioFlinger
                    trackFlagsHex = "N/A"
                    trackFlagsLabel = context.getString(R.string.diag_usb_direct_write)
                } else {
                    // 【V8.209】dumpsys 是几十~几百毫秒的阻塞 IO，原来直接在 LaunchedEffect
                    // （= 主线程）里跑，每 10s 卡一帧 —— 「界面卡卡的」有一半是它。挪到 IO 线程。
                    val flags = withContext(Dispatchers.IO) { fetchTrackFlags(liveOboe) }
                    trackFlagsHex = flags.first
                    trackFlagsLabel = flags.second
                }
            }

            delay(1000L)
        }
    }

    // 【V8.209】上面那条 1000ms 主循环保留（.async 检测类），但频响/电平不再由它或任何
    // 页面级 State 驱动 —— 见下方 「Signal Path」注释：整页重组的代价远大于读数本身。

    // 【P6】单一帧源：整页只做一次 readBandLevels + 一次 withFrameMillis，三处可视化共享
    // 这一帧缓冲区与 tick。原先 FreqBars / LevelBarLine×2 / LevelHistory 各自起一个 60fps
    // 重组环、每帧各调一次 JNI，4 个高频协程 + 每帧 3~4 次 JNI 把主线程帧预算打爆，在
    // LazyColumn + 大量玻璃卡片的页面上就表现为「三处动画都掉帧卡卡」。收敛后每帧只 1 次
    // JNI、1 次无效化批次，三个 Canvas 在同一帧内一并重绘。
    val levelBuf = remember { FloatArray(25) }
    val levelTick = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { t ->
                MusicService.instance?.getOboePlayer()?.readBandLevels(levelBuf)
                levelTick.longValue = t
            }
        }
    }

    // Resampling status (uses live Exclusive state; null → assume non-exclusive)
    val effectiveDeviceRate = when {
        isUsbDacMode && dacStreamRate > 0 -> dacStreamRate
        isExclusiveLive == true && streamRate > 0 -> streamRate
        deviceNativeRate > 0 -> deviceNativeRate
        streamRate > 0 -> streamRate
        else -> 0
    }
    // 【V10.0】banner 绿标改读实际 bit-perfect 开关：切歌采样率变化不再误报"bit-perfect 被禁用"。
    // 开关是持久化的，切歌不会关；过去用"源率==DAC输出率"当绿标，切到不同采样率的歌就灭标。
    val bitPerfectOn = isUsbDacMode && bitPerfectSetting
    // 技术真相：源率是否等于 DAC 输出率（是否发生重采样），仅供 Resampling Analysis 区如实显示，与开关无关
    val bitPerfectRateMatch = isUsbDacMode && sourceRate > 0 && dacStreamRate > 0 && sourceRate == dacStreamRate

    Scaffold(
        topBar = {
            SDWTopBar(
                title = { Text(stringResource(R.string.title_audio_diagnostic), color = MaterialTheme.colorScheme.onBackground) },
                navigationIcon = {
                    FilledTonalIconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ── Status banner ──
            item {
                val (statusText, statusColor, statusIcon) = when {
                    bitPerfectOn -> Triple("Bit-Perfect · USB DAC Exclusive", AccentGreen, Icons.Default.CheckCircle)
                    isUsbDacMode -> Triple("USB DAC Exclusive · Direct Write", AccentGreen, Icons.Default.Usb)
                    !isOboeMode -> Triple(stringResource(R.string.diag_engine_idle), MaterialTheme.colorScheme.tertiary, Icons.Default.MusicNote)
                    // [V8.132] BT route wins over the sharing-mode badge: A2DP re-encodes,
                    // so an MMAP exclusive lock must never be shown as bit-perfect/exclusive.
                    btActive -> Triple("Bluetooth · A2DP Re-encode", MaterialTheme.colorScheme.tertiary, Icons.Default.Bluetooth)
                    isExclusiveLive == true -> Triple("Oboe Exclusive · MMAP Direct", AccentGreen, Icons.Default.CheckCircle)
                    isOboeMode -> Triple("AAudio Shared · System Mixer In Path", MaterialTheme.colorScheme.tertiary, Icons.Default.Warning)
                    else -> Triple(stringResource(R.string.diag_detecting), MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Info)
                }
                // [V8.115] 统一玻璃语言：状态卡用 status 色做 accent 洗底（保留原语义色）。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(shape = SDWShapes.Row, accent = statusColor, selected = true, fillBoost = 0f)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(statusText, color = statusColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }

            // ── Source Rate ──
            item {
                DiagnosticRow(
                    icon = Icons.Default.AudioFile,
                    label = stringResource(R.string.diag_source_rate),
                    value = if (sourceRate > 0) "${sourceRate / 1000.0} kHz" else "—",
                    sublabel = stringResource(R.string.diag_source_rate_desc),
                    accent = MaterialTheme.colorScheme.primary
                )
            }

            // ── DAC Stream (USB direct actual) ──
            if (isUsbDacMode && dacStreamRate > 0) {
                item {
                    val matchesSource = sourceRate > 0 && sourceRate == dacStreamRate
                    DiagnosticRow(
                        icon = Icons.Default.Usb,
                        label = "DAC Stream",
                        value = "${dacStreamRate / 1000.0} kHz / ${dacStreamBits}bit",
                        sublabel = stringResource(R.string.diag_dac_stream_desc, dacName),
                        accent = if (matchesSource) AccentGreen else MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            // ── Stream Rate (Oboe actual) ──
            if (isOboeMode && streamRate > 0) {
                item {
                    val matchesSource = sourceRate > 0 && sourceRate == streamRate
                    DiagnosticRow(
                        icon = Icons.Default.Stream,
                        label = stringResource(R.string.diag_stream_rate),
                        value = "${streamRate / 1000.0} kHz",
                        sublabel = stringResource(R.string.diag_stream_rate_desc),
                        accent = if (matchesSource) AccentGreen else MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            // ── Device Native ──
            item {
                DiagnosticRow(
                    icon = Icons.Default.PhoneAndroid,
                    label = stringResource(R.string.diag_device_native),
                    value = if (deviceNativeRate > 0) "${deviceNativeRate / 1000.0} kHz" else "—",
                    sublabel = stringResource(R.string.diag_device_native_desc),
                    accent = MaterialTheme.colorScheme.primary
                )
            }

            // ── Buffer Size ──
            if (framesPerBuffer > 0) {
                item {
                    DiagnosticRow(
                        icon = Icons.Default.Tune,
                        label = "Buffer Size",
                        value = "$framesPerBuffer frames",
                        sublabel = "PROPERTY_OUTPUT_FRAMES_PER_BUFFER",
                        accent = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── Output Device (live) ──
            item {
                val devInfo = liveOutputDeviceInfo
                val devIcon = when (devInfo?.type) {
                    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> Icons.Default.Usb
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> Icons.Default.Bluetooth
                    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> Icons.Default.Headphones
                    else -> Icons.Default.Smartphone
                }
                val devAccent = when (devInfo?.type) {
                    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> AccentGreen
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primary
                }
                DiagnosticRow(
                    icon = devIcon,
                    label = stringResource(R.string.diag_output_device),
                    value = liveOutputDeviceLabel,
                    sublabel = if (devInfo != null)
                        stringResource(R.string.diag_output_device_desc, devInfo.productName?.toString() ?: stringResource(R.string.diag_builtin_output))
                    else stringResource(R.string.diag_no_device_info),
                    accent = devAccent
                )
            }

            // ── DAC Capabilities ──
            item {
                val devInfo = liveOutputDeviceInfo
                if (devInfo != null) {
                    val rates = devInfo.sampleRates.joinToString(", ") { "${it / 1000.0}kHz" }.ifEmpty { "—" }
                    val encs = devInfo.encodings.joinToString(", ") { encodingName(it) }.ifEmpty { "—" }
                    val chsCounts = devInfo.channelCounts.joinToString(", ") { "$it ch" }.ifEmpty { "—" }
                    // channelMasks is more reliable than channelCounts on some HALs
                    val chsMasks = devInfo.channelMasks.joinToString(", ") { decodeChannelMask(it) }
                        .ifEmpty { "—" }
                    Column(
                        modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Settings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.diag_dac_capabilities), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.height(6.dp))
                            CapRow("Sample Rates", rates)
                            CapRow("Encodings", encs)
                            CapRow("Channels", chsCounts)
                            CapRow("Chan Masks", chsMasks)
                        }
                    }
                }
            }

            // ── USB Exclusive Transport (Salt-style) ──
            if (isUsbDacMode) {
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    SectionTitle(stringResource(R.string.diag_usb_exclusive_transport))
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Usb, null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.diag_usb_host_exclusive), color = AccentGreen, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.weight(1f))
                                Text(dacName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                            // 传输状态行（解析 native getStats 字符串）
                            if (dacStats.isNotEmpty()) {
                                val health = when {
                                    dacStats.contains("Health=stable") -> stringResource(R.string.diag_health_stable)
                                    dacStats.contains("Health=fluctuating") -> stringResource(R.string.diag_health_fluctuating)
                                    dacStats.contains("Health=critical") -> stringResource(R.string.diag_health_critical)
                                    dacStats.contains("Health=wedge") -> stringResource(R.string.diag_health_wedge)
                                    dacStats.contains("Health=idle") -> stringResource(R.string.diag_health_idle)
                                    else -> "—"
                                }
                                val healthColor = when (health) {
                                    stringResource(R.string.diag_health_stable) -> AccentGreen
                                    stringResource(R.string.diag_health_fluctuating) -> MaterialTheme.colorScheme.tertiary
                                    stringResource(R.string.diag_health_critical) -> MaterialTheme.colorScheme.error
                                    stringResource(R.string.diag_health_wedge) -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                CapRow(stringResource(R.string.diag_transport_status), health)
                                Text(
                                    dacStats,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 14.sp
                                )
                            }
                            if (dacSupportedRates.isNotEmpty()) {
                                CapRow(stringResource(R.string.diag_supported_rates), dacSupportedRates)
                            }
                            CapRow(stringResource(R.string.diag_bit_depth), if (dacStreamBits > 0) "${dacStreamBits}bit" else "—")
                            CapRow(stringResource(R.string.diag_sample_rate), if (dacStreamRate > 0) "${dacStreamRate / 1000.0}kHz" else "—")
                        }
                    }
                }
            }

            // ── Live SharingMode Monitor ──
            item {
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isUsbDacMode -> AccentGreen
                        !isOboeMode -> MaterialTheme.colorScheme.onSurfaceVariant
                        btActive -> MaterialTheme.colorScheme.primary   // [V8.132] BT route
                        isExclusiveLive == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        isExclusiveLive == true -> AccentGreen
                        else -> MaterialTheme.colorScheme.tertiary
                    },
                    animationSpec = tween(400)
                )
                val dotLabel = when {
                    isUsbDacMode -> "CLAIMED"
                    !isOboeMode -> "Inactive"
                    btActive -> "A2DP"          // [V8.132] not "EXCLUSIVE" — BT re-encodes
                    isExclusiveLive == null -> "—"
                    isExclusiveLive == true -> "EXCLUSIVE"
                    else -> "SHARED"
                }
                Column(
                    modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(dotColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(SDWShapes.Thumb)
                                    .drawWithContent {
                                        drawCircle(dotColor)
                                    }
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.diag_live_monitor), color = MaterialTheme.colorScheme.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                stringResource(R.string.diag_live_monitor_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            dotLabel,
                            color = dotColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // ── Output Mode ──
            item {
                val modeLabel = when {
                    isUsbDacMode -> "USB DAC Direct"
                    // [V8.132] route-first: BT is its own label; never "Oboe Exclusive".
                    btActive && isOboeMode -> "Bluetooth A2DP"
                    isExclusiveLive == true -> "Oboe Exclusive"
                    isExclusiveLive == null -> stringResource(R.string.diag_detecting)
                    isOboeMode -> "AAudio Shared"
                    else -> stringResource(R.string.diag_engine_idle)
                }
                val modeColor = when {
                    isUsbDacMode -> AccentGreen
                    btActive && isOboeMode -> MaterialTheme.colorScheme.primary
                    isExclusiveLive == true -> AccentGreen
                    isExclusiveLive == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    isOboeMode -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.tertiary
                }
                DiagnosticRow(
                    icon = Icons.Default.Speaker,
                    label = stringResource(R.string.diag_output_mode),
                    value = modeLabel,
                    sublabel = when {
                        isUsbDacMode -> stringResource(R.string.diag_usb_direct_write_desc)
                        btActive && isOboeMode -> "Audio routed over Bluetooth (A2DP) · re-encoded by BT codec, not bit-perfect"
                        isExclusiveLive == true -> stringResource(R.string.diag_exclusive_desc)
                        isExclusiveLive == null -> stringResource(R.string.diag_polling)
                        else -> stringResource(R.string.diag_standard_pipeline)
                    },
                    accent = modeColor
                )
            }

            // ── Signal Path [V8.124] ──
            item { Spacer(Modifier.height(4.dp)) }
            item { SectionTitle("Signal Path") }
            item { SignalPathCard(oboePlayer, levelBuf, levelTick) }

            // ── 【V8.210】响度归一化 ──
            item { Spacer(Modifier.height(4.dp)) }
            item { SectionTitle(stringResource(R.string.diag_loudness_section)) }
            item { LoudnessNormCard() }

            // ── 【V8.209】输出电平实时监控 ──
            item { Spacer(Modifier.height(4.dp)) }
            item { SectionTitle(stringResource(R.string.diag_level_section)) }
            item { LevelMonitorCard(levelBuf, levelTick) }

            // ── AudioFlinger Track Flags ──
            item {
                val flagAccent = when {
                    trackFlagsHex.contains("0x004") || trackFlagsHex.contains("0x100") -> AccentGreen
                    trackFlagsHex == "—" -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.tertiary
                }
                DiagnosticRow(
                    icon = Icons.Default.Memory,
                    label = "AF Track Flags",
                    value = trackFlagsHex,
                    sublabel = if (trackFlagsLabel.isNotEmpty()) trackFlagsLabel
                    else stringResource(R.string.diag_af_track_flags_desc),
                    accent = flagAccent
                )
            }

            // ── Audio Focus Events ──
            if (focusLog.isNotEmpty()) {
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    SectionTitle("Audio Focus Events")
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            focusLog.take(8).forEach { event ->
                                val (icon, color) = when (event.event) {
                                    "GAIN" -> Icons.Default.CheckCircle to AccentGreen
                                    "LOSS" -> Icons.Default.Cancel to MaterialTheme.colorScheme.error
                                    "LOSS_TRANSIENT" -> Icons.Default.Warning to MaterialTheme.colorScheme.tertiary
                                    "LOSS_TRANSIENT_CAN_DUCK" -> Icons.Default.Remove to MaterialTheme.colorScheme.primary
                                    else -> Icons.Default.Info to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Row(
                                    modifier = Modifier.padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(event.time, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(Modifier.width(8.dp))
                                    Text(event.event, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            // ── Lib Status ──
            item { Spacer(Modifier.height(4.dp)) }
            item {
                val libLoaded = remember { OboeDirectPlayer.nativeLibLoaded }
                DiagnosticRow(
                    icon = Icons.Default.Code,
                    label = stringResource(R.string.diag_native_lib),
                    value = if (libLoaded) "Loaded ✓" else "Not Loaded",
                    sublabel = "OboeDirectPlayer JNI · liboboeaudio",
                    accent = if (libLoaded) AccentGreen else MaterialTheme.colorScheme.error
                )
            }

            // ── Resampling Analysis ──
            if (sourceRate > 0 && effectiveDeviceRate > 0) {
                item { Spacer(Modifier.height(8.dp)) }
                item {
                    SectionTitle("Resampling Analysis")
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (bitPerfectRateMatch) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = AccentGreen, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.diag_usb_direct_eq),
                                        color = AccentGreen,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.diag_usb_direct_eq_desc, sourceRate, dacStreamRate, dacStreamBits),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            } else if (btActive && isOboeMode) {
                                // [V8.132] BT: the Oboe stream can hold MMAP Exclusive, but the
                                // signal is re-encoded by the BT codec downstream of the app.
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Bluetooth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Bluetooth A2DP · Codec Re-encode",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Source ($sourceRate Hz) → Oboe stream → Bluetooth A2DP codec → Device. The Oboe stream may still hold an MMAP exclusive lock, but the BT codec re-encodes the signal — not bit-perfect.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            } else if (isExclusiveLive == true && isOboeMode) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = AccentGreen, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.diag_oboe_exclusive_mmap),
                                        color = AccentGreen,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.diag_oboe_exclusive_desc, sourceRate),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            } else if (isExclusiveLive == false && isOboeMode) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.diag_aaudio_shared),
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Source ($sourceRate Hz) → App Stream ($streamRate Hz) → System Mixer → Device ($deviceNativeRate Hz)",
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.diag_aaudio_shared_desc),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.diag_app_resampling),
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Source ($sourceRate Hz) → Device ($effectiveDeviceRate Hz)",
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.diag_app_resampling_desc),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }

            // ── Explanation ──
            item { Spacer(Modifier.height(8.dp)) }
            item {
                SectionTitle(stringResource(R.string.diag_about_page))
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().glassSurface(shape = SDWShapes.Row)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "This page shows real-time audio path information.",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.diag_explanation),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
