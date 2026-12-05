package com.sdw.music.player.core.audio.playback

import com.sdw.music.player.Song
import com.sdw.music.player.core.audio.analysis.BpmKeyCache
import com.sdw.music.player.core.audio.dsp.LoudnessCache
import kotlin.math.abs
import kotlin.random.Random

/**
 * 【V12.0 智能电台】Set 编排器。
 *
 * 把散落在 DJ 模式里的智能能力（和声兼容 / BPM 邻近 / LUFS 能量）拼成一条
 * **提前规划好、有能量弧线**的播放序列，喂给现成的 crossfade 引擎。
 * 纯函数、不碰音频链路：只决定「下一首播谁」，不改变过渡/对拍/落点逻辑。
 *
 * 算法：
 *  1. 从 BpmKeyCache / LoudnessCache 提取每首的 bpm/key/LUFS，LUFS 归一化到 0..1 能量带；
 *  2. 生成能量弧线（暖场 → 爬升 → 高峰 → 收尾），把序列长度映射到弧线目标点；
 *  3. 逐位贪心：在「能量接近目标 + 和声兼容 + BPM 平滑」的综合分里挑，全局去重；
 *     候选先按能量接近度取 top-K 再打分，控制 O(N×K) 而非 O(N²)；
 *  4. 冲突不需要硬回退——打分是加权连续值，缺数据的维度给中性分，永远不会空手。
 *
 * 确定性：随机源用 (seedPath, 曲库规模) 做种子，同一首种子歌 + 同一批歌 ⇒ 同一条 Set。
 * 这样关掉再打开电台、或队列预览重算，看到的序列都一致（不是老虎机）。
 */
object SetPlanner {

    data class Traits(
        val path: String,
        val bpm: Float,
        val key: String,
        val lufs: Float?
    ) {
        /** 归一化能量位置 0..1，由全库 LUFS 分位映射；无数据给中性 0.5。 */
        var energyNorm: Float = 0.5f
    }

    /**
     * 【弧线风格】0=经典(暖场→爬升→高峰→收尾) 1=平稳(浅起伏) 2=渐进(一路爬升) 3=过山车(多峰)。
     * 算法与 UI 共用这套曲线，保证"看到的弧线"就是"听到的能量走向"。
     */
    const val ARC_CLASSIC = 0
    const val ARC_SMOOTH = 1
    const val ARC_BUILD = 2
    const val ARC_ROLLER = 3

    /**
     * @param songs      当前可播放列表
     * @param seedPath   种子歌路径（作为 Set 第一首，通常就是当前播放曲）
     * @param targetCount 本轮规划长度
     * @param maxBpmPct  BPM 邻近打分窗（复用 RubberBand 钳位口径）
     * @param exclude    跨轮去重黑名单：上一轮听过的歌（新一轮尽量不再选，避免"绕回去"）
     * @param arcStyle   能量弧线风格（见 ARC_* 常量）
     */
    fun plan(
        songs: List<Song>,
        seedPath: String,
        targetCount: Int,
        maxBpmPct: Int = 8,
        exclude: Set<String> = emptySet(),
        arcStyle: Int = ARC_CLASSIC
    ): SetPlan {
        val traits = traitsOf(songs)
        val byPath = traits.associateBy { it.path }
        normalizeEnergy(traits)
        val want = targetCount.coerceIn(1, 240)

        val rng = Random(seedPath.hashCode().toLong() xor songs.size.toLong() * 31L)
        val used = HashSet<String>()
        val ordered = ArrayList<String>(want)
        val anchors = ArrayList<Float>(want)
        var prev: Traits? = null

        // 种子作为第一首：从它出发才有连贯的能量/和声起点。
        val seed = byPath[seedPath]
        if (seed != null && seedPath.isNotBlank()) {
            ordered.add(seedPath)
            anchors.add(arcAt(0f, arcStyle))
            used.add(seedPath)
            prev = seed
        }

        // 能量覆盖率低时（分析数据稀疏）放宽 top-K，避免永远在头几十首里打转。
        val withEnergy = traits.count { it.lufs != null }
        val topK = if (withEnergy.toFloat() / traits.size.coerceAtLeast(1) >= 0.25f) 48 else 160

        while (ordered.size < want) {
            // 【跨轮去重】先排除上一轮听过的；若排除后候选不足（曲库太小），逐步放弃去重兜底。
            var pool = traits.filter { it.path !in used && it.path !in exclude }
            if (pool.size < 3) pool = traits.filter { it.path !in used }
            if (pool.isEmpty()) break
            val t = ordered.size.toFloat() / (want - 1).coerceAtLeast(1)
            val target = arcAt(t.coerceIn(0f, 1f), arcStyle)

            // 先按「离目标能量点最近」缩到 top-K，再按综合分挑；同分用固定 seed 打散。
            val shortlist = pool.sortedBy { abs(it.energyNorm - target) }
                .take(topK)
                .shuffled(rng)
            val best = shortlist.maxByOrNull { score(prev, it, target, maxBpmPct) }
                ?: pool.first()

            ordered.add(best.path)
            anchors.add(target)
            used.add(best.path)
            prev = best
        }

        return SetPlan(ordered, anchors, seedPath, arcStyle = arcStyle)
    }

    /** 提取选曲所需的最小特征集，全部只读缓存/Song 字段，不做任何本地解码。 */
    private fun traitsOf(songs: List<Song>): List<Traits> = songs.map { s ->
        val p = s.filePath.ifEmpty { s.path }
        val e = if (p.isNotBlank()) BpmKeyCache.get(p) else null
        val l = if (p.isNotBlank()) LoudnessCache.get(p)?.lufs else null
        // BpmKeyCache.get(path) 返回 Pair<bpm:Int, camelotKey:String>
        val bpm = (e?.first?.toFloat()?.takeIf { it in 40f..220f }
            ?: s.bpm.toFloat().takeIf { it in 40f..220f }
            ?: 0f)
        Traits(
            path = p,
            bpm = bpm,
            key = e?.second?.takeIf { it.isNotBlank() } ?: s.key,
            lufs = l
        )
    }

    /** LUFS 线性归一化到 0..1；无数据的歌保持中性 0.5。 */
    private fun normalizeEnergy(traits: List<Traits>) {
        val values = traits.mapNotNull { it.lufs }
        if (values.isEmpty()) return
        val min = values.minOrNull() ?: return
        val max = values.maxOrNull() ?: return
        val span = (max - min).coerceAtLeast(0.1f)
        traits.forEach { t ->
            val l = t.lufs
            t.energyNorm = if (l != null) ((l - min) / span).coerceIn(0f, 1f) else 0.5f
        }
    }

    /**
     * 能量弧线 t(0..1) → 目标能量(0..1)。算法与 UI 共用的唯一真源。
     * 四种风格给不同"故事线"，真机一听就能分辨：
     *  - 经典：暖场→爬升→高峰→收尾（默认）
     *  - 平稳：浅 U 形，全程中等能量，适合背景音乐
     *  - 渐进：一路缓慢爬升，末尾不回落，越听越嗨
     *  - 过山车：两次峰谷交替，大起大落
     */
    fun arcAt(t: Float, style: Int = ARC_CLASSIC): Float {
        val x = t.coerceIn(0f, 1f)
        return when (style) {
            // 两端略高、中间略低的浅碗；幅度仅 0.14，起伏温和（背景音乐感）
            ARC_SMOOTH -> 0.48f - 0.14f * kotlin.math.cos((x - 0.5f) * 2f * kotlin.math.PI.toFloat())
            ARC_BUILD -> 0.20f + x * 0.72f          // 0.20 → 0.92，单调递增
            ARC_ROLLER -> rollerAt(x)
            else -> classicAt(x)                      // 经典四段
        }
    }

    private fun classicAt(x: Float): Float = when {
        x < 0.25f -> 0.25f + x / 0.25f * 0.30f
        x < 0.60f -> 0.55f + (x - 0.25f) / 0.35f * 0.37f
        x < 0.85f -> 0.92f + (x - 0.60f) / 0.25f * 0.06f
        else      -> 0.98f - (x - 0.85f) / 0.15f * 0.63f
    }

    /** 过山车：低谷→高峰→低谷→高峰→收尾，用平滑余弦连接四点。 */
    private fun rollerAt(x: Float): Float {
        val keyX = floatArrayOf(0f, 0.22f, 0.48f, 0.74f, 1f)
        val keyY = floatArrayOf(0.32f, 0.88f, 0.38f, 0.92f, 0.45f)
        for (i in 0 until keyX.size - 1) {
            if (x <= keyX[i + 1] || i == keyX.size - 2) {
                val lt = ((x - keyX[i]) / (keyX[i + 1] - keyX[i])).coerceIn(0f, 1f)
                val s = (1f - kotlin.math.cos(lt * kotlin.math.PI.toFloat())) / 2f
                return keyY[i] + (keyY[i + 1] - keyY[i]) * s
            }
        }
        return 0.45f
    }

    /** 当前进度阶段名（供 P2 可视化）。经典风格用四段语义；其它风格按能量相对高低映射。 */
    fun phaseOf(t: Float, style: Int = ARC_CLASSIC): Int {
        val x = t.coerceIn(0f, 1f)
        return when (style) {
            ARC_BUILD -> when {           // 渐进：起步/爬升/冲刺/顶点
                x < 0.30f -> 0
                x < 0.65f -> 1
                x < 0.88f -> 2
                else -> 3
            }
            ARC_SMOOTH -> when {          // 平稳：等价四等分，阶段名弱化为进度提示
                x < 0.25f -> 0
                x < 0.50f -> 1
                x < 0.75f -> 2
                else -> 3
            }
            ARC_ROLLER -> when {          // 过山车：每段一个起伏
                x < 0.22f -> 1
                x < 0.48f -> 2
                x < 0.74f -> 0
                else -> 2
            }
            else -> when {                // 经典
                x < 0.25f -> 0
                x < 0.60f -> 1
                x < 0.85f -> 2
                else -> 3
            }
        }
    }

    /**
     * 综合打分 = 能量 45% + 和声 30% + BPM 25%。
     * 某维度缺数据时给中性 0.5（不惩罚、也不假报和谐），保证未分析的歌仍可被选中。
     */
    private fun score(prev: Traits?, cand: Traits, target: Float, maxBpmPct: Int): Float {
        val e = if (cand.lufs != null) {
            1f - (abs(cand.energyNorm - target) * 1.3f).coerceAtMost(1f)
        } else 0.45f
        val k = if (prev != null && prev.key.isNotBlank() && cand.key.isNotBlank()) {
            1f - DjHarmonicPicker.keyScore(prev.key, cand.key) / 3f
        } else 0.5f
        val b = if (prev != null && prev.bpm in 40f..220f && cand.bpm in 40f..220f) {
            1f - (abs(cand.bpm - prev.bpm) / prev.bpm * 100f / maxBpmPct.toFloat()).coerceAtMost(1f)
        } else 0.5f
        return 0.45f * e + 0.30f * k + 0.25f * b
    }
}
