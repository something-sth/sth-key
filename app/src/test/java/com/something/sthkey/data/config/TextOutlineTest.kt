package com.something.sthkey.data.config

import com.something.sthkey.domain.config.ColorSet
import com.something.sthkey.domain.config.Opacity
import com.something.sthkey.domain.config.TextOutline
import com.something.sthkey.domain.style.KeyStyleResolver
import com.something.sthkey.domain.config.KeyStrokesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字描边（2026-12-12）：数据默认值、编解码、与键帽描边的**互不干扰**。
 *
 * ============================================================
 * 为什么这几条值得钉住
 * ============================================================
 * 1. **默认颜色取键帽色**（不是文字色）—— 这是用户明确指出的"人性化设计"：
 *    描边贴着文字，用键帽底色才拉得出对比。写成文字色等于没描边。
 * 2. **两个开关互相独立** —— 键帽描边开着不能顺带把文字描边也打开，
 *    反之亦然。合在一起的表现是"我只想要一个，结果两个都出来了"。
 * 3. **老配置零变化** —— 新字段缺失时必须保持"关闭"，否则升级后
 *    所有用户的键面文字都会突然多一圈边。
 */
class TextOutlineTest {

    /* ============================================================
     * 默认值
     * ============================================================ */

    @Test
    fun `默认关闭 老配置视觉零变化`() {
        assertFalse("文字描边默认必须关闭", TextOutline().enabled)
        assertEquals("默认宽度", 1f, TextOutline().width, 0.001f)

        val config = KeyStrokesConfig(id = "t", name = "t")
        assertFalse(config.textOutline.enabled)
        assertEquals(
            "未启用时解析出的宽度是 0（调用方据此不画）",
            0f,
            KeyStyleResolver.textOutlineWidth(config),
            0.001f,
        )
    }

    @Test
    fun `默认颜色取键帽色而不是文字色`() {
        val defaults = ColorSet()
        assertEquals("未按下", defaults.keyUp, defaults.textOutlineUp)
        assertEquals("按下", defaults.keyDown, defaults.textOutlineDown)
        assertTrue(
            "默认值必须与文字色不同 —— 否则描边和字同色，看不见",
            defaults.textOutlineUp != defaults.textUp,
        )
    }

    /* ============================================================
     * 与键帽描边互相独立
     * ============================================================ */

    @Test
    fun `两个描边开关互不影响`() {
        val onlyKey = KeyStrokesConfig(
            id = "t",
            name = "t",
            outline = com.something.sthkey.domain.config.KeyOutline(enabled = true, width = 3f),
        )
        assertTrue(KeyStyleResolver.outlineWidth(onlyKey) > 0f)
        assertEquals(
            "只开键帽描边时，文字描边宽度必须是 0",
            0f,
            KeyStyleResolver.textOutlineWidth(onlyKey),
            0.001f,
        )

        val onlyText = KeyStrokesConfig(
            id = "t",
            name = "t",
            textOutline = TextOutline(enabled = true, width = 3f),
        )
        assertEquals(
            "只开文字描边时，键帽描边宽度必须是 0",
            0f,
            KeyStyleResolver.outlineWidth(onlyText),
            0.001f,
        )
        assertEquals(3f, KeyStyleResolver.textOutlineWidth(onlyText), 0.001f)
    }

    @Test
    fun `宽度被夹到合法区间`() {
        val tooWide = KeyStrokesConfig(id = "t", name = "t", textOutline = TextOutline(enabled = true, width = 99f))
        assertEquals(
            TextOutline.WIDTH_MAX,
            KeyStyleResolver.textOutlineWidth(tooWide),
            0.001f,
        )
        val negative = KeyStrokesConfig(id = "t", name = "t", textOutline = TextOutline(enabled = true, width = -5f))
        assertEquals(
            TextOutline.WIDTH_MIN,
            KeyStyleResolver.textOutlineWidth(negative),
            0.001f,
        )
    }

    /* ============================================================
     * 颜色与 alpha
     * ============================================================ */

    @Test
    fun `颜色按状态取 不透明度单独合成 alpha`() {
        val config = KeyStrokesConfig(
            id = "t",
            name = "t",
            colors = ColorSet(textOutlineUp = 0x112233, textOutlineDown = 0x445566),
            opacity = Opacity(textOutlineUp = 0, textOutlineDown = 100),
        )
        assertEquals(
            "0% 不透明度 = 全透明（alpha 位为 0）",
            0,
            KeyStyleResolver.textOutlineColor(config, pressed = false) ushr 24,
        )
        assertEquals(
            "按下态 100% = 不透明",
            0xFF,
            KeyStyleResolver.textOutlineColor(config, pressed = true) ushr 24,
        )
        assertEquals(
            "RGB 部分必须是配置里的颜色",
            0x445566,
            KeyStyleResolver.textOutlineColor(config, pressed = true) and 0xFFFFFF,
        )
    }

    /* ============================================================
     * 编解码
     * ============================================================ */

    @Test
    fun `文字描边字段能存能读`() {
        val original = KeyStrokesConfig(
            id = "t",
            name = "t",
            textOutline = TextOutline(enabled = true, width = 2.5f),
            colors = ColorSet(textOutlineUp = 0xAABBCC, textOutlineDown = 0xDDEEFF),
            opacity = Opacity(textOutlineUp = 30, textOutlineDown = 80),
        )
        val json = JsonConfigCodec.encode(original)
        val decoded = JsonConfigCodec.decode(json)

        assertTrue(decoded.textOutline.enabled)
        assertEquals(2.5f, decoded.textOutline.width, 0.001f)
        assertEquals(0xAABBCC, decoded.colors.textOutlineUp)
        assertEquals(0xDDEEFF, decoded.colors.textOutlineDown)
        assertEquals(30, decoded.opacity.textOutlineUp)
        assertEquals(80, decoded.opacity.textOutlineDown)
    }

    @Test
    fun `老配置没有文字描边字段时保持关闭且颜色跟随键帽色`() {
        val legacy = org.json.JSONObject().apply {
            put("version", 1)
            put("id", "legacy")
            put("name", "legacy")
            put("styleId", "keystrokes")
            put(
                "colors",
                org.json.JSONObject().apply {
                    put("keyUp", 0x123456)
                    put("keyDown", 0x654321)
                    put("textUp", 0xFFFFFF)
                    put("textDown", 0x000000)
                },
            )
        }
        val decoded = JsonConfigCodec.decode(legacy)

        assertFalse("老配置不该凭空开启文字描边", decoded.textOutline.enabled)
        assertEquals(
            "缺失的文字描边色要跟随键帽色",
            0x123456,
            decoded.colors.textOutlineUp,
        )
        assertEquals(0x654321, decoded.colors.textOutlineDown)
    }
}
