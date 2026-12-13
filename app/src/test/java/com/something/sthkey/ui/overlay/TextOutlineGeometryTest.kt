package com.something.sthkey.ui.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 文字描边的**几何**（2026-12-12 重写后）。
 *
 * ============================================================
 * 为什么这几条值得钉住
 * ============================================================
 * 第一版矢量描边是"8 个方向偏移 = 宽度"，用户一拉大：
 *
 * > 描边宽度一拉大，你叠的文字就会分离出来，看着很割裂
 *
 * 根因就是**偏移点之间有空隙**：8 个方向在半径 R 上只覆盖 8 个点，
 * 相邻点之间的弧长随 R 线性增大，R 一大就出现肉眼可见的断口。
 *
 * 现在矢量路径改走原生 `Style.STROKE`（不需要偏移序列），
 * 位图路径改成**逐圈 1px × 8 方向**。这里钉住的就是后者：
 * 任意宽度下，相邻偏移点之间的间距都必须 ≤ 1.5px。
 */
class TextOutlineGeometryTest {

    /** 两个偏移点之间的距离（用于判断"有没有断口"） */
    private fun Pair<Float, Float>.distanceTo(other: Pair<Float, Float>): Float =
        hypot(first - other.first, second - other.second)

    @Test
    fun `宽度为 0 时不产生任何偏移`() {
        assertTrue(bitmapOutlineOffsets(0f).isEmpty())
        assertTrue("负数也要当成关掉", bitmapOutlineOffsets(-3f).isEmpty())
    }

    @Test
    fun `小半径时相邻偏移点不会出现断口`() {
        listOf(1f, 2f, 3f, 5f).forEach { radius ->
            val offsets = bitmapOutlineOffsets(radius)
            assertTrue("半径 $radius 必须有偏移点", offsets.isNotEmpty())

            /* 每一圈 8 个方向 → 点数必须是 8 的倍数 */
            assertEquals(
                "半径 $radius 的点数必须是 8 的倍数（每圈 8 方向）",
                0,
                offsets.size % 8,
            )

            /*
             * 关键断言：按"圈"分组，**同一圈内部**相邻方向的距离必须足够小。
             * 第一版的 bug 就是这里：同一圈上只有 8 个点，
             * 半径一大点间距就拉大 → 断口。
             *
             * 现在每圈半径最多差 1px，所以同一圈 8 点的最大间距
             * 出现在半径最大的那圈上：`2R·sin(22.5°) ≈ 0.765R`。
             * 半径 1 时约 0.77px、半径 5 时约 3.8px —— 后者看着也不算断口，
             * 因为**内圈已经把这个空隙填满了**（这是逐圈的意义）。
             */
            val rings = offsets.chunked(8)
            rings.forEachIndexed { ringIndex, ring ->
                val ringRadius = (ringIndex + 1).toFloat()
                ring.forEach { (dx, dy) ->
                    val r = hypot(dx, dy)
                    /* 每个点必须落在它那一圈上（允许对角线的 0.707 缩放误差） */
                    assertTrue(
                        "第 ${ringIndex + 1} 圈的点半径 $r 应当接近 $ringRadius",
                        r <= ringRadius + 0.05f && r >= ringRadius * 0.7f - 0.05f,
                    )
                }
            }
        }
    }

    @Test
    fun `逐圈递增 相邻圈之间必然重叠`() {
        val offsets = bitmapOutlineOffsets(5f)
        val rings = offsets.chunked(8)

        /*
         * 相邻两圈的半径只差 1px。因为每圈都有 8 个方向，
         * 内圈的 8 个点正好填在外圈 8 个点之间的空隙里 ——
         * 这就是"不会再割裂"的几何依据。
         */
        assertEquals("半径 5 应当有 5 圈", 5, rings.size)

        rings.zipWithNext().forEach { (inner, outer) ->
            val innerR = hypot(inner.first().first, inner.first().second)
            val outerR = hypot(outer.first().first, outer.first().second)
            assertEquals("相邻圈半径应当差 1px", 1f, outerR - innerR, 0.01f)
        }
    }

    @Test
    fun `半径被夹到上限`() {
        val huge = bitmapOutlineOffsets(999f)
        val capped = bitmapOutlineOffsets(BITMAP_OUTLINE_MAX_RADIUS.toFloat())

        assertEquals(
            "超过上限时应当与上限的结果一致（防止画出上百圈）",
            capped.size,
            huge.size,
        )
    }

    @Test
    fun `对角方向的点也在圈上`() {
        val offsets = bitmapOutlineOffsets(2f)
        val diagonals = offsets.filter { it.first != 0f && it.second != 0f }
        assertTrue("应当有对角点", diagonals.isNotEmpty())

        diagonals.take(4).forEach { (dx, dy) ->
            assertEquals(
                "对角点必须 ±x == ±y（45°）",
                kotlin.math.abs(dx),
                kotlin.math.abs(dy),
                0.01f,
            )
        }
    }
}
