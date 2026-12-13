package com.something.sthkey.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.something.sthkey.ui.component.bitmapSpecOf

/**
 * **位图字体的柔光**：一块 `shadowColor` 的径向渐变，画在文字**后面**。
 *
 * ============================================================
 * ⚠️ 这是"已经接近正确"的那个实现，别再换方向
 * ============================================================
 * 用户原话："之前的一次对话就已经接近正确答案了：圆形阴影叠在字符后面。
 * 当时的问题只是太大了，仅此而已。"
 *
 * 所以本文件**保持那个形状与结构**，只把尺寸系数调小。
 *
 * ⚠️ 走过并被否掉的弯路（别再重复）：
 * | 方案 | 结果 |
 * |---|---|
 * | 老路 `DstOut` + 整层 `realBlur` | 颜色被抠洞层污染 → 柔光发白 |
 * | 抠洞层改黑 / 改阴影色 | 变黑不可见 / 与矢量路径不一致 |
 * | 多层同心实心圆角矩形 | 像一块背景，边缘明显 |
 * | 模糊一个实心圆角矩形 | 中心是实色、看不出柔光 |
 * | `BitmapFontText` 的 8 层偏移副本 | **阴影色字符围在字符后面，很诡异** |
 * | 环状渐变（中心透明） | 变成每个组件一个圆圈 |
 *
 * ============================================================
 * 为什么径向渐变这条路是对的
 * ============================================================
 * 颜色只有一个来源（`shadowColor`），中间不经过任何混合步骤
 * ⇒ 不会被别的层污染，颜色永远准确。
 *
 * 形状是"文字后面一块柔和的光斑"，而不是"贴字形的描边" ——
 * 位图字体是像素块，本来也糊不出字形轮廓。
 *
 * @param shadowSpanDp 柔光强度（dp，**已乘画布 scale**）
 * @param textWidthDp 文字盒宽（dp，已乘 scale）
 * @param textHeightDp 文字盒高（dp，已乘 scale）
 */
@Composable
fun BoxScope.BitmapSoftGlow(
    shadowColor: Color,
    shadowSpanDp: Float,
    textWidthDp: Float,
    textHeightDp: Float,
    offsetXDp: Dp = 0.dp,
    offsetYDp: Dp = 0.dp,
) {
    val span = shadowSpanDp.coerceAtLeast(0f)
    val textW = textWidthDp.coerceAtLeast(1f)
    val textH = textHeightDp.coerceAtLeast(1f)

    /*
     * ⚠️ 外扩系数 = **1**（曾经是 4，后来 2，用户都说太大）。
     *
     * 径向渐变本身就向外扩散，盒子再乘一个系数就过头了。
     * 现在只往外扩一个 `span`，光斑边缘正好落在文字盒外一点。
     */
    val glowW = textW + span * GLOW_EXPAND
    val glowH = textH + span * GLOW_EXPAND

    /*
     * ⚠️ 圆角：跟盒子短边走。
     *
     * 用户要求"矩形好一些"，所以用圆角矩形而不是圆形。
     * 但径向渐变本身是椭圆的（按盒子宽高比拉伸），叠上圆角后
     * 观感是"圆角矩形里的一团柔和光"。
     */
    val cornerPx = minOf(glowW, glowH) * GLOW_CORNER_RATIO

    Box(
        modifier = Modifier
            .matchParentSize()
            .offset(x = offsetXDp, y = offsetYDp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(glowW.dp, glowH.dp)
                .background(
                    brush = Brush.radialGradient(
                        /*
                         * 颜色停靠点：中心最浓、边缘透明。
                         *
                         * ⚠️ 0.5 处留一半不透明度，衰减才不会"一刀切"；
                         * 只给两端时中间是直线，看着发硬。
                         */
                        colorStops = arrayOf(
                            0.0f to shadowColor,
                            0.5f to shadowColor.copy(alpha = shadowColor.alpha * 0.55f),
                            1.0f to shadowColor.copy(alpha = 0f),
                        ),
                        /*
                         * ⚠️ `Infinity` = 渐变铺满整个盒子。
                         * 给具体半径会变成正圆，短边方向提前透明、
                         * 长边方向留空 —— 文字两头就没有光了。
                         */
                        radius = Float.POSITIVE_INFINITY,
                    ),
                    shape = RoundedCornerShape(cornerPx.dp),
                ),
        )
    }
}

/**
 * 光晕相对柔光半径的外扩倍数。
 *
 * ⚠️ 历史：4 → 2 → **1**。每一档用户都反馈"太大"。
 * 径向渐变自身就会向外扩散，所以盒子不必再放大太多。
 */
private const val GLOW_EXPAND = 1f

/**
 * 圆角比例（相对盒子短边）。
 *
 * ⚠️ 不做正圆 —— 用户原话"圆形不太合适，矩形好一些"。
 */
private const val GLOW_CORNER_RATIO = 0.35f

/**
 * **配置里的字体会不会真的按位图渲染** —— 柔光分流必须用它判断。
 *
 * ⚠️ 不能简化成 `bitmapFontId.isNotBlank()`：
 * 渲染时**逐段判断**（`canRenderAsBitmap`），文字里有图集没有的字符就回退矢量字体。
 * 若分流只看 id 非空 → 矢量字体被套上位图的光晕。
 */
fun willRenderAsBitmap(bitmapFontId: String?, texts: List<String>): Boolean {
    if (bitmapFontId.isNullOrBlank()) return false
    val spec = bitmapSpecOf(bitmapFontId) ?: return false
    if (texts.isEmpty()) return false
    return texts.all { canRenderAsBitmap(it, spec) }
}
