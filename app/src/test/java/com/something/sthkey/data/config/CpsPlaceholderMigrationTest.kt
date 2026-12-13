package com.something.sthkey.data.config

import com.something.sthkey.domain.config.CPS_PLACEHOLDER
import com.something.sthkey.domain.config.CPS_PLACEHOLDER_MODE1
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **CPS 老字段 → 键位文字**的迁移（2026-12-12）。
 *
 * ============================================================
 * 背景
 * ============================================================
 * CPS 的四个字段（`mouseCpsEnabled` / `mouseCpsMode` /
 * `cpsTextTemplate` / `cpsTextTemplateMode1`）**已从数据模型删除**，
 * 能力改由键位文字里的占位符表达。
 *
 * 所以读老配置时要把它们翻译成文字：
 *
 * | 旧模式 | 迁移结果 |
 * |---|---|
 * | 1 | `鼠标键位文字` + 模板Mode1（默认 `(cps2)`） |
 * | 2 | 按 3 处理（模式 2 早被删掉） |
 * | 3 | `鼠标键位文字` + `\n` + 模板（默认 `CPS: (cps)`） |
 */
class CpsPlaceholderMigrationTest {

    private fun decode(json: String) = JsonConfigCodec.decode(JSONObject(json))

    private fun com.something.sthkey.domain.config.KeyStrokesConfig.labelOf(id: String): String =
        keyMappings.first { it.id == id }.displayText

    @Test
    fun `开关关着时 不迁移任何占位符`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": false,
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("开关关着，文字应原样保留", "LMB", config.labelOf("LMB"))
    }

    @Test
    fun `模式 1 迁移为 原文字加 (cps2)`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 1,
              "cpsTextTemplateMode1": "(cps2)",
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"},
                {"id":"RMB","inputKeyCodes":[273],"displayText":"RMB"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "模式 1：CPS 接在主文字后面",
            "LMB(cps2)",
            config.labelOf("LMB"),
        )
        assertEquals("RMB(cps2)", config.labelOf("RMB"))
    }

    @Test
    fun `模式 3 迁移为 原文字加转义换行加模板`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 3,
              "cpsTextTemplate": "CPS: (cps)",
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"},
                {"id":"RMB","inputKeyCodes":[273],"displayText":"RMB"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "模式 3：CPS 在键内第二行，用转义换行分开",
            "LMB\\nCPS: (cps)",
            config.labelOf("LMB"),
        )
    }

    @Test
    fun `模式 2 按模式 3 处理`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 2,
              "cpsTextTemplate": "CPS: (cps)",
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "模式 2 早就并进模式 3 了，要按 3 迁移，否则这批配置一个 CPS 都不显示",
            "LMB\\nCPS: (cps)",
            config.labelOf("LMB"),
        )
    }

    @Test
    fun `用户自定义的模板会被保留`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 3,
              "cpsTextTemplate": "(cps) CPS",
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "用户写的是后缀风格，迁移后也要保持后缀风格",
            "LMB\\n(cps) CPS",
            config.labelOf("LMB"),
        )
    }

    @Test
    fun `不给 WASD 补占位符`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 3,
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB"},
                {"id":"W","inputKeyCodes":[17],"displayText":"W"},
                {"id":"SPACE","inputKeyCodes":[57],"displayText":"SPACE"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "⚠️ W 不是 CPS 槽位（历史 bug：所有键都冒出 CPS）",
            "W",
            config.labelOf("W"),
        )
        assertEquals("SPACE 同理", "SPACE", config.labelOf("SPACE"))
    }

    @Test
    fun `文字里已有占位符时不重复迁移`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "mouseCpsEnabled": true, "mouseCpsMode": 3,
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB(cps)"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(
            "用户已经自己写了占位符，不要再加一个",
            "LMB(cps)",
            config.labelOf("LMB"),
        )
    }

    /**
     * 新配置（根本没有旧字段）：用户在文字里自己写占位符，
     * 应该**照样生效** —— 这是"删掉界面开关后能力不丢"的保证。
     */
    @Test
    fun `新配置手写占位符无需迁移`() {
        val config = decode(
            """
            {
              "id": "t", "name": "t", "styleId": "keyboard",
              "keyMappings": [
                {"id":"LMB","inputKeyCodes":[272],"displayText":"LMB\nCPS: (cps)"}
              ]
            }
            """.trimIndent(),
        )

        assertTrue(
            "文字里本来就有占位符",
            config.labelOf("LMB").contains(CPS_PLACEHOLDER),
        )
        assertTrue(
            "而且没有被迁移逻辑改动（不该多出第二个占位符）",
            !config.labelOf("LMB").contains(CPS_PLACEHOLDER_MODE1),
        )
    }
}
