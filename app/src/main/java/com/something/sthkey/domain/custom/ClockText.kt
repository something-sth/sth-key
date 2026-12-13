package com.something.sthkey.domain.custom

import java.util.Calendar

/**
 * **时间占位符**的解析与求值（2026-12-12）。
 *
 * ============================================================
 * 语法
 * ============================================================
 * ```
 * (HH)   → 时（24 小时制，补零：00..23）
 * (mm)   → 分（补零：00..59）
 * (ss)   → 秒（补零：00..59）
 * ```
 * 拆成三种而不是合并成一个 `(HH:mm:ss)`，是因为用户会想自定义排版：
 * ```
 * 当前时间 (HH):(mm):(ss)
 * (HH)时(mm)分
 * (mm):(ss)
 * ```
 * 这与 `(cps)` / `(fps)` 的设计一致 —— **占位符只负责数值，排版交给用户**。
 *
 * ============================================================
 * ⚠️ 为什么不做 12 小时制 `(hh)`
 * ============================================================
 * 只给 `(hh)` 而不给上午/下午标记的话，`(hh)` 会产生**歧义** ——
 * 1 点到底是凌晨还是下午？那就必须再配 `(a)` / `(A)` 这类标记，
 * 而游戏悬浮窗上基本没人这么显示时间。
 *
 * 结论：**只提供 24 小时制 `(HH)`**。真有 12 小时诉求时再一起加 `(hh)` + `(a)`，
 * 不能只加一半（那是"能用但会让人误解"的最差状态）。
 *
 * ============================================================
 * 与 [FpsText] 的关系
 * ============================================================
 * 两者是**独立的占位符体系**，可以在同一段文字里共存：
 * ```
 * (fps) FPS  (HH):(mm):(ss)
 * ```
 * 渲染顺序见 `CustomKeyGrid`：先 CPS → 再 FPS → 最后时间。
 * 每层只处理自己的占位符，处理不了的**原样留下**，所以顺序其实不影响结果。
 *
 * ⚠️ 容错：`(H)`、`(MM)`、`(SS)` 这类**大小写写错**的不匹配、不替换，
 * 原样留在文字里 —— 与 `FpsText` 的处理一致（写错了看得见，比整段消失好排查）。
 */
object ClockText {

    /**
     * 匹配一个完整的时间占位符。
     *
     * ⚠️ 严格区分大小写：`(HH)` 是时、`(hh)` **不是**（12 小时制未支持）。
     * 用 `RegexOption` 默认行为即可，不需要额外开关。
     */
    private val PLACEHOLDER = Regex("""\((HH|mm|ss)\)""")

    /**
     * 文本里是否含时间占位符。
     *
     * ⚠️ 用来决定**要不要按秒刷新** —— 没有时间占位符的配置
     * 完全不该因为秒针跳动而重组（见 `OverlayContent` 里的刷新驱动）。
     */
    fun hasPlaceholder(text: String): Boolean = PLACEHOLDER.containsMatchIn(text)

    /**
     * 把文本里的所有时间占位符换成当前时间。
     *
     * @param template 用户写的文字，例如 `当前时间 (HH):(mm):(ss)`
     * @param atMillis 用哪个时刻（**毫秒**）。默认取当前时间；
     *   测试里注入固定值，避免用例随真实时钟漂移。
     */
    fun render(template: String, atMillis: Long = System.currentTimeMillis()): String {
        if (!hasPlaceholder(template)) return template

        val calendar = Calendar.getInstance()
        calendar.timeInMillis = atMillis

        return PLACEHOLDER.replace(template) { match ->
            when (match.groupValues[1]) {
                /* ⚠️ 全部补零到两位：`9:5:3` 这种会跳宽度，悬浮窗上很难看 */
                "HH" -> pad(calendar.get(Calendar.HOUR_OF_DAY))
                "mm" -> pad(calendar.get(Calendar.MINUTE))
                "ss" -> pad(calendar.get(Calendar.SECOND))
                /* 不可达（正则已经限定过），防御性保留原文 */
                else -> match.value
            }
        }
    }

    /** 补零到两位（`Calendar` 给的是 0..23 / 0..59，不会超过两位） */
    private fun pad(value: Int): String = if (value < 10) "0$value" else value.toString()
}
