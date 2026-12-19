package com.something.sthkey.data.config

import com.something.sthkey.domain.custom.CustomLayoutSettings
import com.something.sthkey.domain.custom.JoystickComponent
import com.something.sthkey.domain.custom.JoystickFollowMode
import com.something.sthkey.domain.custom.JoystickSource
import com.something.sthkey.domain.config.TouchStickFeel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 自定义 Key 触屏摇杆的「常规 / 平滑」模式持久化（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 用户报的 bug：
 * ============================================================
 * > "自定义 key 的触屏摇杆组件，设置为常规后保存退出软件，重新又变为平滑"
 *
 * 模式存在 `touchFeel.mode`（[JoystickFollowMode]）。如果编解码往返
 * 把它读丢，重启后就会回到默认的 `SMOOTH`。
 */
class TouchJoystickModePersistenceTest {

    private fun roundTrip(component: JoystickComponent): JoystickComponent {
        val encoded = CustomLayoutCodec.encode(
            CustomLayoutSettings(components = listOf(component)),
        )
        val decoded = CustomLayoutCodec.decode(encoded)
        return decoded.components.first() as JoystickComponent
    }

    private fun touchComponent(mode: JoystickFollowMode) = JoystickComponent(
        id = "touch_stick_1",
        x = 0f,
        y = 0f,
        width = 100f,
        height = 100f,
        source = JoystickSource.TOUCH,
        touchFeel = TouchStickFeel(mode = mode),
    )

    @Test
    fun `常规模式往返后仍是常规`() {
        val back = roundTrip(touchComponent(JoystickFollowMode.REGULAR))
        assertEquals(
            "常规模式存下去必须读回 REGULAR，不能退回默认的 SMOOTH",
            JoystickFollowMode.REGULAR,
            back.touchFeel.mode,
        )
    }

    @Test
    fun `平滑模式往返后仍是平滑`() {
        val back = roundTrip(touchComponent(JoystickFollowMode.SMOOTH))
        assertEquals(JoystickFollowMode.SMOOTH, back.touchFeel.mode)
    }

    @Test
    fun `常规模式的 durationMs 也一起往返`() {
        val comp = touchComponent(JoystickFollowMode.REGULAR).copy(
            touchFeel = TouchStickFeel(mode = JoystickFollowMode.REGULAR, durationMs = 77f),
        )
        val back = roundTrip(comp)
        assertEquals(77f, back.touchFeel.durationMs, 1e-3f)
    }

    @Test
    fun `键盘摇杆的模式同样往返`() {
        val comp = JoystickComponent(
            id = "kb_stick_1",
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            source = JoystickSource.KEYBOARD,
        ).copy(
            keyboardFeel = com.something.sthkey.domain.custom.KeyboardJoystickFeel(
                mode = JoystickFollowMode.REGULAR,
            ),
        )
        val back = roundTrip(comp)
        assertEquals(JoystickFollowMode.REGULAR, back.keyboardFeel.mode)
    }
}
