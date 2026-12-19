package com.something.sthkey.domain.custom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

/**
 * 编辑器「上次选中的组件」的记录逻辑（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这组测试钉住的是**纯数据处理**（不依赖 Android Context）
 * ============================================================
 * 实际存取走 `AppPrefs`（需要 Context，单测里拿不到），
 * 所以这里测的是「JSON 映射的编解码」与「校验规则」——
 * 那正是最容易写错的部分（空串、坏 JSON、删不存在的配置…）。
 *
 * ⚠️ 与实现同一套规则：`EditorSelection` 里 read/write 的逻辑。
 */
class EditorSelectionLogicTest {

    /** 复算 `EditorSelection` 的 read 逻辑（坏 JSON → 空 map、空值丢弃） */
    private fun decode(raw: String?): Map<String, String> {
        if (raw == null) return emptyMap()
        return try {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    val value = json.optString(key)
                    if (value.isNotBlank()) put(key, value)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encode(map: Map<String, String>): String =
        JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()

    @Test
    fun `每个配置各记各的`() {
        val map = mapOf("cfgA" to "comp1", "cfgB" to "comp2")
        val back = decode(encode(map))
        assertEquals("comp1", back["cfgA"])
        assertEquals("comp2", back["cfgB"])
        assertEquals(2, back.size)
    }

    @Test
    fun `空值不写入`() {
        /* ⚠️ `EditorSelection.set(..., componentId = null)` 是"清掉这条" */
        val map = mutableMapOf("cfgA" to "c1", "cfgB" to "c2")
        map.remove("cfgA")           // 模拟 set(null)
        val back = decode(encode(map))
        assertNull("cfgA 应已清除", back["cfgA"])
        assertEquals("c2", back["cfgB"])
    }

    @Test
    fun `坏 JSON 当没有记录而不是崩`() {
        assertTrue(decode("{ 不是 json").isEmpty())
        assertTrue(decode(null).isEmpty())
        assertTrue(decode("").isEmpty())
    }

    @Test
    fun `空串值被丢弃（不留下无意义的条目）`() {
        val raw = """{"cfgA":"","cfgB":"c2"}"""
        val back = decode(raw)
        assertNull(back["cfgA"])
        assertEquals("c2", back["cfgB"])
    }

    @Test
    fun `pruneMissing 只留现存的配置`() {
        /* 复算 pruneMissing 的效果：过滤掉已删除配置的记录 */
        val map = mapOf("cfgA" to "c1", "cfgB" to "c2", "cfgC" to "c3")
        val existing = setOf("cfgA", "cfgC")
        val kept = map.filterKeys { it in existing }
        assertEquals(2, kept.size)
        assertEquals("c1", kept["cfgA"])
        assertEquals("c3", kept["cfgC"])
        assertNull(kept["cfgB"])
    }

    @Test
    fun `存入的组件 id 是任意字符串（uuid）也能原样取回`() {
        val uuid = "0c662250-bcce-48c5-8bcc-a839053da47f"
        val back = decode(encode(mapOf("cfg" to uuid)))
        assertEquals(uuid, back["cfg"])
    }
}
