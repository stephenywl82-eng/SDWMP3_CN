package com.sdw.music.player.core.audio.playback

/**
 * 【V12.0 智能电台】一次性规划好的整条 Set 序列。
 *
 * 设计要点：
 *  - 只存曲目路径（filePath），不存 Song 对象下标 —— 扫描/歌单变更导致列表重排时不会错位；
 *    取下一首时再按路径回查当前播放列表，查不到（歌被删了）就跳下一首。
 *  - cursor 用 synchronized 保护：crossfadeMonitor（定时器线程）与手动下一首（主线程）
 *    可能同时来取，绝不能两处拿到同一首。
 *  - anchors 记录每首的目标能量锚（0..1），仅用于诊断日志/可视化，不参与播放。
 */
data class SetPlan(
    val paths: List<String>,
    val anchors: List<Float> = emptyList(),
    val seedPath: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val arcStyle: Int = 0
) {
    private var cursor: Int = 0

    /** 取下一段目标曲目；序列耗尽返回 null。 */
    @Synchronized
    fun nextPath(): String? {
        if (cursor >= paths.size) return null
        return paths[cursor++]
    }

    /** 预览接下来 n 首（DJ 队列「接下来怎么接」用），不推进游标。 */
    @Synchronized
    fun peek(n: Int): List<String> =
        if (n <= 0 || cursor >= paths.size) emptyList() else paths.drop(cursor).take(n)

    @Synchronized
    fun remaining(): Int = (paths.size - cursor).coerceAtLeast(0)

    @Synchronized
    fun isExhausted(): Boolean = cursor >= paths.size

    @Synchronized
    fun cursorIndex(): Int = cursor

    /** 【问题2】手动点歌后把游标移到指定位置之后，后续从那首后面接。 */
    @Synchronized
    fun seekAfter(index: Int) {
        cursor = (index + 1).coerceIn(0, paths.size)
    }
}

/**
 * 【V12.0 P2】电台进度快照 —— Service → UI 单向流，供 DJ transport 上方的极简弧线指示显示。
 * phase 与 SetPlanner.arcAt 的四段切分一致：0=暖场 1=爬升 2=高峰 3=收尾。
 */
data class RadioProgress(
    val enabled: Boolean = false,
    val cursor: Int = 0,
    val total: Int = 0,
    val phase: Int = 0,
    val arcStyle: Int = 0
) {
    val fraction: Float get() = if (total > 0) (cursor.toFloat() / total).coerceIn(0f, 1f) else 0f
}
