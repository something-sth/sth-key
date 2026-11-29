package com.something.sthkey.capture.gamepad

/**
 * 手柄按键语义解析与合并（**移植自 Axon-Input**）。
 *
 * ============================================================
 * 为什么需要它
 * ============================================================
 * Axon 的手柄比我们稳，不是因为它 cpp 不同（两边同源），而是因为它有这一层：
 *
 * | 层 | Axon | 说明 |
 * |---|---|---|
 * | Android `KeyEvent` | `GamepadButtons.fromAndroidKeyCode/fromScanCode` | 有 **keyCode + scanCode** 双信息，可以互相校正 |
 * | 原生 evdev 快照 | `AxonInputAccessibilityService` 里的 `rawGamepadButtons` / `recentRawGamepadChanged*` | 用来校正"LB 被 Android 报成 BUTTON_X"这类别名 |
 * | 合并 | `mergeGamepadButtons()`（4 种兼容模式） | 决定"以谁为准"，并消掉重复/冲突 |
 *
 * 我们以前只有"原始 evdev 码 == 绑定码？"这一条路，所以遇到顺序键位、
 * C/Z 备用键、通用 BUTTON_1..16、LB→BUTTON_X 别名这些厂商差异就全瞎了。
 *
 * ============================================================
 * ⚠️ 数值常量为什么手写
 * ============================================================
 * Android 的 `KeyEvent.KEYCODE_BUTTON_*` 与 Linux evdev 的码**不是一套**
 * （`KEYCODE_BUTTON_A` 是 96，而 evdev 的 `BTN_SOUTH` 是 0x130）。
 * 这里直接写数值而不是引 `android.view.KeyEvent`，是为了让这个解析器
 * **能在本地 JVM 单测里跑**（Android stub 在单测里只能当类常量用，
 * 引方法/字段容易被 mock 坑）。
 */
object GamepadButtonResolver {

    /* ============================================================
     * Android KeyEvent 码（AOSP 数值，keyCode 侧）
     * ============================================================ */
    private const val KEY_BUTTON_A = 96
    private const val KEY_BUTTON_B = 97
    private const val KEY_BUTTON_C = 98
    private const val KEY_BUTTON_X = 99
    private const val KEY_BUTTON_Y = 100
    private const val KEY_BUTTON_Z = 101
    private const val KEY_BUTTON_L1 = 102
    private const val KEY_BUTTON_R1 = 103
    private const val KEY_BUTTON_L2 = 104
    private const val KEY_BUTTON_R2 = 105
    private const val KEY_BUTTON_THUMBL = 106
    private const val KEY_BUTTON_THUMBR = 107
    private const val KEY_BUTTON_START = 108
    private const val KEY_BUTTON_SELECT = 109
    private const val KEY_BUTTON_MODE = 110
    private const val KEY_DPAD_UP = 19
    private const val KEY_DPAD_DOWN = 20
    private const val KEY_DPAD_LEFT = 21
    private const val KEY_DPAD_RIGHT = 22

    /** 通用 `BUTTON_1..16`（KEYCODE_BUTTON_1 = 188 … KEYCODE_BUTTON_16 = 203） */
    private const val KEY_BUTTON_1 = 188

    /**
     * Android `keyCode` → 语义位。
     *
     * 覆盖两类设备：
     * 1. 规范手柄：A/B/X/Y/L1/R1/L2/R2/…；
     * 2. **只报通用 `BUTTON_1..16` 的蓝牙手柄**（Axon 注释里点名的场景）：
     *    `BUTTON_1..4` → ABXY、`BUTTON_5/6` → LB/RB、`BUTTON_7/8` → LT/RT、
     *    `BUTTON_11/12` → L3/R3、`BUTTON_13..16` → 背键 M1..M4。
     */
    fun fromAndroidKeyCode(keyCode: Int): Int = when (keyCode) {
        KEY_BUTTON_A -> GamepadBit.SOUTH
        KEY_BUTTON_B -> GamepadBit.EAST
        KEY_BUTTON_X -> GamepadBit.WEST
        KEY_BUTTON_Y -> GamepadBit.NORTH
        KEY_BUTTON_L1 -> GamepadBit.L1
        KEY_BUTTON_R1 -> GamepadBit.R1
        KEY_BUTTON_L2 -> GamepadBit.L2
        KEY_BUTTON_R2 -> GamepadBit.R2
        KEY_BUTTON_THUMBL -> GamepadBit.L3
        KEY_BUTTON_THUMBR -> GamepadBit.R3
        KEY_BUTTON_SELECT -> GamepadBit.SELECT
        KEY_BUTTON_START -> GamepadBit.START
        KEY_BUTTON_MODE -> GamepadBit.MODE
        KEY_DPAD_UP -> GamepadBit.DPAD_UP
        KEY_DPAD_DOWN -> GamepadBit.DPAD_DOWN
        KEY_DPAD_LEFT -> GamepadBit.DPAD_LEFT
        KEY_DPAD_RIGHT -> GamepadBit.DPAD_RIGHT

        /* 通用按钮编号（部分蓝牙手柄只报这一套） */
        KEY_BUTTON_1 -> GamepadBit.SOUTH
        KEY_BUTTON_1 + 1 -> GamepadBit.EAST
        KEY_BUTTON_1 + 2 -> GamepadBit.WEST
        KEY_BUTTON_1 + 3 -> GamepadBit.NORTH
        KEY_BUTTON_1 + 4 -> GamepadBit.L1
        KEY_BUTTON_1 + 5 -> GamepadBit.R1
        KEY_BUTTON_1 + 6 -> GamepadBit.L2
        KEY_BUTTON_1 + 7 -> GamepadBit.R2
        KEY_BUTTON_1 + 10 -> GamepadBit.L3
        KEY_BUTTON_1 + 11 -> GamepadBit.R3
        KEY_BUTTON_1 + 12 -> GamepadBit.BACK_1
        KEY_BUTTON_1 + 13 -> GamepadBit.BACK_2
        KEY_BUTTON_1 + 14 -> GamepadBit.BACK_3
        KEY_BUTTON_1 + 15 -> GamepadBit.BACK_4
        else -> 0
    }

    /**
     * Linux evdev 扫描码 → 语义位。
     *
     * ⚠️ 这段是**照抄 Axon 的 `GamepadButtons.fromScanCode()`**：
     * 它包含了对老式 joystick 码（288..299）、C/Z 备用键、
     * `BTN_TRIGGER_HAPPY*`（含 Vader 5 Pro 的 HAPPY5..8）的兼容。
     * 抄而不是"重写一遍更优雅的"——因为这些码是实测踩出来的，重写一定会漏。
     */
    fun fromScanCode(scanCode: Int): Int = when (scanCode) {
        /* 旧式 HID / 蓝牙手柄可能使用 joystick 按键扫描码 */
        288 -> GamepadBit.SOUTH // BTN_TRIGGER
        289 -> GamepadBit.EAST  // BTN_THUMB
        290 -> GamepadBit.WEST  // BTN_THUMB2
        291 -> GamepadBit.NORTH // BTN_TOP
        292 -> GamepadBit.L1    // BTN_TOP2
        293 -> GamepadBit.R1    // BTN_PINKIE
        294 -> GamepadBit.L2    // BTN_BASE
        295 -> GamepadBit.R2    // BTN_BASE2

        304 -> GamepadBit.SOUTH // BTN_SOUTH
        305 -> GamepadBit.EAST  // BTN_EAST
        306 -> GamepadBit.WEST  // BTN_C：legacy/alternate X
        307 -> GamepadBit.NORTH // BTN_NORTH
        308 -> GamepadBit.WEST  // BTN_WEST
        309 -> GamepadBit.EAST  // BTN_Z：legacy/alternate B
        310 -> GamepadBit.L1    // BTN_TL
        311 -> GamepadBit.R1    // BTN_TR
        312 -> GamepadBit.L2    // BTN_TL2
        313 -> GamepadBit.R2    // BTN_TR2
        314 -> GamepadBit.SELECT // BTN_SELECT
        315 -> GamepadBit.START  // BTN_START
        316 -> GamepadBit.MODE   // BTN_MODE
        317 -> GamepadBit.L3    // BTN_THUMBL
        318 -> GamepadBit.R3    // BTN_THUMBR

        0x220 -> GamepadBit.DPAD_UP
        0x221 -> GamepadBit.DPAD_DOWN
        0x222 -> GamepadBit.DPAD_LEFT
        0x223 -> GamepadBit.DPAD_RIGHT

        296, 704 -> GamepadBit.BACK_1 // BTN_BASE3 / TRIGGER_HAPPY1
        297, 705 -> GamepadBit.BACK_2 // BTN_BASE4 / TRIGGER_HAPPY2
        298, 706 -> GamepadBit.BACK_3 // BTN_BASE5 / TRIGGER_HAPPY3
        299, 707 -> GamepadBit.BACK_4 // BTN_BASE6 / TRIGGER_HAPPY4
        /* Flydigi Vader 5 Pro / Linux SDL 背键段：M1..M4 */
        708 -> GamepadBit.BACK_1 // TRIGGER_HAPPY5
        709 -> GamepadBit.BACK_2 // TRIGGER_HAPPY6
        710 -> GamepadBit.BACK_3 // TRIGGER_HAPPY7
        711 -> GamepadBit.BACK_4 // TRIGGER_HAPPY8

        else -> 0
    }

    /** 是否"规范的现代扫描码"（可以直接压过 Android keyCode） */
    internal fun isCanonicalModernScanCode(scanCode: Int): Boolean = when (scanCode) {
        304, 305, 306, 307, 308, 309,
        310, 311, 312, 313, 314, 315, 316, 317, 318,
        0x220, 0x221, 0x222, 0x223,
        296, 297, 298, 299,
        704, 705, 706, 707, 708, 709, 710, 711 -> true
        else -> false
    }

    /** 是否是规范的面键 keyCode（A/B/X/Y） */
    internal fun isCanonicalFaceKeyCode(keyCode: Int): Boolean =
        keyCode == KEY_BUTTON_A || keyCode == KEY_BUTTON_B ||
            keyCode == KEY_BUTTON_X || keyCode == KEY_BUTTON_Y

    /** 哪些语义位属于"非面键"，应以扫描码为准（Axon 的 `isAuthoritativeNonFaceScanBit`） */
    internal fun isAuthoritativeNonFaceBit(bit: Int): Boolean = when (bit) {
        GamepadBit.L1, GamepadBit.R1, GamepadBit.L2, GamepadBit.R2,
        GamepadBit.L3, GamepadBit.R3,
        GamepadBit.BACK_1, GamepadBit.BACK_2, GamepadBit.BACK_3, GamepadBit.BACK_4,
        GamepadBit.DPAD_UP, GamepadBit.DPAD_DOWN, GamepadBit.DPAD_LEFT, GamepadBit.DPAD_RIGHT,
        -> true
        else -> false
    }

    /**
     * 一个 Android 手柄 `KeyEvent` → 语义位（Axon 的 `resolveAndroidEventBit`）。
     *
     * 优先级（与 Axon 完全一致）：
     * 1. **规范扫描码**（304..318 / 0x220.. / HAPPY 段）压过 keyCode；
     * 2. 面键 A/B/X/Y 信 Android 的 keyCode（老式 288..295 的扫描码布局不稳定）；
     * 3. 非面键的扫描码结果优先；
     * 4. 最后才退回 keyCode 映射。
     *
     * @return 0 = 不能识别成手柄键
     */
    fun resolveAndroidEvent(keyCode: Int, scanCode: Int): Int {
        val scanMapped = fromScanCode(scanCode)
        if (scanMapped != 0 && isCanonicalModernScanCode(scanCode)) return scanMapped
        if (isCanonicalFaceKeyCode(keyCode)) return fromAndroidKeyCode(keyCode)
        if (isAuthoritativeNonFaceBit(scanMapped)) return scanMapped
        if (scanMapped != 0) return scanMapped
        return fromAndroidKeyCode(keyCode)
    }

    /* ============================================================
     * 合并策略（Axon 的 mergeGamepadButtons）
     * ============================================================ */

    /** 兼容模式：出问题时用户可以切，不用等我们改映射 */
    enum class CompatibilityMode(val id: String, val label: String, val description: String) {
        /** 默认：Android 已识别的按键覆盖底层对应位，其余用 evdev */
        AUTO(
            "auto",
            "自动",
            "默认。Android 已识别的键以 Android 为准，其余用底层 evdev；" +
                "自动处理厂商别名（如 LB 被报成 X）。绝大多数手柄用这个。",
        ),

        /** 完全以 evdev（原生）为准 */
        EVDEV(
            "evdev",
            "底层优先",
            "完全以底层 evdev 为准。某些设备 Android 层按键语义错乱时用这个，" +
                "缺点是 Android 的修正（如别名纠正）不再生效。",
        ),

        /** 完全以 Android 语义为准（原生只补键位缺的） */
        ANDROID(
            "android",
            "Android 优先",
            "以 Android 识别到的键为准，底层只补 Android 没认出来的键。" +
                "某些蓝牙手柄在底层映射错位时用这个。",
        ),

        /** 两路都保留（针对单路缺键的设备） */
        LOOSE(
            "loose",
            "宽松",
            "两路按键都保留（取并集）。某一路天生缺键、但合并后会出现重复按键时，用它调试。",
        ),
        ;

        companion object {
            fun fromId(id: String?): CompatibilityMode =
                entries.firstOrNull { it.id == id } ?: AUTO
        }
    }

    /**
     * 把原生掩码与 Android 语义掩码合并成最终掩码。
     *
     * ⚠️ 逐行对应 Axon 的 `mergeGamepadButtons()`，包括：
     * - 扳机（L2/R2）同时接受"数字键"和"模拟轴"两路；
     * - ABXY 冲突抑制（Android 已确认某一颗按下时，清掉底层同组的冲突位）；
     * - `suppressXboxShoulderAlias`：evdev 说 LB 按下、且没有物理 X 时，
     *   删掉 Android 报上来的"假 X"。
     *
     * @param rawButtons   原生（evdev）掩码，语义位
     * @param androidButtons Android KeyEvent 累计的按下位
     * @param androidKnownMask Android 已经"认识"过的位（用来决定覆盖谁）
     * @param extraButtons 额外来源（如 Vader USB 背键）直接并入原生
     */
    fun merge(
        rawButtons: Int,
        androidButtons: Int,
        androidKnownMask: Int,
        mode: CompatibilityMode = CompatibilityMode.AUTO,
        extraButtons: Int = 0,
    ): Int {
        val raw = rawButtons or extraButtons
        val triggerMask = GamepadBit.TRIGGER_MASK

        if (mode == CompatibilityMode.LOOSE) {
            return suppressXboxShoulderAlias(raw, raw or androidButtons)
        }
        if (mode == CompatibilityMode.EVDEV) return raw

        /* 自动 / Android 优先：Android 已知的位用 Android 的结果覆盖底层 */
        val semanticMask = androidKnownMask and triggerMask.inv()
        var merged = (raw and semanticMask.inv()) or (androidButtons and semanticMask)
        /* 扳机同时接受数字键与模拟轴两路 */
        merged = (merged and triggerMask.inv()) or ((raw or androidButtons) and triggerMask)

        /* Android 确认某颗 ABXY 按下时，清掉底层同组冲突位（只影响当前状态） */
        if (androidButtons and GamepadBit.WEST != 0) {
            merged = merged and GamepadBit.NORTH.inv()
        } else if (androidButtons and GamepadBit.NORTH != 0) {
            merged = merged and (GamepadBit.WEST or GamepadBit.C).inv()
        }
        if (androidButtons and GamepadBit.SOUTH != 0) {
            merged = merged and (GamepadBit.EAST or GamepadBit.Z).inv()
        } else if (androidButtons and GamepadBit.EAST != 0) {
            merged = merged and GamepadBit.SOUTH.inv()
        }
        merged = merged or androidButtons

        if (mode == CompatibilityMode.ANDROID) {
            val known = androidKnownMask
            merged = (raw and known.inv()) or (androidButtons and known)
        }
        return suppressXboxShoulderAlias(raw, merged)
    }

    /**
     * Xbox/XInput 兼容栈常把物理 LB 复制成 Android `BUTTON_X`。
     * evdev 对这一对是权威的：它说 LB 按下、而物理 X 位没按下时，只删掉假 X。
     * 真 X 不受影响 —— 真的按 X 时 `BTN_WEST/BTN_C` 一定在原生掩码里。
     */
    private fun suppressXboxShoulderAlias(rawButtons: Int, mergedButtons: Int): Int {
        val xGroup = GamepadBit.X_ALIAS_GROUP
        val rawL1Held = rawButtons and GamepadBit.L1 != 0
        val rawXHeld = rawButtons and xGroup != 0
        if (rawL1Held && !rawXHeld) {
            return mergedButtons and xGroup.inv()
        }
        return mergedButtons
    }
}
