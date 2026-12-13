package com.something.sthkey.ui.component

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * **在窗口级别拦截按键**（2026-12-12）。
 *
 * ============================================================
 * 为什么不用 Compose 的 `onPreviewKeyEvent`
 * ============================================================
 * 那个只在**该 Composable 持有焦点**时才收到事件。实测问题：
 * - 对话框刚弹出时焦点还没稳定 → 收不到；
 * - 用户点过搜索框 / 点一下空白处 → 焦点跑了 → 收不到；
 * - 表现就是用户说的"采集没反应"。
 *
 * ============================================================
 * ⚠️⚠️ 为什么只拦 `activity.window.callback` 不行（踩过一次）
 * ============================================================
 * `AlertDialog` 用的是**独立的 Dialog 窗口** —— 它有**自己的 `Window` 和
 * `Window.Callback`**。按键先到 Dialog 的 window，
 * **根本不会经过 Activity 的 window callback**。
 *
 * 所以只换 Activity 的 callback，在对话框里**完全无效**
 * （这就是"改成 Activity 拦截后仍然采集不到"的原因）。
 *
 * ============================================================
 * 现在：拦**当前 View 所在的那个窗口**
 * ============================================================
 * 用 `LocalView.current` 找它所属的 Dialog（或 Activity），
 * 然后换掉**那个窗口**的 `Window.Callback`。
 *
 * ⚠️ 参考：Axon Input 的 `MainActivity.dispatchKeyEvent`。
 * 它的采集界面直接是 Activity 里的 View，所以能在 Activity 层拦；
 * 我们的采集界面是 `AlertDialog`，必须拦 **Dialog 的 Window**。
 */
@Composable
fun KeyCaptureEffect(
    /**
     * 是否处于采集状态。
     * ⚠️ 为 `false` 时不拦截（按键照常下发），手动模式下搜索框不受影响。
     */
    enabled: Boolean,
    /** 收到按键时调用；返回 `true` 表示吞掉该事件 */
    onKeyEvent: (AndroidKeyEvent) -> Boolean,
) {
    /*
     * ⚠️ 用 `LocalView` 而不是 `LocalContext.findActivity()`：
     * 要的是**这个 View 所在窗口**（对话框的），不是 Activity 的。
     */
    val view = LocalView.current

    DisposableEffect(view, enabled) {
        if (!enabled) {
            return@DisposableEffect onDispose { }
        }

        val window = view.ownerWindowOrNull()
        if (window == null) {
            com.something.sthkey.core.log.AppLog.w(
                "KeyCapture",
                "没找到 View 所属的 Window，采集将失效（view=${view.javaClass.simpleName}）",
            )
            return@DisposableEffect onDispose { }
        }
        com.something.sthkey.core.log.AppLog.i(
            "KeyCapture",
            "已挂上按键拦截：window=${window.javaClass.name} " +
                "callback=${window.callback?.javaClass?.name}",
        )

        val original = window.callback

        /*
         * ⚠️ 用委托实现**全部**方法，只覆盖 `dispatchKeyEvent`。
         * 漏转发任何一个都会让那类事件丢失（触摸、菜单、焦点变化…）。
         */
        val proxy = object : Window.Callback by original {
            override fun dispatchKeyEvent(event: AndroidKeyEvent): Boolean {
                return if (onKeyEvent(event)) true else original.dispatchKeyEvent(event)
            }
        }

        window.callback = proxy
        onDispose {
            /* ⚠️ 只还原我们自己的代理，避免把别人换上的 callback 覆盖掉 */
            if (window.callback === proxy) {
                window.callback = original
            }
        }
    }
}

/**
 * 找到这个 View 所属的 [Window]。
 *
 * 顺序：
 * 1. 沿 `parent` 爬到 `DecorView` —— 它持有 `mWindow`（Dialog 和 Activity 都适用）；
 * 2. 找不到就用 Activity 的 window 兜底。
 *
 * ⚠️ 用反射是因为 Android **没有公开 API** 从 View 拿 Window。
 * 拿不到就返回 `null`，调用方退化为"不拦截"（不会崩）。
 */
private fun View.ownerWindowOrNull(): Window? {
    windowOfDecorOrNull()?.let { return it }

    /* 兜底：沿 context 链找 Activity 的 window（非 Dialog 场景） */
    var context = this.context
    while (context is android.content.ContextWrapper) {
        if (context is Activity) return context.window
        context = context.baseContext
    }
    return null
}

/** 从 View 往上爬到 `DecorView`，它持有 `mWindow` */
private fun View.windowOfDecorOrNull(): Window? {
    var current: View? = this
    while (current != null) {
        if (current.javaClass.name.startsWith("com.android.internal.policy.DecorView")) {
            val field = runCatching {
                Class.forName("com.android.internal.policy.DecorView")
                    .getDeclaredField("mWindow")
                    .apply { isAccessible = true }
            }.getOrNull()
            val window = runCatching { field?.get(current) as? Window }.getOrNull()
            if (window != null) return window
        }
        current = current.parent as? View
    }
    return null
}
