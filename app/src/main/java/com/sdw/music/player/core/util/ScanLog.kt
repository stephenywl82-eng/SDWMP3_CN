package com.sdw.music.player.core.util

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * [V9.99] 扫描诊断日志：把媒体库扫描的关键链路写进 app 内部文件，供设置页查看/复制，
 * 免得用户去抓 logcat（冷启动扫不出歌的现场，等抓 logcat 时早已被冲掉）。
 *
 * - 同步追加写小文件（扫描本身跑在 IO 线程，顺带写一行不卡 UI；同步写保证进程被杀也不丢最后一条）。
 * - 保留最近 [MAX_LINES] 行 / [MAX_BYTES] 字节封顶，避免无限增长。
 * - 同时照常打 logcat（TAG=ScanLog），不破坏现有 adb 调试。
 */
object ScanLog {
    private const val TAG = "ScanLog"
    private const val FILE_NAME = "scan_diagnostic.log"
    private const val MAX_LINES = 500
    private const val MAX_BYTES = 64 * 1024
    private val lock = Any()
    @Volatile private var appContext: Context? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun append(level: String, msg: String) {
        val ctx = appContext ?: return
        val line = "${fmt.format(Date())} $level $msg"
        synchronized(lock) {
            try {
                val file = File(ctx.filesDir, FILE_NAME)
                val lines = if (file.exists()) file.readLines() else emptyList()
                val kept = (lines + line).takeLast(MAX_LINES).toMutableList()
                // 二次按字节封顶
                while (kept.size > 1 && kept.sumOf { it.length + 1 } > MAX_BYTES) {
                    kept.removeAt(0)
                }
                file.writeText(kept.joinToString("\n") + "\n")
            } catch (_: Exception) {}
        }
    }

    fun i(msg: String) {
        Log.i(TAG, msg)
        append("I", msg)
    }

    fun w(msg: String) {
        Log.w(TAG, msg)
        append("W", msg)
    }

    /** 汇总行：一次扫描结束写一条一目了然的结果，反馈者贴这一行即可判断。 */
    fun summary(msg: String) {
        val line = "==== SCAN SUMMARY ==== $msg"
        Log.i(TAG, line)
        append("S", line)
    }

    fun read(): String {
        val ctx = appContext ?: return ""
        return try {
            val file = File(ctx.filesDir, FILE_NAME)
            if (file.exists()) file.readText() else ""
        } catch (_: Exception) { "" }
    }

    fun clear() {
        val ctx = appContext ?: return
        synchronized(lock) {
            try { File(ctx.filesDir, FILE_NAME).delete() } catch (_: Exception) {}
        }
    }
}
