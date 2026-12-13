package com.something.sthkey.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.something.sthkey.core.prefs.AppPrefs

/**
 * 「显示设置项说明」开关的**全局可观察状态**（2026-12-12）。
 *
 * ============================================================
 * 为什么需要它，而不是各处直接读 `AppPrefs`
 * ============================================================
 * 用户在「设置 → 主题设置」里切换这个开关时，**已经在屏幕上的内容
 * 也要立刻变**。直接读 `AppPrefs` 只是一次性取值，切完必须退出重进
 * 才生效 —— 用户会以为"点了没用"。
 *
 * 所以这里用一个进程内的 `mutableStateOf`：
 * - 任何 `Composable` 读它都会订阅；
 * - 切换时立刻通知所有订阅者重组。
 *
 * ⚠️ 值本身仍以 `AppPrefs` 为准（唯一真源），这里只是**缓存 + 通知**：
 * 应用启动时 [load] 一次，切换时 [set] 同时写 prefs 与状态。
 */
object SettingSubtitlesVisibility {

    /**
     * 是否显示**解释性**副标题。
     *
     * ⚠️ 默认 `true`：新用户看得到说明；老用户自己去关。
     */
    var enabled by mutableStateOf(true)
        private set

    /** 应用启动时读一次（`AppPrefs` 初始化之后调用） */
    fun load(prefs: AppPrefs) {
        enabled = prefs.showSettingSubtitles
    }

    /** 用户切换开关：**同时**写 prefs 与内存状态 */
    fun set(prefs: AppPrefs, value: Boolean) {
        prefs.showSettingSubtitles = value
        enabled = value
    }
}
