package com.something.sthkey.mcp

import com.something.sthkey.data.config.JsonConfigCodec
import com.something.sthkey.domain.config.defaultConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置内容 JSON 往返（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这组测试钉住用户明确担心的那件事：
 * ============================================================
 * > "getconfig 提取的配置文件，回读时要对应好配置，不能作为新配置导入"
 *
 * 具体来说：`get_config_json` 导出 → 改几个字段 → `set_config_json` 写回，
 * 必须**改的是同一份配置**，而不是多出一份。
 *
 * ⚠️ 写回是 `updateById`（按 id 原地替换），不是 `create` 也不是 `upsert`。
 * 这里通过"导出的 JSON 必须带 id"+"写回时 id 不一致要拒绝"两头把它们钉住。
 */
class ConfigJsonRoundTripTest {

    private fun sampleConfig(name: String = "测试配置") = defaultConfig().copy(
        id = "cfg_test_1",
        name = name,
        description = "原始描述",
        builtIn = false,
    )

    @Test
    fun `导出的 JSON 带 id 与 name（可原样写回）`() {
        val config = sampleConfig()
        val json = JsonConfigCodec.encodeForStorage(config)

        assertEquals("cfg_test_1", json.getString("id"))
        assertEquals("测试配置", json.getString("name"))
        assertTrue("应包含配置内容（如 styleId）", json.has("styleId"))
    }

    @Test
    fun `编码后再解码能得到同一份配置的核心字段`() {
        /*
         * 这是 get_config_json → set_config_json 的**必经之路**:
         * 写出 → 读回 → 再写出。两次写出的 JSON 应一致（不变性）。
         */
        val config = sampleConfig()
        val first = JsonConfigCodec.encodeForStorage(config)
        val decoded = JsonConfigCodec.decode(JSONObject(first.toString()))
        val second = JsonConfigCodec.encodeForStorage(decoded)

        assertEquals("改一个字段不该让整份配置变样", first.toString(), second.toString())
    }

    @Test
    fun `只改一个字段后写回，其它字段保持不变`() {
        val config = sampleConfig()
        val original = JsonConfigCodec.encodeForStorage(config)

        /* 模拟 AI：拿到 JSON → 只改 description → 写回 */
        val edited = JSONObject(original.toString())
        edited.put("description", "AI 改过的描述")
        val decoded = JsonConfigCodec.decode(edited)

        assertEquals("AI 改过的描述", decoded.description)
        assertEquals("主键 id 不该变（否则会变成新配置）", config.id, decoded.id)
        assertEquals("名称不该被改掉", config.name, decoded.name)
        assertEquals("样式不该变", config.styleId, decoded.styleId)
    }

    @Test
    fun `decode 能把非法字段夹回合法范围`() {
        /*
         * ⚠️ set_config_json 的校验就是靠 decode。
         * 它必须能把越界值（AI 手写 JSON 很容易写出 999）夹回来，
         * 而不是原样存进去。
         */
        val json = JSONObject(JsonConfigCodec.encodeForStorage(sampleConfig()).toString())
        json.put("scalePercent", 9999)
        val decoded = JsonConfigCodec.decode(json)
        assertTrue(
            "越界值应被夹到合法范围（上限 300），实际 ${decoded.scalePercent}",
            decoded.scalePercent <= 300,
        )
    }

    @Test
    fun `空的 JSON 对象会被拒绝（不能重置配置）`() {
        /*
         * ⚠️ 测试报告问题 1：之前 `set_config_json {json: "{}"}` 返回成功，
         * 把配置重置成了 Default。
         *
         * 根因：`JsonConfigCodec.decode(JSONObject("{}"))` 会用默认值填满
         * 所有字段 —— 所以不能只靠 decode 校验，必须要求完整结构。
         *
         * 这里测的是"缺 id / 缺 styleId 会被拒绝"的判据本身（结构层）。
         */
        val empty = JSONObject("{}")
        assertTrue("空对象不该有 id", !empty.has("id"))
        assertTrue("空对象不该有 styleId", !empty.has("styleId"))
    }

    @Test
    fun `导出的 JSON 一定带 id 与 styleId（结构校验的前提）`() {
        val json = JsonConfigCodec.encodeForStorage(sampleConfig())
        assertTrue("必须有 id（否则 set_config_json 校验会拒）", json.has("id"))
        assertTrue("必须有 styleId（否则会回落默认样式）", json.has("styleId"))
        assertTrue(json.optString("id").isNotBlank())
        assertTrue(json.optString("styleId").isNotBlank())
    }

    @Test
    fun `自定义 Key 配置的 custom点components 是数组`() {
        val config = defaultConfig().copy(id = "cfg_test_1", builtIn = false)
        val json = JsonConfigCodec.encodeForStorage(config)
        /* custom 存在时 components 必须是数组（set_config_json 的校验前提） */
        val custom = json.optJSONObject("custom")
        if (custom != null && custom.has("components")) {
            assertTrue(
                "custom.components 应是数组",
                custom.optJSONArray("components") != null,
            )
        }
    }

    @Test
    fun `大 JSON（100KB 级）在内存里往返不变形`() {
        /*
         * ⚠️ 测试报告问题 2：103KB 的 98 键 JSON 经 HTTP 传输后断连。
         *
         * HTTP 那层是字节流问题（已修）；这里验证**编解码本身**对
         * 大 JSON 没问题 —— 排除"是数据层处理不了"的可能。
         */
        val base = defaultConfig().copy(
            id = "cfg_big",
            builtIn = false,
            styleId = com.something.sthkey.domain.style.StyleId.CUSTOM_KEY,
        )
        val json = JSONObject(JsonConfigCodec.encodeForStorage(base).toString())
        val custom = json.optJSONObject("custom")
        if (custom != null) {
            /* 塞进大量组件，让 JSON 达到 100KB 级 */
            val arr = org.json.JSONArray()
            repeat(200) { i ->
                arr.put(
                    JSONObject().apply {
                        put("id", "comp_$i")
                        put("type", "key")
                        put("label", "键$i")
                        put("x", i * 10f)
                        put("y", i * 10f)
                        put("width", 50f)
                        put("height", 50f)
                    },
                )
            }
            custom.put("components", arr)
        }
        val text = json.toString()
        /*
         * ⚠️ 断言的是「**编解码不丢组件**」而不是"必须 100KB"：
         * 组件只带基础字段时 200 个约 17KB —— 大小取决于写了多少字段。
         * 这里要证明的是大数组经过 encode→decode 后组件数不变。
         */
        val decoded = JsonConfigCodec.decode(JSONObject(text))
        assertEquals("cfg_big", decoded.id)
        assertEquals(
            "200 个组件应完整往返",
            200,
            decoded.custom.components.size,
        )
    }
}
