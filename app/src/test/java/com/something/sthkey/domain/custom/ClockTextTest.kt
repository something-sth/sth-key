package com.something.sthkey.domain.custom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * **时间占位符** `(HH)` / `(mm)` / `(ss)`（2026-12-12）。
 *
 * ============================================================
 * 语法
 * ============================================================
 * | 写法 | 结果 |
 * |---|---|
 * | `(HH)` | 时，24 小时制、补零 |
 * | `(mm)` | 分，补零 |
 * | `(ss)` | 秒，补零 |
 *
 * 拆成三种而不是合并成一个，是为了让用户自由排版：
 * `当前时间 (HH):(mm):(ss)`、`(HH)时(mm)分`、`(mm):(ss)` 都能写。
 *
 * ⚠️ **不支持 12 小时制 `(hh)`** —— 只给 `(hh)` 不给上午/下午标记会产生
 * 歧义（1 点是凌晨还是下午），所以宁可只提供 24 小时制 `(HH)`。
 */
class ClockTextTest {

    /** 造一个确定的时刻：2026-12-12 09:05:03 */
    private fun at(hour: Int, minute: Int, second: Int): Long =
        Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 12, hour, minute, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `三个占位符能拼出完整时间`() {
        assertEquals(
            "当前时间 09:05:03",
            ClockText.render("当前时间 (HH):(mm):(ss)", at(9, 5, 3)),
        )
    }

    @Test
    fun `补零到两位`() {
        /*
         * ⚠️ 不补零会跳宽度：`9:5:3` → `10:15:30` 时整个键面文字在抖，
         * 悬浮窗上很难看。所以个位数必须补零。
         */
        assertEquals("09", ClockText.render("(HH)", at(9, 0, 0)))
        assertEquals("05", ClockText.render("(mm)", at(0, 5, 0)))
        assertEquals("03", ClockText.render("(ss)", at(0, 0, 3)))
    }

    @Test
    fun `边界值`() {
        assertEquals("00:00:00", ClockText.render("(HH):(mm):(ss)", at(0, 0, 0)))
        assertEquals("23:59:59", ClockText.render("(HH):(mm):(ss)", at(23, 59, 59)))
    }

    @Test
    fun `可以只用其中一个`() {
        assertEquals("12:05", ClockText.render("(mm):(ss)", at(7, 12, 5)))
    }

    @Test
    fun `占位符周围的自定义文字保留`() {
        assertEquals(
            "现在 09 点",
            ClockText.render("现在 (HH) 点", at(9, 0, 0)),
        )
    }

    @Test
    fun `没有占位符时原样返回`() {
        assertEquals("LMB", ClockText.render("LMB", at(9, 5, 3)))
        assertEquals("CPS: 3", ClockText.render("CPS: 3", at(9, 5, 3)))
    }

    @Test
    fun `大小写写错不替换`() {
        /*
         * ⚠️ `(hh)` 是 12 小时制，**没有实现**（只给 hh 不给上午/下午会产生歧义）。
         * 写错了一律**原样保留** —— 让用户看得见，比"整段消失"好排查。
         */
        assertEquals("(hh)", ClockText.render("(hh)", at(9, 5, 3)))
        assertEquals("(MM)", ClockText.render("(MM)", at(9, 5, 3)))
        assertEquals("(SS)", ClockText.render("(SS)", at(9, 5, 3)))
    }

    @Test
    fun `hasPlaceholder 判据正确`() {
        assertTrue("(HH) 算", ClockText.hasPlaceholder("(HH)"))
        assertTrue("(mm) 算", ClockText.hasPlaceholder("(mm)"))
        assertTrue("(ss) 算", ClockText.hasPlaceholder("(ss)"))
        assertTrue("混在文字里也算", ClockText.hasPlaceholder("time (HH):(mm)"))

        assertFalse("没有占位符不算", ClockText.hasPlaceholder("LMB"))
        assertFalse("(hh) 不算（不支持）", ClockText.hasPlaceholder("(hh)"))
        assertFalse("(cps) 不算", ClockText.hasPlaceholder("(cps)"))
        assertFalse("(fps) 不算", ClockText.hasPlaceholder("(fps)"))
    }

    @Test
    fun `可以与 CPS 和 FPS 占位符共存`() {
        /*
         * ⚠️ 三层占位符各自独立，渲染顺序不影响结果：
         * 每层只认自己的、认不出的原样留下。
         * 这个用例钉住"时间占位符不会碰坏别的占位符"。
         */
        assertEquals(
            "LMB(cps) 60FPS 09:05",
            ClockText.render("LMB(cps) 60FPS (HH):(mm)", at(9, 5, 3)),
        )
    }

    @Test
    fun `重复的占位符都替换`() {
        assertEquals(
            "09 / 09",
            ClockText.render("(HH) / (HH)", at(9, 5, 3)),
        )
    }

    /**
     * **预览用的固定时刻**必须是 `12:34:56`。
     *
     * ⚠️ 与 `(fps)` 预览固定 120 同一思路：**预览静态、实际动态**。
     * 秒针在预览里跳没有意义，还会让画布每秒重排。
     *
     * ⚠️ 三位各不相同是有意的 —— 用户一眼就能看出
     * `(HH)` / `(mm)` / `(ss)` 分别对应文字里的哪个位置。
     */
    @Test
    fun `预览固定时刻是 12 34 56`() {
        assertEquals(
            "12:34:56",
            ClockText.render(
                "(HH):(mm):(ss)",
                com.something.sthkey.ui.overlay.CLOCK_PREVIEW_MILLIS,
            ),
        )
    }
}
