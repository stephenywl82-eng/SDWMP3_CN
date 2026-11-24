package com.sdw.music.player.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewParent
import android.view.ViewTreeObserver
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.WeakHashMap

// [V8.133] Immersive bar ownership must be ref-counted per window.
//
// Bug this fixes: "全屏歌词界面我要隐藏手机状态栏啊" — the bar came back on the lyrics page.
//
// Two live owners share the MAIN window:
//   · PlayerScreen          : hideNavigationBar = false  (hides status bar only)
//   · LyricFullscreenScreen : hideNavigationBar = true   (hides status + navigation)
//
// Navigating Player -> Lyrics runs in this order:
//   1. Lyrics' effect  -> hide(statusBars + navBars)
//   2. Player's exit transition completes -> Player's DisposableEffect disposes
//                       -> show(statusBars)   <-- stomps the hide from step 1
// Net: the lyrics page gets its status bar back (the nav bar stays hidden because
// Player never hid it — which is why only the status bar leaked). Same shape in the
// pop direction, just with the roles swapped.
//
// The old code restored blindly on dispose. Now every hide() is a counted acquisition
// and bars are only restored when the LAST owner for that window goes away, so the
// ordering of enter/exit effects no longer matters.
private object ImmersiveBarRefCounter {
    private class Counts {
        var status = 0
        var nav = 0
    }

    private val map = WeakHashMap<Window, Counts>()

    @Synchronized
    fun acquire(window: Window, hideNavigationBar: Boolean) {
        val c = map.getOrPut(window) { Counts() }
        c.status++
        if (hideNavigationBar) c.nav++
    }

    /** @return (showStatusBars, showNavigationBars) — true only for the last owner. */
    @Synchronized
    fun release(window: Window, hideNavigationBar: Boolean): Pair<Boolean, Boolean> {
        val c = map[window] ?: return Pair(false, false)
        c.status = (c.status - 1).coerceAtLeast(0)
        if (hideNavigationBar) c.nav = (c.nav - 1).coerceAtLeast(0)
        val showStatus = c.status == 0
        // Only the owner that actually hid the nav bar may restore it.
        val showNav = hideNavigationBar && c.nav == 0
        if (c.status == 0 && c.nav == 0) map.remove(window)
        return Pair(showStatus, showNav)
    }

    @Synchronized
    fun statusOwners(window: Window): Int = map[window]?.status ?: 0
}

/**
 * 【V8.117】 让 ModalBottomSheet 也进入沉浸式。
 *
 * ModalBottomSheet 在 M3 里是**独立 Dialog 窗口**（ModalBottomSheetDialogWrapper），
 * 播放页在 Activity 窗口上做的 hide(statusBars) 对它无效 -> 面板一弹出来系统状态栏就"回来"，
 * 在面板顶上表现为一条横线。这里从 LocalView 向上找到 DialogWindowProvider 拿到面板自己的
 * Window，单独隐藏状态栏，离开时恢复。下滑/点遮罩关闭不受影响。
 *
 * V8.133 走与 ImmersiveSystemBars 同一套按窗口引用计数：面板常叠在播放页/歌词页之上，
 * 若各自盲 show() 又会互相踩掉（同 1 的根因）。
 */
@Composable
fun SheetImmersiveStatusBar(hideNavigationBar: Boolean = false) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window: Window? = findDialogWindow(view)
            ?: view.context.findHostActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowInsetsControllerCompat(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ImmersiveBarRefCounter.acquire(window, hideNavigationBar)
        controller.hide(WindowInsetsCompat.Type.statusBars())
        if (hideNavigationBar) controller.hide(WindowInsetsCompat.Type.navigationBars())
        onDispose {
            runCatching {
                val (showStatus, showNav) = ImmersiveBarRefCounter.release(window, hideNavigationBar)
                if (showStatus) controller.show(WindowInsetsCompat.Type.statusBars())
                if (showNav) controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}

// [V8.125] ContextWrapper-safe Activity lookup.
// LocalView's context can be a ContextThemeWrapper / ContextWrapper chain, so a bare
// `context as? Activity` cast silently returns null and the caller no-ops.
fun Context.findHostActivity(): Activity? {
    var ctx: Context? = this
    while (ctx != null) {
        if (ctx is Activity) return ctx
        ctx = (ctx as? ContextWrapper)?.baseContext
    }
    return null
}

// [V8.125] Hide the system bars for full-screen Compose pages that live in the MAIN window
// (now-playing, full-screen lyrics).
//
// Why this exists: the old player code built its controller from the *Compose view*
// (WindowInsetsControllerCompat(window, view)). That controller is null until the view is
// attached, so hide() could no-op forever, and it resolved the window with a bare
// (view.context as? Activity) cast that fails on a ContextWrapper. Both failures are silent
// (no crash, no log) - the status bar simply stays visible, which is the reported bug.
//
// This version uses the WINDOW's decor view (valid before attachment), resolves the Activity
// through the ContextWrapper chain, and re-applies the hide on window focus gain so a
// dismissed dialog / bottom sheet cannot leave the bar showing. It does NOT touch
// setDecorFitsSystemWindows, so the app-wide edge-to-edge setup is preserved.
//
// [V8.133] hide() is now a ref-counted acquisition (see ImmersiveBarRefCounter above) so that
// a page leaving the screen mid-navigation cannot restore the bars the incoming page just hid.
@Composable
fun ImmersiveSystemBars(hideNavigationBar: Boolean = false) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findHostActivity()?.window
            ?: return@DisposableEffect onDispose {}
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val types = if (hideNavigationBar) WindowInsetsCompat.Type.systemBars()
                    else WindowInsetsCompat.Type.statusBars()
        ImmersiveBarRefCounter.acquire(window, hideNavigationBar)
        controller.hide(types)

        val observer = window.decorView.viewTreeObserver
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            // [V8.133] Re-hide only while this page is still an owner — otherwise a stale
            // listener could fight a later page that has already restored the bars.
            if (hasFocus && ImmersiveBarRefCounter.statusOwners(window) > 0) {
                controller.hide(types)
            }
        }
        observer.addOnWindowFocusChangeListener(focusListener)

        onDispose {
            runCatching { observer.removeOnWindowFocusChangeListener(focusListener) }
            runCatching {
                val (showStatus, showNav) = ImmersiveBarRefCounter.release(window, hideNavigationBar)
                if (showStatus) controller.show(WindowInsetsCompat.Type.statusBars())
                if (showNav) controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}

/**
 * 【V9.25】给 ModalBottomSheet 的独立 Dialog 窗口开启「背景真实模糊」。
 *
 * ModalBottomSheet 是独立 Dialog 窗口，它盖住的主界面属于另一个窗口——在 Compose 内容里
 * 画模糊只能糊自己，糊不到后面的主界面。正解是用 Android 12 (API 31) 的窗口级背景模糊：
 * `Window.setBackgroundBlurRadius(px)`，系统会对该窗口「后面」的所有内容做真实高斯模糊，
 * 弹窗浮在一层毛玻璃上，主界面依旧可见但被虚化。
 *
 * 长按歌曲弹出的 AddToPlaylistSheet 只加深色 scrim（纯黑 50%），主界面清晰可见、层次不分明，
 * 用户要求把背景糊掉。这里拿与 SheetImmersiveStatusBar 相同的 Dialog window，设置模糊半径，
 * 退出时清零恢复。低版本 (API<31) 无系统模糊能力，保持原 scrim 不变（无副作用）。
 *
 * @param radiusDp 模糊半径，24dp 左右足够看出毛玻璃又不至于糊成一团。
 */
@Composable
fun SheetBackgroundBlur(radiusDp: Float = 24f) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = findDialogWindow(view) ?: return@DisposableEffect onDispose {}
        var applied = false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val px = (radiusDp * view.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            runCatching {
                // 系统对窗口「后面」的内容做真实高斯模糊。保留系统默认 dim + M3 自身 scrim，
                // 即使个别机型 blur 不生效，背景也至少有暗化兜底，不会退化成全透明。
                window.setBackgroundBlurRadius(px)
                applied = true
            }
        }
        onDispose {
            if (applied && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                runCatching { window.setBackgroundBlurRadius(0) }
            }
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var p: ViewParent? = view.parent
    while (p != null) {
        if (p is DialogWindowProvider) return p.window
        p = p.parent
    }
    return null
}

// [V8.211] FLAG_KEEP_SCREEN_ON 按 window 引用计数。
//
// 播放页与全屏歌词页都依赖「播放时常亮」偏好，且二者共用同一个 Activity window。
// 若各页面独立 add/clear 该 flag，导航切换时会出问题：
//   Player -> Lyrics：Lyrics 进入先 addFlags(ON)，待 Player 退出 dispose 时 clearFlags(OFF)
//                     把刚加的 flag 清掉 -> 全屏歌词页不常亮（已复现）。
// 改成像 ImmersiveBarRefCounter 一样的计数：进入 +1、退出 -1，仅当计数归零才真正
// clearFlags，最后一个常亮页面离开前屏幕一直常亮。
object KeepScreenOnRefCounter {
    private val map = WeakHashMap<Window, Int>()

    @Synchronized
    fun acquire(window: Window) {
        val n = (map[window] ?: 0) + 1
        map[window] = n
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // 返回 true 表示已归零并清除了 flag；false 表示仍有其它常亮页面持有。
    @Synchronized
    fun release(window: Window): Boolean {
        val n = ((map[window] ?: 1) - 1).coerceAtLeast(0)
        return if (n == 0) {
            map.remove(window)
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            true
        } else {
            map[window] = n
            false
        }
    }
}
