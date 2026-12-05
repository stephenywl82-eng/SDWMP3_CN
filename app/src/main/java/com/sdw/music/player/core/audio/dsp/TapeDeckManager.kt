package com.sdw.music.player.core.audio.dsp

import android.content.Context
import com.sdw.music.player.core.audio.playback.MusicService

/**
 * [V9.61] 磁带滤镜 (Tape Deck DSP) 参数管理。
 *
 * 复古磁带机音色模拟：低通滤波 + 底噪 + wow/flutter 机械抖晃 + 磁饱和染色。
 * 参数存 SharedPreferences，开关/参数变化时下发到 native OboeDirectPlayer。
 * 全部方法对 so 缺失/旧版 so 做了异常吞掉，不会崩溃。
 */
object TapeDeckManager {

    private const val PREFS = "tape_deck_dsp"
    private const val K_ENABLED = "enabled"
    private const val K_TYPE = "type"            // 0=铁氧体 1=高偏磁 2=金属带 3=自定义
    private const val K_LPF = "lpf_hz"
    private const val K_NOISE = "noise"
    private const val K_WOW = "wow"
    private const val K_SAT = "saturation"

    /** 磁带类型预设：铁氧体(最亮) / 高偏磁(均衡) / 金属带(最闷最模拟) */
    // [V9.63] 效果强度调到很轻：磁带味是点缀，绝不淹没歌声。
    // [V9.93] 默认磁饱和大幅调低：native drive=1+sat*3，sat 越高 tanh 削波越重、谐波失真越大，
    //         听感就是"又闷又吵像噪音"。三档 sat 从 0.18/0.30/0.45 降到 0.05/0.08/0.12，
    //         drive 由最高 2.35 降到 1.36，磁带味仍在但绝不淹歌。
    enum class TapeType(val label: String, val labelRes: Int, val sub: String, val lpfHz: Float, val noise: Float, val wow: Float, val sat: Float) {
        FERRIC("铁氧体标准带", com.sdw.music.player.R.string.tape_type_ferric, "TYPE I · Fe₂O₃", 8000f, 0.04f, 0.06f, 0.05f),
        CHROME("高偏磁磁带", com.sdw.music.player.R.string.tape_type_chrome, "TYPE II · CrO₂", 5000f, 0.08f, 0.12f, 0.08f),
        METAL("专业金属带", com.sdw.music.player.R.string.tape_type_metal, "TYPE IV · METAL", 3200f, 0.14f, 0.20f, 0.12f);

        companion object {
            fun fromIndex(i: Int): TapeType = values().getOrElse(i) { FERRIC }
        }
    }

    data class Params(val lpfHz: Float, val noise: Float, val wow: Float, val sat: Float) {
        companion object {
            fun from(t: TapeType) = Params(t.lpfHz, t.noise, t.wow, t.sat)
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(K_ENABLED, false)

    fun getType(ctx: Context): TapeType = TapeType.fromIndex(prefs(ctx).getInt(K_TYPE, 0))

    /** 读取当前参数：type==3 自定义读存储值，否则取磁带类型预设（忽略旧自定义残留）。 */
    fun getParams(ctx: Context): Params {
        val p = prefs(ctx)
        if (p.getInt(K_TYPE, 0) == 3) {
            return Params(
                p.getFloat(K_LPF, 10000f),
                p.getFloat(K_NOISE, 0.12f),
                p.getFloat(K_WOW, 0.12f),
                p.getFloat(K_SAT, 0.08f),
            )
        }
        return Params.from(TapeType.fromIndex(p.getInt(K_TYPE, 0)))
    }

    /** 保存开关并下发 native；开启时做一次 reset 清节点历史状态。 */
    fun setEnabled(ctx: Context, enabled: Boolean, params: Params) {
        prefs(ctx).edit().putBoolean(K_ENABLED, enabled).apply()
        val sr = currentSampleRate()
        applyToNative(ctx, enabled, params, sr, reset = enabled)
    }

    /** 选择磁带类型：写 type + 同步写预设参数值（保证 prefs 与 UI 一致），下发 native。 */
    fun setType(ctx: Context, type: TapeType) {
        val pr = Params.from(type)
        prefs(ctx).edit()
            .putInt(K_TYPE, type.ordinal)
            .putFloat(K_LPF, pr.lpfHz)
            .putFloat(K_NOISE, pr.noise)
            .putFloat(K_WOW, pr.wow)
            .putFloat(K_SAT, pr.sat)
            .apply()
        applyToNative(ctx, isEnabled(ctx), pr, currentSampleRate(), reset = false)
    }

    /** 保存自定义参数（type 切 3），实时下发 native，不 reset（连续拖滑块不打断）。 */
    fun setCustomParams(ctx: Context, params: Params) {
        prefs(ctx).edit()
            .putInt(K_TYPE, 3)
            .putFloat(K_LPF, params.lpfHz)
            .putFloat(K_NOISE, params.noise)
            .putFloat(K_WOW, params.wow)
            .putFloat(K_SAT, params.sat)
            .apply()
        applyToNative(ctx, isEnabled(ctx), params, currentSampleRate(), reset = false)
    }

    /** 页面进入时按存储状态恢复下发一次。 */
    fun restore(ctx: Context) {
        // [V9.93] 迁移 v4：默认磁饱和调低后，强制用新预设覆盖旧存储值（用户反馈 sat 太高全是噪音）。
        //        保留用户选的磁带类型，只刷新该类型对应的预设参数。
        val p = prefs(ctx)
        if (p.getInt("params_version", 0) < 4) {
            val typeIdx = p.getInt(K_TYPE, 0)
            val pr = if (typeIdx == 3) {
                // 自定义：仅把过高的 sat/noise 收敛到安全默认，其余保留
                Params(
                    p.getFloat(K_LPF, 10000f),
                    p.getFloat(K_NOISE, 0.12f).coerceAtMost(0.12f),
                    p.getFloat(K_WOW, 0.12f),
                    p.getFloat(K_SAT, 0.08f).coerceAtMost(0.12f),
                )
            } else {
                Params.from(TapeType.fromIndex(typeIdx))
            }
            p.edit()
                .putInt("params_version", 4)
                .putFloat(K_LPF, pr.lpfHz).putFloat(K_NOISE, pr.noise)
                .putFloat(K_WOW, pr.wow).putFloat(K_SAT, pr.sat)
                .apply()
        }
        applyToNative(ctx, isEnabled(ctx), getParams(ctx), currentSampleRate(), reset = true)
    }

    /**
     * 下发到 native。参数显式传入，避免 SharedPreferences .apply() 异步导致读到旧值。
     * @param reset 是否重置节点内部状态（仅开关/进页面时做，滑块连续调节不做）
     */
    private fun applyToNative(ctx: Context, enabled: Boolean, params: Params, sr: Int, reset: Boolean) {
        try {
            val oboe = MusicService.instance?.oboeDirectPlayer ?: return
            oboe.setTapeEnabled(enabled)
            oboe.setTapeParams(params.lpfHz, params.noise, params.wow, params.sat, sr)
            if (reset && enabled) oboe.resetTape(sr)
        } catch (_: Throwable) {}
    }

    /** 取得 native 当前输出采样率；拿不到用 48000 兜底。 */
    private fun currentSampleRate(): Int = try {
        val sr = MusicService.instance?.oboeDirectPlayer?.getSampleRateNative()
        if (sr != null && sr > 0) sr else 48000
    } catch (_: Throwable) {
        48000
    }
}
