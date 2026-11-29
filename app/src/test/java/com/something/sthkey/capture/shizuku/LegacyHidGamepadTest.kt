package com.something.sthkey.capture.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顺序键位手柄的判定与重映射。
 *
 * 样本来自 2026-11-28 用户日志（飞智黑武士 4 Pro，蓝牙，"Xbox Wireless Controller"）：
 * 能力表是 `0x130…0x139` 十个**连续**码 + 一个 KEY 码，且没有 `0x13a` 之后的功能键。
 */
class LegacyHidGamepadTest {

    /** 真机日志里的按键能力（event10） */
    private val legacyKeys = (0x130..0x139).toSet() + 0x008b

    /** Xbox 标准 / xpad 布局的典型能力表 */
    private val xpadKeys = setOf(
        0x130, 0x131, 0x133, 0x134, 0x136, 0x137,
        0x13a, 0x13b, 0x13c, 0x13d, 0x13e,
    )

    private fun caps(keys: Set<Int>, direct: Boolean = false) =
        DeviceCapabilities(path = "/dev/input/event10", name = "Xbox Wireless Controller", axes = emptyMap(), direct = direct, keys = keys)

    @Test
    fun `顺序键位设备被识别并重映射 LB RB`() {
        val remap = LegacyHidGamepad.remapFor(caps(legacyKeys))

        assertTrue("应当识别成顺序键位", remap.isNotEmpty())
        assertEquals(0x136, remap[0x134]) // LB：BTN_WEST → BTN_TL
        assertEquals(0x137, remap[0x135]) // RB：BTN_Z → BTN_TR
        assertEquals(0x134, remap[0x132]) // X：BTN_C → BTN_WEST
        assertEquals(0x13a, remap[0x136]) // Back：BTN_TL → BTN_SELECT
        assertEquals(0x13b, remap[0x137]) // Start：BTN_TR → BTN_START
    }

    @Test
    fun `标准 xpad 布局不受影响`() {
        assertTrue("普通 Xbox 手柄不该被重映射", LegacyHidGamepad.remapFor(caps(xpadKeys)).isEmpty())
    }

    @Test
    fun `触摸等 direct 设备不参与`() {
        assertTrue(LegacyHidGamepad.remapFor(caps(legacyKeys, direct = true)).isEmpty())
    }

    @Test
    fun `能力表缺失时不参与`() {
        assertTrue(LegacyHidGamepad.remapFor(null).isEmpty())
        assertTrue(LegacyHidGamepad.remapFor(caps(emptySet())).isEmpty())
        /* 只有部分码（例如只是声明了 BTN_C）也不认 */
        assertTrue(LegacyHidGamepad.remapFor(caps(setOf(0x130, 0x131, 0x132))).isEmpty())
    }

    @Test
    fun `remapFor 返回的表与内置表一致`() {
        val remap = LegacyHidGamepad.remapFor(caps(legacyKeys))
        assertEquals(LegacyHidGamepad.tableForTest(), remap)
        /* 不需要映射的码原样返回（监听侧用 `?: 原码` 兜底） */
        assertEquals(null, remap[0x130])
    }

    /**
     * 原生掩码换位：顺序键位设备的原生位是"按标准 Xbox 布局解析错的位"，
     * 必须换回标准位再与 Android 语义合并（见 `GamepadButtonResolver.merge`）。
     */
    @Test
    fun `原生掩码按顺序键位换回标准位`() {
        /* 原生说 bit4(WEST)=实际 LB、bit6(TL)=实际 Back */
        val raw = (1 shl 4) or (1 shl 6)
        val remapped = LegacyHidGamepad.remapRawMask(raw)
        assertEquals("WEST(bit4) 应换成 L1(bit6)", 1 shl 6, remapped and (1 shl 6))
        assertEquals("TL(bit6) 应换成 SELECT(bit10)", 1 shl 10, remapped and (1 shl 10))
    }

    @Test
    fun `掩码为 0 时换位也为 0`() {
        assertEquals(0, LegacyHidGamepad.remapRawMask(0))
    }

    /** Android KeyEvent 侧的扫描码换位（与原生掩码同一张表） */
    @Test
    fun `扫描码换位与原生掩码表一致`() {
        assertEquals(0x136, LegacyHidGamepad.remapCode(0x134)) // LB
        assertEquals(0x137, LegacyHidGamepad.remapCode(0x135)) // RB
        assertEquals(0x134, LegacyHidGamepad.remapCode(0x132)) // X
        assertEquals(0x13a, LegacyHidGamepad.remapCode(0x136)) // Back
        assertEquals(0x130, LegacyHidGamepad.remapCode(0x130)) // A 不变
    }
}
