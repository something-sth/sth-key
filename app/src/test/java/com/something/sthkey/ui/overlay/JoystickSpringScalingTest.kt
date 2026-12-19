package com.something.sthkey.ui.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摇杆弹簧的时间缩放（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这组测试钉住的是一个**算错了很久**的公式
 * ============================================================
 * 之前的缩放是 `stiffness × k`、`damping × k`（同乘 k）。
 * 对一个二阶弹簧，这会让**阻尼比** ζ 随平滑时间变化：
 *
 * | `smoothingMs` | ζ | 状态 |
 * |---|---|---|
 * | 20~40 | 1.74 ~ 1.23 | 过阻尼（发粘） |
 * | 60（默认） | 1.00 | 临界 |
 * | 100+ | 0.78 ~ 0.45 | **欠阻尼（来回晃）** |
 *
 * 也就是"滑块往右调更平滑"反而从发粘变成**弹**。
 *
 * 正确的时间缩放（t → k·t）是：**stiffness ∝ k²、damping ∝ k**。
 * ζ = c / (2√s) 才会**恒定**。
 *
 * ⚠️ 这些测试复算的是 `Joystick.kt` 里那两行公式。
 * 改公式时必须同步改这里 —— 否则测试会"通过但没在测真实代码"。
 */
class JoystickSpringScalingTest {

    private val stiffnessBase = 120f
    private val dampingBase = 22f
    private val referenceMs = 60f

    /** 复算渲染层的缩放结果 */
    private fun scale(ms: Float): Pair<Float, Float> {
        val k = (referenceMs / ms.coerceAtLeast(1f)).coerceIn(0.15f, 6f)
        return (stiffnessBase * k * k) to (dampingBase * k)
    }

    private fun dampingRatio(stiffness: Float, damping: Float) =
        damping / (2f * kotlin.math.sqrt(stiffness))

    /** 默认参考点（ms = 60, k = 1）下的阻尼比 */
    private val baseZeta =
        dampingRatio(stiffnessBase, dampingBase)

    @Test
    fun `默认平滑时间下阻尼比接近临界`() {
        val (s, c) = scale(60f)
        val zeta = dampingRatio(s, c)
        assertTrue("默认阻尼比应接近 1，实际 $zeta", zeta in 0.9f..1.1f)
    }

    @Test
    fun `阻尼比不随平滑时间变化`() {
        /*
         * ⚠️ 这就是本次修的 bug：原来同乘 k 时 ζ 从 1.74 漂到 0.45。
         * 现在应当**在任何 ms 下都等于参考值**（只在 k 被夹到 0.15..6 的
         * 边缘处可能因浮点误差略有出入）。
         */
        for (ms in listOf(20f, 40f, 60f, 100f, 150f, 200f, 300f)) {
            val (s, c) = scale(ms)
            val zeta = dampingRatio(s, c)
            assertEquals(
                "ms=$ms 的阻尼比应恒等于参考值",
                baseZeta,
                zeta,
                0.02f,
            )
        }
    }

    @Test
    fun `平滑时间越大弹簧越软`() {
        /*
         * 方向**不能反**：ms 越大 → k 越小 → stiffness 越小（追得越慢）。
         * 用户说的是"平滑时间"，调大就该更柔。
         */
        val (sFast, _) = scale(20f)
        val (sSlow, _) = scale(300f)
        assertTrue("平滑时间越大 stiffness 应越小", sSlow < sFast)
    }

    @Test
    fun `k 被夹到边界时不崩`() {
        /*
         * `coerceIn(0.15f, 6f)` 是为了防止滑块极端值把弹簧推到发散。
         * ms 极小（1）→ k 很大被夹到 6；ms 极大（10000）→ k 很小被夹到 0.15。
         */
        val (sSmall, cSmall) = scale(1f)
        val (sBig, cBig) = scale(10000f)
        assertTrue("k 夹到 6 后 stiffness 仍有限", sSmall.isFinite() && sSmall > 0f)
        assertTrue("k 夹到 0.15 后 stiffness 仍有限", sBig.isFinite() && sBig > 0f)
        assertTrue("damping 也是有限的", cSmall.isFinite() && cBig.isFinite())
    }
}
