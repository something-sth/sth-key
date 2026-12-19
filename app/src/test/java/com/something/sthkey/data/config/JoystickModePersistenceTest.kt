package com.something.sthkey.data.config

import com.something.sthkey.domain.config.JoystickStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摇杆「显示方式」的持久化（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这组测试钉住的是用户报的 bug：
 * ============================================================
 * > "每次重进软件，摇杆手感都被重置为平滑"
 *
 * 「平滑 / 精准」这个分段按钮的**存法**是 `smoothingMs`：
 * - `> 0` → 平滑
 * - `== 0` → 精准
 *
 * 如果编解码往返把 `0` 读丢了（读成默认值 60），就会出现
 * "明明选了精准，重启后变成平滑"。
 *
 * ⚠️ 为什么这里值得有测试：`0` 是个**合法的特殊值**（表示"精准"），
 * 而 `optDouble` 的默认值语义很容易把 `0` 误当"没写"。
 */
class JoystickModePersistenceTest {

    private fun roundTrip(style: JoystickStyle): JoystickStyle {
        val json = JsonConfigCodec.encodeJoystick(style)
        return JsonConfigCodec.decodeJoystick(json)
    }

    @Test
    fun `精准模式（smoothingMs = 0）往返后仍是精准`() {
        val expert = JoystickStyle(smoothingMs = 0f)
        val back = roundTrip(expert)
        assertEquals(
            "精准模式存下去必须读回 0，不能变成默认的 60（平滑）",
            0f,
            back.smoothingMs,
            1e-3f,
        )
    }

    @Test
    fun `平滑模式往返后仍是平滑`() {
        val smooth = JoystickStyle(smoothingMs = 60f)
        val back = roundTrip(smooth)
        assertEquals(60f, back.smoothingMs, 1e-3f)
    }

    @Test
    fun `平滑时间任意值都能往返`() {
        for (ms in listOf(10f, 40f, 60f, 150f, 300f)) {
            val back = roundTrip(JoystickStyle(smoothingMs = ms))
            assertEquals("ms=$ms 往返不应被篡改", ms, back.smoothingMs, 1e-3f)
        }
    }

    @Test
    fun `缺字段时用默认值（平滑 60）`() {
        val json = JsonConfigCodec.encodeJoystick(JoystickStyle())
        json.remove("smoothingMs")
        val back = JsonConfigCodec.decodeJoystick(json)
        assertEquals(
            "老配置没有 smoothingMs 时应当退回默认值 60（平滑）",
            60f,
            back.smoothingMs,
            1e-3f,
        )
    }

    @Test
    fun `越界的平滑时间被夹到合法范围`() {
        /* ⚠️ 手改 JSON 塞进 999 也不该让弹簧公式发疯 */
        val json = JsonConfigCodec.encodeJoystick(JoystickStyle())
        json.put("smoothingMs", 9999.0)
        val back = JsonConfigCodec.decodeJoystick(json)
        assertTrue("应被夹到 300 以内，实际 ${back.smoothingMs}", back.smoothingMs <= 300f)
    }
}
