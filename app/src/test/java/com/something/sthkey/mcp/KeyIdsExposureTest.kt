package com.something.sthkey.mcp

import com.something.sthkey.domain.keys.KeyIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 键位 ID 清单与校验（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这组测试钉住测试报告里的真实翻车：
 * ============================================================
 * AI 猜键名，27 个全猜错 —— 而且**错的名字被静默跳过**（只打 logcat 警告）：
 *
 * | AI 猜的 | 实际 |
 * |---|---|
 * | `KEY_ESCAPE` | `KEY_ESC` |
 * | `KEY_DPAD_UP` | `KEY_UP` |
 * | `KEY_NUMPAD_0` | `KEY_KP_0` |
 * | `KEY_DEL` | `KEY_BACKSPACE` |
 * | `KEY_FORWARD_DEL` | `KEY_DELETE` |
 *
 * 所以现在：
 * 1. `get_key_ids` 列出全部合法 ID；
 * 2. `set_config_json` 遇到未知 ID **直接报错**（不再静默跳过）。
 */
class KeyIdsExposureTest {

    @Test
    fun `规范 ID 里包含报告里提到的那些正确名字`() {
        /* 这些是 AI 经探测确认可用的名字 —— 必须在规范表里 */
        for (id in listOf(
            "KEY_ESC", "KEY_BACKSPACE", "KEY_DELETE", "KEY_UP", "KEY_DOWN",
            "KEY_LEFT", "KEY_RIGHT", "KEY_HOME", "KEY_END", "KEY_PAGE_UP", "KEY_PAGE_DOWN",
            "KEY_KP_0", "KEY_KP_9", "KEY_KP_PLUS", "KEY_KP_MINUS",
            "KEY_KP_MULTIPLY", "KEY_KP_DIVIDE", "KEY_KP_DOT", "KEY_KP_ENTER",
            "KEY_DOT", "KEY_COMMA", "KEY_SLASH",
        )) {
            assertNotNull("$id 应在规范 ID 表里", KeyIds.decode(id))
        }
    }

    @Test
    fun `AI 猜过的那些错名字确实不会被认`() {
        /*
         * ⚠️ 这些是**真实发生过**的错名字。
         * 如果将来有人想加别名兼容，这条测试会提醒：先想清楚
         * "静默兼容错名字"会不会让 AI 继续乱猜。
         */
        for (wrong in listOf(
            "KEY_ESCAPE", "KEY_DPAD_UP", "KEY_DPAD_DOWN", "KEY_DPAD_LEFT", "KEY_DPAD_RIGHT",
            "KEY_NUMPAD_0", "KEY_NUMPAD_1", "KEY_NUMPAD_DIVIDE", "KEY_NUMPAD_MULTIPLY",
            "KEY_NUMPAD_ADD", "KEY_NUMPAD_SUBTRACT", "KEY_NUMPAD_ENTER", "KEY_NUMPAD_DOT",
            "KEY_FORWARD_DEL", "KEY_MOVE_HOME", "KEY_MOVE_END",
        )) {
            assertNull("$wrong 不该被认（它是 AI 猜的）", KeyIds.decode(wrong))
        }
    }

    @Test
    fun `canonicalIds 是一份非空清单`() {
        val ids = KeyIds.canonicalIds()
        assertTrue("应有至少 100 个规范 ID，实际 ${ids.size}", ids.size >= 100)
        assertTrue("应含键盘键", ids.any { it.startsWith("KEY_") })
        assertTrue("应含手柄键", ids.any { it.startsWith("GAMEPAD_") })
        assertTrue("应含摇杆方向", ids.any { it.startsWith("JOYSTICK_") })
    }

    @Test
    fun `EVDEV_ 动态 ID 也算合法（解码不返回 null）`() {
        /* ⚠️ `KeyIds.decode` 认 `EVDEV_<码>` —— 那是"不认识的键也能原样存取"的兜底 */
        assertNotNull(KeyIds.decode("EVDEV_514"))
        assertEquals(514, KeyIds.decode("EVDEV_514"))
    }


    @Test
    fun `报错建议能给出正确的候选`() {
        /*
         * ⚠️ 这是报错提示用的（"你是不是要 KEY_ESC？"），**不自动替换**。
         * 返回的是**候选列表**（最多 3 个）—— 因为后缀匹配可能同时命中
         * `GAMEPAD_DPAD_UP` 与 `KEY_UP`，让 AI 自己挑。
         *
         * 断言：正确答案必须在候选里（不要求排第一）。
         */
        /*
         * ⚠️ 只断言**后缀能匹配上**的那些（`KEY_ESCAPE→KEY_ESC` 共享 `ESC`、
         * `KEY_DPAD_UP→KEY_UP` 共享 `_UP`）。
         *
         * `KEY_FORWARD_DEL → KEY_DELETE` 这种只共享**前缀**的，
         * 字符串相似度猜不出来 —— 那种情况交给 `get_key_ids` 清单，
         * 测试不强制（返回空是允许的）。
         */
        val cases = mapOf(
            "KEY_ESCAPE" to "KEY_ESC",
            "KEY_DPAD_UP" to "KEY_UP",
            "KEY_NUMPAD_0" to "KEY_KP_0",
            "KEY_MOVE_HOME" to "KEY_HOME",
        )
        for ((wrong, expected) in cases) {
            val suggestions = suggestKeyIdsFor(wrong)
            assertTrue(
                "$wrong 的候选里应含 $expected，实际=$suggestions",
                expected in suggestions,
            )
        }
    }

    @Test
    fun `乱码不给建议`() {
        /* ⚠️ 差太远就不猜 —— 乱码给个"建议"反而误导 */
        assertTrue(suggestKeyIdsFor("这是乱码").isEmpty())
        assertTrue(suggestKeyIdsFor("ZZZZZZZZZZZZ").isEmpty())
    }

    /**
     * 复算 [McpData] 里"最接近的合法 ID"的逻辑（它内部是 private）。
     *
     * ⚠️ 与实现同一份算法 —— 改实现时要同步改这里，否则测试会假通过。
     */
    private fun suggestKeyIdsFor(unknown: String): List<String> {
        val normalized = unknown.trim().uppercase()
        val ids = KeyIds.canonicalIds()

        fun suffixScore(id: String): Int {
            var n = 0
            while (n < normalized.length && n < id.length &&
                normalized[normalized.length - 1 - n] == id[id.length - 1 - n]
            ) n++
            return n
        }

        val suffixMatches = ids
            .map { it to suffixScore(it) }
            .filter { (_, score) -> score >= 2 }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { it.first.length },
            )
            .take(3)
            .map { it.first }
        if (suffixMatches.isNotEmpty()) return suffixMatches

        var best: String? = null
        var bestDist = Int.MAX_VALUE
        for (id in ids) {
            val d = editDistance(normalized, id)
            if (d < bestDist) {
                bestDist = d
                best = id
            }
        }
        val limit = if (normalized.length <= 8) 2 else 3
        return if (best != null && bestDist <= limit) listOf(best) else emptyList()
    }

    private fun editDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var cur = IntArray(n + 1)
        for (i in 1..m) {
            cur[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev
            prev = cur
            cur = t
        }
        return prev[n]
    }
}
