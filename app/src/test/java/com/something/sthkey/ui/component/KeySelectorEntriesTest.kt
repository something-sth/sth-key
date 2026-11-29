package com.something.sthkey.ui.component

import com.something.sthkey.domain.custom.StickDirectionCodes
import com.something.sthkey.domain.custom.StickSide
import com.something.sthkey.domain.custom.TouchDirection
import com.something.sthkey.domain.keys.KeyCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 统一按键选择器的**列表数据**（不测 Compose，只测"哪个分区放哪些键"）。
 *
 * 这里钉住三件用户明确要求的事：
 * 1. 「摇杆」分区是**左右各 8 方向、共 16 项**，不是 4 方向；
 * 2. 摇杆方向**不在手柄分区**（单独分区）；
 * 3. 切区的数据互不越界（键盘/手柄/摇杆各管各的）。
 */
class KeySelectorEntriesTest {

    @Test
    fun `摇杆分区是 16 项八方向`() {
        val entries = buildSelectorEntries(
            tab = SelectorTab.STICK,
            query = "",
            allowStickDirections = true,
        )
        assertEquals("左右摇杆各 8 方向", 16, entries.size)

        val leftUp = StickDirectionCodes.codeOf(StickSide.LEFT, TouchDirection.FRONT)
        val rightUpRight = StickDirectionCodes.codeOf(StickSide.RIGHT, TouchDirection.FRONT_RIGHT)
        assertTrue(entries.any { it.code == leftUp })
        assertTrue(entries.any { it.code == rightUpRight })
        assertTrue("所有项都是摇杆方向码", entries.all { KeyCodes.isStickDirection(it.code) })
    }

    @Test
    fun `摇杆分区按八方向排列且包含斜向`() {
        val entries = buildSelectorEntries(
            tab = SelectorTab.STICK,
            query = "",
            allowStickDirections = true,
        )
        val left = entries.take(8).map { it.code }
        val expected = listOf(
            TouchDirection.FRONT,
            TouchDirection.FRONT_RIGHT,
            TouchDirection.RIGHT,
            TouchDirection.BACK_RIGHT,
            TouchDirection.BACK,
            TouchDirection.BACK_LEFT,
            TouchDirection.LEFT,
            TouchDirection.FRONT_LEFT,
        ).map { StickDirectionCodes.codeOf(StickSide.LEFT, it) }
        assertEquals("左摇杆按顺时针 8 方向排列", expected, left)
    }

    @Test
    fun `不允许摇杆方向时摇杆分区为空且全部里也没有`() {
        assertTrue(
            buildSelectorEntries(SelectorTab.STICK, "", false).isEmpty(),
        )
        val all = buildSelectorEntries(SelectorTab.ALL, "", false)
        assertFalse("全部里不该出现摇杆方向", all.any { KeyCodes.isStickDirection(it.code) })
    }

    @Test
    fun `摇杆方向不混进手柄分区`() {
        val gamepad = buildSelectorEntries(SelectorTab.GAMEPAD, "", true)
        assertTrue(gamepad.isNotEmpty())
        assertTrue(
            "手柄分区里不该有摇杆方向码（用户要求单独开摇杆分区）",
            gamepad.none { KeyCodes.isStickDirection(it.code) },
        )
    }

    @Test
    fun `全部分区包含摇杆方向与手柄按键`() {
        val all = buildSelectorEntries(SelectorTab.ALL, "", true)
        assertTrue(all.any { KeyCodes.isStickDirection(it.code) })
        assertTrue(all.any { it.code == KeyCodes.BTN_SOUTH })
        assertTrue(all.any { it.code == KeyCodes.KEY_A })
    }

    @Test
    fun `搜索按名字或键码过滤`() {
        val byName = buildSelectorEntries(SelectorTab.STICK, "左摇杆", true)
        assertEquals(8, byName.size)

        val byCode = buildSelectorEntries(SelectorTab.KEYBOARD, "30", false)
        assertEquals(30, byCode.single().code)
    }
}
