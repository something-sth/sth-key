package com.something.sthkey.capture.gamepad

import com.something.sthkey.domain.keys.KeyCodes

/**
 * 手柄按键的**统一语义位**（与 Axon-Input 对齐）。
 *
 * ============================================================
 * 为什么要有这一层（而不是直接用 evdev 码）
 * ============================================================
 * evdev 码是**内核对厂商约定的解释**：同一颗物理 LB，在标准 Xbox 布局里是
 * `BTN_TL(0x136)`，在某些"通用 HID 顺序键位"手柄上却是 `BTN_WEST(0x134)`、
 * 甚至只以 Android `KEYCODE_BUTTON_X` 的形式出现。
 *
 * Axon 的做法是：**先把一切输入归一化成这 32 位语义掩码**，再在语义层做
 * 厂商校正与合并，最后才分发给消费方。我们照抄这一层，好处是：
 *
 * - 厂商差异集中在 [GamepadButtonResolver] 里，一处修改处处生效；
 * - Android `KeyEvent` 与原生 evdev 两路输入可以**合并**；
 * - 与 Axon 的位定义完全一致，规则可以直接对照，不会"抄错行"。
 *
 * ⚠️ 位定义必须与 Axon 的 `GamepadOverlayView.BTN_*` 逐位一致
 * （0..18、20..23；19 号位 Axon 留空，这里也留空）。
 */
object GamepadBit {

    const val SOUTH = 1 shl 0   // A
    const val EAST = 1 shl 1    // B
    const val C = 1 shl 2       // 老式/备用 X
    const val NORTH = 1 shl 3   // Y
    const val WEST = 1 shl 4    // X
    const val Z = 1 shl 5       // 老式/备用 B
    const val L1 = 1 shl 6      // LB
    const val R1 = 1 shl 7      // RB
    const val L2 = 1 shl 8      // LT（数字键）
    const val R2 = 1 shl 9      // RT（数字键）
    const val SELECT = 1 shl 10 // Back / View
    const val START = 1 shl 11  // Start / Menu
    const val MODE = 1 shl 12   // Guide / 西瓜键
    const val L3 = 1 shl 13     // 左摇杆按下
    const val R3 = 1 shl 14     // 右摇杆按下
    const val BACK_1 = 1 shl 15 // 背键 M1
    const val BACK_2 = 1 shl 16 // M2
    const val BACK_3 = 1 shl 17 // M3
    const val BACK_4 = 1 shl 18 // M4

    const val DPAD_UP = 1 shl 20
    const val DPAD_DOWN = 1 shl 21
    const val DPAD_LEFT = 1 shl 22
    const val DPAD_RIGHT = 1 shl 23

    /** 面键组：厂商别名最容易出现在这一组 */
    const val FACE_GROUP = SOUTH or EAST or NORTH or WEST or C or Z

    /** "X 的两个码"（BTN_WEST/BTN_C）—— 别名抑制用 */
    const val X_ALIAS_GROUP = WEST or C

    /** 扳机（数字键与模拟轴两条来源都要合并这一组） */
    const val TRIGGER_MASK = L2 or R2

    /** 背键组 */
    const val BACK_GROUP = BACK_1 or BACK_2 or BACK_3 or BACK_4

    /**
     * 语义位 → 我们项目内部的 **evdev 码**（`KeyCodes` / 绑定表用的那套）。
     *
     * ⚠️ `C`/`Z` 是"备用 X/B"：映射到 `BTN_WEST`/`BTN_EAST`，
     * 这样只报 C/Z 的老式手柄也能点亮用户绑的 X/B。
     * 两个位映射到同一个码由调用方按**码集合**去重（见 `CaptureController`）。
     */
    fun toAppCode(bit: Int): Int? = when (bit) {
        SOUTH -> KeyCodes.BTN_SOUTH
        EAST -> KeyCodes.BTN_EAST
        C -> KeyCodes.BTN_WEST
        NORTH -> KeyCodes.BTN_NORTH
        WEST -> KeyCodes.BTN_WEST
        Z -> KeyCodes.BTN_EAST
        L1 -> KeyCodes.BTN_TL
        R1 -> KeyCodes.BTN_TR
        L2 -> KeyCodes.BTN_TL2
        R2 -> KeyCodes.BTN_TR2
        SELECT -> KeyCodes.BTN_SELECT
        START -> KeyCodes.BTN_START
        MODE -> KeyCodes.BTN_MODE
        L3 -> KeyCodes.BTN_THUMBL
        R3 -> KeyCodes.BTN_THUMBR
        BACK_1 -> KeyCodes.BTN_TRIGGER_HAPPY1
        BACK_2 -> KeyCodes.BTN_TRIGGER_HAPPY2
        BACK_3 -> KeyCodes.BTN_TRIGGER_HAPPY3
        BACK_4 -> KeyCodes.BTN_TRIGGER_HAPPY4
        DPAD_UP -> KeyCodes.BTN_DPAD_UP
        DPAD_DOWN -> KeyCodes.BTN_DPAD_DOWN
        DPAD_LEFT -> KeyCodes.BTN_DPAD_LEFT
        DPAD_RIGHT -> KeyCodes.BTN_DPAD_RIGHT
        else -> null
    }

    /** 把掩码拆成单个位（顺序稳定，便于日志与测试） */
    fun bits(mask: Int): List<Int> {
        if (mask == 0) return emptyList()
        val out = ArrayList<Int>(Integer.bitCount(mask))
        for (index in 0..31) {
            val bit = 1 shl index
            if (mask and bit != 0) out += bit
        }
        return out
    }

    /** 给日志用的短名 */
    fun nameOf(bit: Int): String = when (bit) {
        SOUTH -> "A"
        EAST -> "B"
        C -> "C"
        NORTH -> "Y"
        WEST -> "X"
        Z -> "Z"
        L1 -> "LB"
        R1 -> "RB"
        L2 -> "LT"
        R2 -> "RT"
        SELECT -> "BACK"
        START -> "START"
        MODE -> "GUIDE"
        L3 -> "LS"
        R3 -> "RS"
        BACK_1 -> "M1"
        BACK_2 -> "M2"
        BACK_3 -> "M3"
        BACK_4 -> "M4"
        DPAD_UP -> "↑"
        DPAD_DOWN -> "↓"
        DPAD_LEFT -> "←"
        DPAD_RIGHT -> "→"
        else -> "0x${bit.toString(16)}"
    }
}
