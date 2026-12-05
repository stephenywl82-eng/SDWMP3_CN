package com.sdw.music.player.core.audio.dsp

import android.content.Context
import com.sdw.music.player.core.audio.engine.BtCodecTracker
import com.sdw.music.player.core.audio.engine.UsbDacManager
import com.sdw.music.player.core.audio.playback.MusicService

/**
 * 【V13.0 自动调音】设备自适应 EQ 决策层。
 *
 * 设计原则：
 *  - 不碰 native / 不碰音频链路。只产出一组 10 段 EQ 系数，喂给现成的
 *    MusicService.applyAutoEq（内部双路路由 Oboe / USB DAC）。
 *  - 设备能识别型号（USB DAC）→ 模糊匹配 AutoEQ 全量库拿真实修正曲线；
 *    只有 codec（蓝牙）→ 按 SBC/AAC/LDAC 档给经验曲线；
 *    什么都拿不到（扬声器/有线）→ 一条保守通用曲线，幅度 ≤2dB，绝不乱补。
 *  - 强度档（0.5/1.0）缩放增益，preamp 按最大提升量补偿防削波。
 *  - 响度归一（逐曲 LUFS）已由 LoudnessNormalizer 全权负责，不在这里重复做。
 *
 * 输出 [AutoEqResult] 带一句人话理由，供日志/诊断页显示，符合"可解释"要求。
 */
object AutoDspEngine {

    const val PREF = "auto_dsp"
    const val K_ENABLED = "enabled"
    const val K_STRENGTH = "strength"      // 0.5f / 1.0f
    const val K_PAUSED = "manual_override" // 手动调 EQ 后自动层让位

    /** 10 段 EQ 的频点（Hz），与 native AutoEQ 槽位一致。 */
    private val FREQS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    data class AutoEqResult(
        val gainsDb: FloatArray,
        val freqsHz: FloatArray,
        val qValues: FloatArray,
        val filterTypes: IntArray,
        val preampDb: Float,
        val reason: String          // 人话理由，日志/UI 可显示
    )

    fun enabled(context: Context): Boolean = try {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(K_ENABLED, false)
    } catch (_: Throwable) { false }

    fun strength(context: Context): Float = try {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getFloat(K_STRENGTH, 1.0f)
    } catch (_: Throwable) { 1.0f }

    fun isPaused(context: Context): Boolean = try {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(K_PAUSED, false)
    } catch (_: Throwable) { false }

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putBoolean(K_ENABLED, on)
            .putBoolean(K_PAUSED, false)   // 重新开启 = 清掉手动让位
            .apply()
    }

    fun setStrength(context: Context, s: Float) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putFloat(K_STRENGTH, s.coerceIn(0.1f, 1f))
            .apply()
    }

    /** 用户从 UI 手动调 EQ 时调用：自动层让位，直到再次开启。 */
    fun markManualOverride(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putBoolean(K_PAUSED, true)
            .apply()
    }

    /** 生成当前输出设备对应的自动 EQ 曲线。纯内存计算，无 IO、无解码。 */
    fun compute(context: Context): AutoEqResult {
        val strength = strength(context)
        val svc = MusicService.instance
        val dacActive = svc?.isDacActive() == true

        // ── 1) USB DAC 独占：按 productName 模糊匹配 AutoEQ 型号库 ──
        if (dacActive) {
            val name = safe { UsbDacManager.getDacName() }.orEmpty()
            val preset = matchPreset(name)
            if (preset != null) {
                val g = preset.filters.map { it.gain * strength }
                return build(g, "DAC ${preset.name} · AutoEQ 型号匹配")
            }
            // DAC 有名字但库里没有 → 通用保守曲线
            return build(genericCurve().toList(), "DAC ${name.ifBlank { "未识别" }} · 通用补偿")
        }

        // ── 2) 蓝牙：按 codec 档位给经验曲线 ──
        val codec = safe { BtCodecTracker.currentCodecName }.orEmpty()
        if (codec.isNotBlank() && codec != "—" && codec != "有线" && codec != "Wired") {
            val curve = when {
                codec.startsWith("SBC", true) || codec.contains("SBC", true) ->
                    sbcCurve()
                codec.startsWith("AAC", true) || codec.contains("AAC", true) ->
                    aacCurve()
                else -> hiresCurve()   // LDAC / LHDC / aptX / HiRes
            }
            return build(curve.map { it * strength }, "蓝牙 $codec · 编码补偿")
        }

        // ── 3) 扬声器 / 有线 / 未知：极保守通用曲线 ──
        return build(genericCurve().map { it * strength }, "扬声器/有线 · 通用轻补偿")
    }

    /** 按设备名在 AutoEQ 全量库模糊匹配：拆 token，取命中最多者。 */
    private fun matchPreset(deviceName: String): AutoEqPreset? {
        if (deviceName.isBlank()) return null
        val tokens = deviceName.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(' ').filter { it.length >= 3 }
        if (tokens.isEmpty()) return null
        var best: AutoEqPreset? = null
        var bestHits = 0
        // search() 只覆盖全量 assets 库；再按品牌展开并上内置 48 款，避免全量库未加载时漏匹配。
        val candidates = AutoEqPresetManager.search(deviceName, limit = 300) +
            AutoEqPresetManager.getBrands().flatMap { AutoEqPresetManager.findByBrand(it) }
        for (p in candidates) {
            val hay = "${p.brand} ${p.name}".lowercase()
            val hits = tokens.count { hay.contains(it) }
            if (hits > bestHits) { bestHits = hits; best = p }
        }
        return if (bestHits >= 1) best else null
    }

    // ── 经验曲线（10 段增益 dB）─────────────────────────────────────────
    // SBC：砍掉 16k 以上 + 中低频补偿；AAC：高频略提；高码率：几乎不动；
    // 通用：±2dB 内的浅 U 形，只做轻微美化，绝不破坏原味。
    private fun sbcCurve() = floatArrayOf(0.8f, 0.6f, 0.3f, 0f, -0.2f, -0.3f, -0.5f, -1.0f, -1.8f, -2.5f)
    private fun aacCurve() = floatArrayOf(0.4f, 0.3f, 0.1f, 0f, 0f, 0f, 0.1f, 0.2f, 0.4f, 0.6f)
    private fun hiresCurve() = floatArrayOf(0.2f, 0.1f, 0f, 0f, 0f, 0f, 0f, 0.1f, 0.2f, 0.3f)
    private fun genericCurve() = floatArrayOf(1.2f, 0.8f, 0.4f, 0f, -0.2f, -0.3f, -0.2f, 0f, 0.3f, 0.6f)

    /** 由 10 段增益组装完整结果：Q=0.7(宽峰)、PK 型、preamp = -(最大正增益 + 0.5dB 余量)。 */
    private fun build(gains: List<Float>, reason: String): AutoEqResult {
        val g = FloatArray(10) { i -> gains.getOrNull(i)?.coerceIn(-12f, 12f) ?: 0f }
        val q = FloatArray(10) { 0.7f }
        val types = IntArray(10) { 0 }   // 0 = Peaking（AutoEqPresetManager.filterTypeInt("PK")）
        val maxBoost = g.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        val preamp = -(maxBoost + 0.5f)
        return AutoEqResult(FREQS.copyOf(), g, q, types, preamp, reason)
    }

    private inline fun <T> safe(block: () -> T): T? = try { block() } catch (_: Throwable) { null }
}
