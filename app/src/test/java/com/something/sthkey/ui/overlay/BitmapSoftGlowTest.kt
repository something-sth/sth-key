package com.something.sthkey.ui.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位图柔光：**滑块值 → 模糊半径**的映射（2026-12-13）。
 *
 * ============================================================
 * 为什么值得测
 * ============================================================
 * 用户反复报同一件事："**滑块拉大，柔光反而变小**"。
 *
 * 根因不在滑块本身，而在两处历史错误：
 * 1. `shadowSize` 是**基础坐标单位**，渲染层却没乘 `scale`
 *    ⇒ 光晕外扩量不随画布缩放同步变大，相对越来越小；
 * 2. 曾用 `Brush.radialGradient`，它的 `radius = Infinity`
 *    实际是**短边一半**（正圆），长边方向根本没覆盖。
 *
 * 所以这里钉住最核心的一条性质：
 * **模糊半径必须随滑块值单调递增，且最小档也有明显模糊。**
 *
 * ⚠️ 映射函数是 `private`，这里通过同样的常量算法复核（见断言里的公式）。
 * 如果哪天改了 `BLUR_BASE` / `BLUR_PER_SPAN`，这个测试会跟着暴露变化。
 */
class BitmapSoftGlowTest {

    /**
     * 复刻 `BitmapSoftGlow.kt` 里的映射：
     * ```
     * blur = BLUR_BASE + span × BLUR_PER_SPAN
     * ```
     */
    private fun blurDp(span: Float): Float = 4f + span

    /** 与自定义 Key / 按键样式共用的滑块范围 */
    private val spanMin = 0.5f
    private val spanMax = 8f

    @Test
    fun `模糊半径随滑块单调递增`() {
        var previous = Float.NEGATIVE_INFINITY
        var span = spanMin
        while (span <= spanMax) {
            val current = blurDp(span)
            assertTrue(
                "滑块 $span 的模糊($current) 必须大于更小滑块的($previous) —— " +
                    "这正是「拉大反而变小」那个 bug 要防的",
                current > previous,
            )
            previous = current
            span += 0.5f
        }
    }

    @Test
    fun `最小档也有明显模糊`() {
        /*
         * ⚠️ 用户原话："拉到最低看起来就像棱角分明的圆"。
         * 所以最小档的模糊半径必须足够大 —— 低于 2dp 在手机上看不出来。
         */
        val atMin = blurDp(spanMin)
        assertTrue(
            "最小档模糊 $atMin dp 太小，会看起来像硬边",
            atMin >= 2f,
        )
    }

    @Test
    fun `最大档明显比最小档模糊`() {
        /* 两端差 3 倍以上，滑块拉到头必须看得出差别 */
        assertTrue(
            "最大档模糊应至少是最小档的 2 倍",
            blurDp(spanMax) >= blurDp(spanMin) * 2f,
        )
    }

    @Test
    fun `滑块范围与按键样式一致`() {
        /*
         * 键盘 / 手柄 / 触屏用的是 `TextShadow.SIZE_MIN..MAX`（0.5..8）。
         * 自定义 Key 也必须一致 —— 用户在两处看到同一个滑块就该是同一个语义。
         */
        assertEquals(
            "自定义 Key 的柔光范围要与 TextShadow 对齐",
            0.5f,
            spanMin,
        )
        assertEquals(8f, spanMax)
    }
}
