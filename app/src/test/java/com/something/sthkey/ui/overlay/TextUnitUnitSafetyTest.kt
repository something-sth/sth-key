package com.something.sthkey.ui.overlay

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字描边相关组件对 **`TextUnit` 单位**的假设（2026-12-12 崩溃回归）。
 *
 * ============================================================
 * 为什么值得单独测
 * ============================================================
 * 用户实测：**点开编辑页直接崩溃**
 *
 * ```
 * java.lang.IllegalStateException: Only Sp can convert to Px
 * ```
 *
 * 根因：文字描边那条路要把字号/行高换算成像素喂给 `StaticLayout`，
 * 而 `TextUnit.toPx()` **只接受 Sp**。`TextStyle.lineHeight` 的默认值
 * 恰好是 `TextUnit.Unspecified`，`TextUnit.Em` 也不行 —— 两者都会抛。
 *
 * ⚠️ 崩在**绘制期**，堆栈全是混淆的 Framework 帧，完全指不到调用方；
 * 所以这里把"哪些单位能转 px"钉死，以后加字段时能立刻发现。
 */
class TextUnitUnitSafetyTest {

    /** 能安全 `toPx()` 的单位只有 Sp */
    private fun isSafeForToPx(unit: TextUnit): Boolean = unit.isSp

    @Test
    fun `Unspecified 不能直接转 px`() {
        assertFalse(
            "TextUnit.Unspecified 调 toPx() 会抛 Only Sp can convert to Px",
            isSafeForToPx(TextUnit.Unspecified),
        )
    }

    @Test
    fun `Em 不能直接转 px`() {
        assertFalse(
            "Em 单位同样会抛 Only Sp can convert to Px",
            isSafeForToPx(TextUnit(1.5f, TextUnitType.Em)),
        )
    }

    @Test
    fun `Sp 可以转 px`() {
        assertTrue(isSafeForToPx(TextUnit(14f, TextUnitType.Sp)))
    }

    @Test
    fun `默认 TextStyle 的 lineHeight 不是 Sp`() {
        /*
         * 这条是崩溃的**直接成因**：
         * `OutlinedVectorText` 传的是 `style.lineHeight`，而
         * `TextStyle.Default`（以及只设了 fontSize 的 TextStyle）的
         * lineHeight 是 Unspecified —— 不加判断就 toPx 必崩。
         */
        assertEquals(
            TextUnit.Unspecified,
            androidx.compose.ui.text.TextStyle.Default.lineHeight,
        )
        assertFalse(
            "Unspecified 不是 Sp，调用方必须先判断",
            androidx.compose.ui.text.TextStyle.Default.lineHeight.isSp,
        )
    }
}
