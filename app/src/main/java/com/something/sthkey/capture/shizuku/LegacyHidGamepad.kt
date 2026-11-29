package com.something.sthkey.capture.shizuku

/**
 * 「通用 HID 顺序键位」手柄的兼容重映射。
 *
 * ============================================================
 * 背景（2026-11-28，飞智黑武士 4 Pro 蓝牙模式实测日志）
 * ============================================================
 * 这只手柄在蓝牙模式下把自己伪装成 `Xbox Wireless Controller`，但内核
 * 用**通用 HID 顺序键位**给它编号（`0x130`…`0x139` 十个连续码），
 * 而不是 Xbox/xpad 的标准键位：
 *
 * | 物理键 | 实际报的码 | 标准布局里这个码的含义 |
 * |---|---|---|
 * | A | `BTN_SOUTH` 0x130 | A（一致） |
 * | B | `BTN_EAST` 0x131 | B（一致） |
 * | X | `BTN_C` **0x132** | 老式 C |
 * | Y | `BTN_NORTH` 0x133 | Y（一致） |
 * | **LB** | `BTN_WEST` **0x134** | 标准布局里的 X |
 * | **RB** | `BTN_Z` **0x135** | 老式 Z |
 * | Back | `BTN_TL` **0x136** | 标准布局里的 LB |
 * | Start | `BTN_TR` **0x137** | 标准布局里的 RB |
 * | Guide | `BTN_TL2` **0x138** | 标准布局里的 LT |
 * | L3 | `BTN_TR2` **0x139** | 标准布局里的 RT |
 *
 * 于是出现了两个问题：
 *
 * 1. **原生 helper**（`native/gamepadmonitor.cpp` 的 `buttonIndex`）把
 *    `BTN_C` / `BTN_Z` 当作"与标准键重复的老式键"丢掉（`hasStandardWest/East`
 *    为真时返回 -1）—— RB 从此消失；
 * 2. **可绑定键表**里没有 0x132 / 0x134 / 0x135 这些"老式码"，
 *    就算 `getevent` 收到了也点不亮任何组件 —— 表现就是"完全没反应"。
 *
 * 这解释了"其他键正常、只有 LB/RB 监听不到、Axon 却能看到"：
 * Axon 只是把收到的按钮原样展示，不按 Xbox 标准键位去匹配。
 *
 * ============================================================
 * 判定方式（为什么不会误伤正常手柄）
 * ============================================================
 * Xbox 标准 / xpad 布局的手柄：X/Y 在 `0x133`/`0x134`，**不会**声明
 * `BTN_C`(0x132) 和 `BTN_Z`(0x135)，而且会声明 `BTN_SELECT`(0x13a)
 * 及之后的功能键。所以用「同时具备 0x132 与 0x135，且没有 0x13a」
 * 作为指纹，命中即认为它用的是顺序键位。
 */
internal object LegacyHidGamepad {

    /** 顺序键位布局一定有的"老式码" */
    private val LEGACY_MARKERS = setOf(0x132, 0x135)

    /** 顺序键位的十个连续码（少一个都不认） */
    private val SEQUENTIAL = (0x130..0x139).toSet()

    /** 标准 xpad 布局才会有的功能键码（出现即不是顺序键位） */
    private val STANDARD_FUNCTION_KEYS = setOf(0x13a, 0x13b, 0x13c, 0x13d, 0x13e)

    /**
     * 这台设备要不要重映射；要的话返回「原始码 → 标准码」。
     *
     * @return 空表 = 正常布局，不需要动
     */
    fun remapFor(caps: DeviceCapabilities?): Map<Int, Int> {
        if (caps == null || caps.direct || caps.keys.isEmpty()) return emptyMap()
        if (!caps.keys.containsAll(SEQUENTIAL)) return emptyMap()
        if (!caps.keys.containsAll(LEGACY_MARKERS)) return emptyMap()
        if (caps.keys.any { it in STANDARD_FUNCTION_KEYS }) return emptyMap()

        /*
         * 只把**位置对不上**的键换回标准码；A/B/Y 本来就一致，不动。
         *
         * ⚠️ 注意 0x134/0x135 同时也在"标准码"里（标准布局的 X/Z），
         * 但这份表只对命中指纹的设备生效，所以不会影响普通手柄。
         */
        return SEQUENTIAL_MAP
    }

    /**
     * 单个**扫描码**换位（Android KeyEvent 侧用）。
     *
     * 顺序键位设备的 Android 语义也是错的：内核按通用 HID 顺序报，
     * "物理 LB"的扫描码是 `0x134`（Android 会解析成 X）、"物理 Back"是
     * `0x136`（Android 会解析成 L1）。
     *
     * ⚠️ 只换原生掩码不换 KeyEvent 的话，合并时会**同时亮 LB 和 X** ——
     * 两边对同一个物理键给出了不同的位。这里与 `remapRawMask` 用同一张表。
     */
    fun remapCode(code: Int): Int = SEQUENTIAL_MAP[code] ?: code

    /**
     * 把**原生掩码**（语义位）从"顺序键位"翻译回标准位。
     *
     * 原生 cpp 是按标准 Xbox 布局解析的，遇到顺序键位设备时它会说：
     * `bit4`（标准 X 位）= 实际上的 LB，`bit2`（C）= X……所以要先换回来，
     * 再交给 `GamepadButtonResolver.merge()` 与 Android 语义合并。
     *
     * | 原生位 | 物理键（顺序键位设备） | 应换成 |
     * |---|---|---|
     * | `C(bit2)` | X | `WEST(bit4)` |
     * | `WEST(bit4)` | LB | `L1(bit6)` |
     * | `Z(bit5)` | RB | `R1(bit7)`（cpp 多数情况已丢弃） |
     * | `TL(bit6)` | Back | `SELECT(bit10)` |
     * | `TR(bit7)` | Start | `START(bit11)` |
     * | `TL2(bit8)` | Guide | `MODE(bit12)` |
     * | `TR2(bit9)` | L3 | `L3(bit13)` |
     */
    fun remapRawMask(mask: Int): Int {
        if (mask == 0) return 0
        /*
         * ⚠️ 必须**基于原始掩码**一次性算，不能"逐条 move"：
         * 源位与目标位会重叠（WEST→L1 之后，L1 又是 TL 的目标位），
         * 顺序执行会把刚搬过去的位再搬一次，两个键就串成一个。
         */
        val sources = intArrayOf(2, 4, 5, 6, 7, 8, 9)
        val targets = intArrayOf(4, 6, 7, 10, 11, 12, 13)
        var out = mask
        for (source in sources) out = out and (1 shl source).inv()
        for (index in sources.indices) {
            if (mask and (1 shl sources[index]) != 0) out = out or (1 shl targets[index])
        }
        return out
    }

    /* ============================================================
     * 只给测试用
     * ============================================================ */

    /** 与 [remapFor] 返回的那张表保持一致（测试用） */
    internal fun tableForTest(): Map<Int, Int> = SEQUENTIAL_MAP

    /** 与 [remapFor] 返回的那张表保持一致 */
    private val SEQUENTIAL_MAP: Map<Int, Int> = mapOf(
        0x132 to 0x134,
        0x134 to 0x136,
        0x135 to 0x137,
        0x136 to 0x13a,
        0x137 to 0x13b,
        0x138 to 0x13c,
        0x139 to 0x13d,
    )
}
