package com.something.sthkey.capture.gamepad

import com.something.sthkey.capture.gamepad.GamepadButtonResolver.CompatibilityMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手柄按键语义解析与合并（移植自 Axon-Input）。
 *
 * 这些用例的**期望值来自 Axon 的源码，不是我自己编的**：
 * - `fromScanCode` 表、`resolveAndroidEventBit` 的优先级、
 *   `mergeGamepadButtons` 的合并规则，逐条对照 `GamepadButtons.java` /
 *   `AxonInputAccessibilityService.java`。
 * - 厂商场景（LB 报成 BUTTON_X、通用 BUTTON_1..16、C/Z 备用键）直接取自
 *   Axon 注释里点名的设备。
 */
class GamepadButtonResolverTest {

    /* ============================================================
     * Android keyCode → 语义位
     * ============================================================ */

    @Test
    fun `规范手柄 keyCode 映射`() {
        assertEquals(GamepadBit.SOUTH, GamepadButtonResolver.fromAndroidKeyCode(96)) // BUTTON_A
        assertEquals(GamepadBit.EAST, GamepadButtonResolver.fromAndroidKeyCode(97))  // BUTTON_B
        assertEquals(GamepadBit.WEST, GamepadButtonResolver.fromAndroidKeyCode(99))  // BUTTON_X
        assertEquals(GamepadBit.NORTH, GamepadButtonResolver.fromAndroidKeyCode(100)) // BUTTON_Y
        assertEquals(GamepadBit.L1, GamepadButtonResolver.fromAndroidKeyCode(102))   // BUTTON_L1
        assertEquals(GamepadBit.R1, GamepadButtonResolver.fromAndroidKeyCode(103))   // BUTTON_R1
        assertEquals(GamepadBit.L2, GamepadButtonResolver.fromAndroidKeyCode(104))   // BUTTON_L2
        assertEquals(GamepadBit.R2, GamepadButtonResolver.fromAndroidKeyCode(105))   // BUTTON_R2
        assertEquals(GamepadBit.L3, GamepadButtonResolver.fromAndroidKeyCode(106))   // BUTTON_THUMBL
        assertEquals(GamepadBit.START, GamepadButtonResolver.fromAndroidKeyCode(108)) // BUTTON_START
        assertEquals(GamepadBit.SELECT, GamepadButtonResolver.fromAndroidKeyCode(109)) // BUTTON_SELECT
        assertEquals(GamepadBit.MODE, GamepadButtonResolver.fromAndroidKeyCode(110)) // BUTTON_MODE
        assertEquals(GamepadBit.DPAD_UP, GamepadButtonResolver.fromAndroidKeyCode(19))
    }

    @Test
    fun `通用 BUTTON_1 到 16 的手柄也能映射`() {
        /* KEYCODE_BUTTON_1 = 188；Axon 注释点名的"只报通用按钮的蓝牙手柄" */
        assertEquals(GamepadBit.SOUTH, GamepadButtonResolver.fromAndroidKeyCode(188))
        assertEquals(GamepadBit.EAST, GamepadButtonResolver.fromAndroidKeyCode(189))
        assertEquals(GamepadBit.WEST, GamepadButtonResolver.fromAndroidKeyCode(190))
        assertEquals(GamepadBit.NORTH, GamepadButtonResolver.fromAndroidKeyCode(191))
        assertEquals("BUTTON_5 应该是 LB", GamepadBit.L1, GamepadButtonResolver.fromAndroidKeyCode(192))
        assertEquals("BUTTON_6 应该是 RB", GamepadBit.R1, GamepadButtonResolver.fromAndroidKeyCode(193))
        assertEquals(GamepadBit.L2, GamepadButtonResolver.fromAndroidKeyCode(194))
        assertEquals(GamepadBit.R2, GamepadButtonResolver.fromAndroidKeyCode(195))
        assertEquals(GamepadBit.L3, GamepadButtonResolver.fromAndroidKeyCode(198))
        assertEquals(GamepadBit.R3, GamepadButtonResolver.fromAndroidKeyCode(199))
        assertEquals(GamepadBit.BACK_1, GamepadButtonResolver.fromAndroidKeyCode(200))
        assertEquals(GamepadBit.BACK_4, GamepadButtonResolver.fromAndroidKeyCode(203))
    }

    @Test
    fun `不认识的 keyCode 返回 0`() {
        assertEquals(0, GamepadButtonResolver.fromAndroidKeyCode(1))   // 键盘 ESC
        assertEquals(0, GamepadButtonResolver.fromAndroidKeyCode(999))
    }

    /* ============================================================
     * evdev 扫描码 → 语义位（照抄 Axon 的表）
     * ============================================================ */

    @Test
    fun `标准扫描码映射`() {
        assertEquals(GamepadBit.SOUTH, GamepadButtonResolver.fromScanCode(0x130))
        assertEquals(GamepadBit.EAST, GamepadButtonResolver.fromScanCode(0x131))
        assertEquals(GamepadBit.WEST, GamepadButtonResolver.fromScanCode(0x132)) // BTN_C
        assertEquals(GamepadBit.NORTH, GamepadButtonResolver.fromScanCode(0x133))
        assertEquals(GamepadBit.WEST, GamepadButtonResolver.fromScanCode(0x134)) // BTN_WEST
        assertEquals(GamepadBit.EAST, GamepadButtonResolver.fromScanCode(0x135)) // BTN_Z
        assertEquals(GamepadBit.L1, GamepadButtonResolver.fromScanCode(0x136))   // BTN_TL
        assertEquals(GamepadBit.R1, GamepadButtonResolver.fromScanCode(0x137))   // BTN_TR
        assertEquals(GamepadBit.L2, GamepadButtonResolver.fromScanCode(0x138))   // BTN_TL2
        assertEquals(GamepadBit.R2, GamepadButtonResolver.fromScanCode(0x139))   // BTN_TR2
        assertEquals(GamepadBit.SELECT, GamepadButtonResolver.fromScanCode(0x13a))
        assertEquals(GamepadBit.START, GamepadButtonResolver.fromScanCode(0x13b))
        assertEquals(GamepadBit.MODE, GamepadButtonResolver.fromScanCode(0x13c))
        assertEquals(GamepadBit.L3, GamepadButtonResolver.fromScanCode(0x13d))
        assertEquals(GamepadBit.R3, GamepadButtonResolver.fromScanCode(0x13e))
        assertEquals(GamepadBit.DPAD_UP, GamepadButtonResolver.fromScanCode(0x220))
        assertEquals(GamepadBit.DPAD_RIGHT, GamepadButtonResolver.fromScanCode(0x223))
    }

    @Test
    fun `老式 joystick 扫描码映射`() {
        assertEquals(GamepadBit.SOUTH, GamepadButtonResolver.fromScanCode(288))
        assertEquals(GamepadBit.EAST, GamepadButtonResolver.fromScanCode(289))
        assertEquals(GamepadBit.WEST, GamepadButtonResolver.fromScanCode(290))
        assertEquals(GamepadBit.NORTH, GamepadButtonResolver.fromScanCode(291))
        assertEquals(GamepadBit.L1, GamepadButtonResolver.fromScanCode(292))
        assertEquals(GamepadBit.R1, GamepadButtonResolver.fromScanCode(293))
        assertEquals(GamepadBit.L2, GamepadButtonResolver.fromScanCode(294))
        assertEquals(GamepadBit.R2, GamepadButtonResolver.fromScanCode(295))
    }

    @Test
    fun `背键扫描码映射（含 Vader HAPPY5 到 8）`() {
        assertEquals(GamepadBit.BACK_1, GamepadButtonResolver.fromScanCode(296))
        assertEquals(GamepadBit.BACK_4, GamepadButtonResolver.fromScanCode(299))
        assertEquals(GamepadBit.BACK_1, GamepadButtonResolver.fromScanCode(704))
        assertEquals("Vader 5 Pro 的 M1", GamepadBit.BACK_1, GamepadButtonResolver.fromScanCode(708))
        assertEquals("Vader 5 Pro 的 M4", GamepadBit.BACK_4, GamepadButtonResolver.fromScanCode(711))
    }

    /* ============================================================
     * 优先级（Axon 的 resolveAndroidEventBit）
     * ============================================================ */

    @Test
    fun `规范扫描码压过 Android 的错误 keyCode`() {
        /*
         * 经典厂商别名：物理 LB 被 Android 报成 BUTTON_X，但扫描码仍是 310(BTN_TL)。
         * 必须解析成 L1，否则 LB 会串成 X。
         */
        assertEquals(
            GamepadBit.L1,
            GamepadButtonResolver.resolveAndroidEvent(keyCode = 99, scanCode = 310),
        )
    }

    @Test
    fun `面键信 Android 的 keyCode`() {
        assertEquals(
            GamepadBit.SOUTH,
            GamepadButtonResolver.resolveAndroidEvent(keyCode = 96, scanCode = 0),
        )
        /* 老式扫描码布局不稳定：290 在有的设备是 X、在有的设备是别的，面键以 keyCode 为准 */
        assertEquals(
            GamepadBit.WEST,
            GamepadButtonResolver.resolveAndroidEvent(keyCode = 99, scanCode = 290),
        )
    }

    @Test
    fun `非面键的扫描码优先`() {
        /* keyCode 报成别的，但扫描码 314 是规范的 BTN_SELECT */
        assertEquals(
            GamepadBit.SELECT,
            GamepadButtonResolver.resolveAndroidEvent(keyCode = 108, scanCode = 314),
        )
    }

    /* ============================================================
     * 合并（Axon 的 mergeGamepadButtons）
     * ============================================================ */

    @Test
    fun `AUTO 模式 Android 已识别的位覆盖原生`() {
        val raw = GamepadBit.L1
        val merged = GamepadButtonResolver.merge(
            rawButtons = raw,
            androidButtons = GamepadBit.L1,
            androidKnownMask = GamepadBit.L1,
            mode = CompatibilityMode.AUTO,
        )
        assertEquals(GamepadBit.L1, merged)
    }

    @Test
    fun `AUTO 模式抑制 LB 被报成假 X 的别名`() {
        /* 原生说 LB 按着、X 没按；Android 却报了一个 BUTTON_X */
        val merged = GamepadButtonResolver.merge(
            rawButtons = GamepadBit.L1,
            androidButtons = GamepadBit.WEST,
            androidKnownMask = GamepadBit.WEST,
            mode = CompatibilityMode.AUTO,
        )
        assertTrue("假 X 应被删掉", merged and GamepadBit.WEST == 0)
        assertEquals("LB 应保留", GamepadBit.L1, merged)
    }

    @Test
    fun `AUTO 模式扳机同时接受数字键与模拟轴两路`() {
        val merged = GamepadButtonResolver.merge(
            rawButtons = GamepadBit.L2,
            androidButtons = GamepadBit.R2,
            androidKnownMask = GamepadBit.R2,
            mode = CompatibilityMode.AUTO,
        )
        assertTrue("原生 LT 应保留", merged and GamepadBit.L2 != 0)
        assertTrue("Android 的 RT 应保留", merged and GamepadBit.R2 != 0)
    }

    @Test
    fun `AUTO 模式 Android 确认某颗面键时清掉原生冲突位`() {
        /* Android 说 X(WEST) 按着，原生却报 Y(NORTH)：Y 是冲突位，应清掉 */
        val merged = GamepadButtonResolver.merge(
            rawButtons = GamepadBit.NORTH,
            androidButtons = GamepadBit.WEST,
            androidKnownMask = GamepadBit.WEST,
            mode = CompatibilityMode.AUTO,
        )
        assertTrue(merged and GamepadBit.NORTH == 0)
        assertTrue(merged and GamepadBit.WEST != 0)
    }

    @Test
    fun `EVDEV 模式完全以原生为准`() {
        val merged = GamepadButtonResolver.merge(
            rawButtons = GamepadBit.L1,
            androidButtons = GamepadBit.WEST,
            androidKnownMask = GamepadBit.WEST,
            mode = CompatibilityMode.EVDEV,
        )
        assertEquals(GamepadBit.L1, merged)
    }

    @Test
    fun `LOOSE 模式两路都保留`() {
        val merged = GamepadButtonResolver.merge(
            rawButtons = GamepadBit.L1,
            androidButtons = GamepadBit.R1,
            androidKnownMask = GamepadBit.R1,
            mode = CompatibilityMode.LOOSE,
        )
        assertTrue(merged and GamepadBit.L1 != 0)
        assertTrue(merged and GamepadBit.R1 != 0)
    }

    @Test
    fun `extraButtons 会并入原生（Vader USB 背键）`() {
        val merged = GamepadButtonResolver.merge(
            rawButtons = 0,
            androidButtons = 0,
            androidKnownMask = 0,
            mode = CompatibilityMode.AUTO,
            extraButtons = GamepadBit.BACK_1,
        )
        assertEquals(GamepadBit.BACK_1, merged)
    }

    /* ============================================================
     * 语义位 → 我们的 evdev 码
     * ============================================================ */

    @Test
    fun `语义位换成项目内 evdev 码`() {
        assertEquals(0x136, GamepadBit.toAppCode(GamepadBit.L1))
        assertEquals(0x137, GamepadBit.toAppCode(GamepadBit.R1))
        assertEquals(0x138, GamepadBit.toAppCode(GamepadBit.L2))
        assertEquals(0x139, GamepadBit.toAppCode(GamepadBit.R2))
        assertEquals("C 是备用 X", 0x134, GamepadBit.toAppCode(GamepadBit.C))
        assertEquals("Z 是备用 B", 0x131, GamepadBit.toAppCode(GamepadBit.Z))
        assertEquals(0x2c0, GamepadBit.toAppCode(GamepadBit.BACK_1))
        assertEquals(0x2c3, GamepadBit.toAppCode(GamepadBit.BACK_4))
    }

    @Test
    fun `语义位拆解与命名`() {
        val mask = GamepadBit.SOUTH or GamepadBit.L1
        assertEquals(listOf(GamepadBit.SOUTH, GamepadBit.L1), GamepadBit.bits(mask))
        assertEquals("LB", GamepadBit.nameOf(GamepadBit.L1))
        assertTrue(GamepadBit.bits(0).isEmpty())
    }
}
