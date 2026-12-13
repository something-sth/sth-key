package com.something.sthkey.ui.overlay

import android.graphics.Paint
import android.text.Layout as AndroidLayout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.something.sthkey.core.log.AppLog
import kotlin.math.ceil

/**
 * **带文字描边**的一行矢量文字 —— 原生 `Paint.Style.STROKE` 描边。
 *
 * ============================================================
 * 为什么这么写（六轮踩坑后的结论，务必看）
 * ============================================================
 * 初版用"同文叠画 8 方向"伪造描边，宽度一粗就割裂。改成原生描边后又连续
 * 出现了崩溃、字体失效、位置右偏、单字符偏移、NaN 不渲染等一系列问题。
 * 全部根因可以归成两类：
 *
 * ### ① 原生 API 的硬性约束
 * | 约束 | 后果 |
 * |---|---|
 * | `TextUnit.toPx()` 只接受 **Sp** | `Unspecified` / `Em` 直接抛异常 |
 * | `Paint.letterSpacing` **只接受非负** | 设成负数 → 整支画笔测量退化成 `NaN` → 整段不渲染 |
 * | `StaticLayout` 宽度过大 | 行宽累加溢出成 `NaN` → 画到 NaN 坐标 → 丢弃 |
 *
 * ### ② 两套引擎各量了一次（这是"右偏"的真正原因）
 * | 谁 | 用什么量 | 决定了什么 |
 * |---|---|---|
 * | Compose `Text`（占位） | Compose 字体管线 | `Box` 尺寸 / 居中基准 |
 * | `StaticLayout`（真正画的） | `Paint` | 文字画在哪 |
 *
 * 两者字体度量口径不同，差值就是那个"向右的偏移"。在 `dx` 里找补偿
 * 永远对不齐 —— 所以现在**只用一套数**，见下。
 *
 * ============================================================
 * 现在的做法：**一套测量，一套绘制**
 * ============================================================
 * 1. 用 `Paint` 量文字（`measureWithPaint`）：得到宽度与高宽；
 * 2. 用 `requiredSize` 把节点尺寸**钉死**成这个测量值；
 * 3. 用**同一个宽度**建 `StaticLayout` 并 `ALIGN_CENTER`；
 * 4. 绘制时只做垂直微调，水平方向**不平移**。
 *
 * 因为 `Box` 的尺寸就是 `Paint` 量出来的，而 `StaticLayout` 用的也是它，
 * 两套数合一，居中只发生一次，不可能再偏。
 *
 * ============================================================
 * 与其他组件的关系
 * ============================================================
 * - 键盘 / 手柄 / 触屏：经 `KeyGrid.OutlinedVectorText` 调用；
 * - 自定义 Key：经 `CustomKeyGrid.OutlinedComponentLine` 调用；
 * 两处共用这一个实现，所以描边观感必然一致。
 */
@Composable
internal fun OutlinedNativeText(
    text: String,
    color: Color,
    /**
     * 字号（**px**）。
     *
     * ⚠️ 调用方必须用 `TextUnit.toPx()` 从 **sp** 换算，不能自己 `值 × density`
     * —— Compose 的 sp 还乘了系统字体缩放（`fontScale`）。
     */
    fontSizePx: Float,
    /** 字体 id；`null`/空 = 系统默认 */
    fontId: String?,
    /** 字间距（em 倍数）。**负值会被夹到 0**，见 [safeLetterSpacing] */
    letterSpacingEm: Float = 0f,
    /** 行高（px）；`null` = 用字号本身 */
    lineHeightPx: Float? = null,
    modifier: Modifier = Modifier,
    /**
     * 文字描边宽度（**dp**）；0 = 不画描边。
     *
     * ⚠️ `Paint.setStrokeWidth` 的参数是**笔画总宽**，描边向外只扩一半，
     * 所以内部传 `2 × width` 才与滑块的"向外多粗"一致。
     */
    textOutlineWidthDp: Float = 0f,
    /** 文字描边颜色 */
    textOutlineColor: Color = Color.Transparent,
) {
    if (text.isEmpty()) return

    val density = LocalDensity.current
    val typeface = remember(fontId) { TypefaceResolver.of(fontId) }
    val safeLetterSpacing = remember(letterSpacingEm) { safeLetterSpacing(letterSpacingEm) }

    /* 尺寸：**只用 Paint 量这一套数**，见类注释 */
    val metrics = remember(text, fontSizePx, typeface, safeLetterSpacing, lineHeightPx) {
        measureWithPaint(
            text = text,
            fontSizePx = fontSizePx,
            typeface = typeface,
            letterSpacingEm = safeLetterSpacing,
            lineHeightPx = lineHeightPx,
        )
    }

    /*
     * ⚠️ **`layout` 在组合期就建好**，节点尺寸直接用它的 `height`。
     *
     * 之前节点高度是"`lineHeight × 行数`"，而绘制用的是 `StaticLayout` 自己算的高度 ——
     * 两者不等时文字会被裁掉一截或底部多留白。现在**同一个 layout 同时决定
     * 尺寸和绘制**，不可能对不上。
     */
    val layout = remember(text, fontSizePx, typeface, safeLetterSpacing, lineHeightPx, metrics) {
        buildLayout(
            text = text,
            fontSizePx = fontSizePx,
            typeface = typeface,
            letterSpacingEm = safeLetterSpacing,
            lineHeightPx = lineHeightPx,
            align = AndroidLayout.Alignment.ALIGN_CENTER,
            widthPx = metrics.widthPx,
        )
    }

    val outlineWidthPx = with(density) { textOutlineWidthDp.dp.toPx() }

    /* 两支笔：描边 + 填充（都开抗锯齿，细描边最吃这个） */
    val strokePaint = remember {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    val fillPaint = remember {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }

    Box(
        modifier = modifier
            /*
             * 尺寸：**宽度用 `Paint` 测量值，高度用 `StaticLayout` 的实际高度**。
             *
             * ⚠️ 两者分别来自"量的"和"画的"这套唯一数据 ——
             * 宽度必须用 `measureText`（`StaticLayout` 的宽度是排版上限，
             * 不是文字实际宽度），高度必须用 `layout.height`（它已含行距与基线）。
             */
            .requiredSize(
                width = with(density) { metrics.widthPx.toDp() },
                height = with(density) { layout.height.toFloat().toDp() },
            )
            .drawWithContent {
                /*
                 * ⚠️ `drawWithContent` 而不是 `drawBehind`：
                 * 后者画在内容之前，节点尺寸尚未生效时代码可能拿到 0 宽的画布
                 * （自定义 Key 上曾经整段被裁掉）。先 `drawContent()` 再来画。
                 */
                drawContent()
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas

                    native.save()
                    /*
                     * ⚠️ **不平移**。
                     *
                     * 节点尺寸已经等于 `layout` 的测量结果（宽用 `measureText`、
                     * 高用 `layout.height`），而 `StaticLayout` 的
                     * `getLineBaseline()` 已经是含 `ascent` 的正确基线 ——
                     * 任何 `translate` 都是**多加的偏移**，会整体推歪。
                     *
                     * 上一版就是在垂直方向加了
                     * `((lineHeight - glyphHeight) / 2 - fm.ascent)`，
                     * 因为 `ascent` 是负数，等于下移了整整一个字高，
                     * 用户看到"向下偏，而且所有样式都偏"。
                     */

                    if (outlineWidthPx > 0f && textOutlineColor.alpha > 0f) {
                        strokePaint.typeface = typeface
                        strokePaint.textSize = fontSizePx
                        strokePaint.letterSpacing = safeLetterSpacing
                        strokePaint.color = textOutlineColor.toArgb()
                        /* 2 倍：`setStrokeWidth` 是笔画总宽，向外只扩一半 */
                        strokePaint.strokeWidth = outlineWidthPx * 2f
                        drawLayoutText(native, layout, text, strokePaint)
                    }

                    fillPaint.typeface = typeface
                    fillPaint.textSize = fontSizePx
                    fillPaint.letterSpacing = safeLetterSpacing
                    fillPaint.color = color.toArgb()
                    drawLayoutText(native, layout, text, fillPaint)

                    native.restore()
                }
            },
    )
}

/**
 * 字间距的**安全检查**。
 *
 * ⚠️⚠️ 这是"字符完全看不见"那一轮的根因：
 * 自定义 Key 的字间距下限是 **-30%**（转 em 为 `-0.3`），
 * 而原生 `Paint.letterSpacing` **只接受非负值** —— 设成负数后
 * 这支画笔的 `measureText` 与 `StaticLayout` 内部测量全部退化成 `NaN`，
 * 文字被画到 NaN 坐标，Skia 直接丢弃。
 *
 * 键盘样式的字距通常是 0，所以那边一直正常。
 *
 * ⚠️ 负字距在原生绘画里**无法表达**（Compose 支持、`Paint` 不支持），
 * 这里只能夹到 0：宁可负字距在描边态失效，也不能整段消失。
 */
internal fun safeLetterSpacing(em: Float): Float =
    if (em.isFinite()) em.coerceAtLeast(0f) else 0f

/** `Paint` 量出来的文字宽度 */
internal data class TextMetrics(
    val widthPx: Float,
)

/**
 * **只用 `Paint` 量一次文字**，宽度 / 高度 / 垂直偏移都从这一套数来。
 *
 * 这是第六轮的结论：只要"量的"和"画的"不是同一套数，就必然偏。
 * 所以这里不碰 Compose 的 `Text`，全部用 `Paint`。
 */
internal fun measureWithPaint(
    text: String,
    fontSizePx: Float,
    typeface: android.graphics.Typeface?,
    letterSpacingEm: Float,
    lineHeightPx: Float?,
): TextMetrics {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize = fontSizePx
        this.typeface = typeface
        /* 同 [safeLetterSpacing]：负值会让整支笔测量崩成 NaN */
        this.letterSpacing = safeLetterSpacing(letterSpacingEm)
    }

    val lines = text.split('\n')
    val measured = lines.maxOfOrNull { paint.measureText(it) } ?: 0f

    /*
     * ⚠️ `measureText` 理论上不会为负，但异常画笔会返回 NaN —— 挡住，
     * 否则宽度 NaN 会让 `requiredSize` 崩。
     */
    val width = if (measured.isFinite() && measured > 0f) {
        /* 留一点余量：描边会向外扩 `outlineWidth`，字形也可能有侧边距 */
        measured + fontSizePx * 0.5f
    } else {
        fontSizePx
    }

    /*
     * ⚠️ 这里**不再算高度**（2026-12-12 第七轮）。
     *
     * 节点高度直接用 `layout.height`（见调用方），保证"量的高度"与
     * "画的高度"是同一个数；这里再算一遍 `lineHeight × 行数` 只会引入偏差。
     */

    /*
     * ============================================================
     * ⚠️⚠️ 垂直偏移**只能是 0**（2026-12-12 第七轮）
     * ============================================================
     * 上一版这里算了：
     *
     * ```kotlin
     * ((lineHeight - glyphHeight) / 2f - fm.ascent).coerceAtLeast(0f)
     * ```
     *
     * `fm.ascent` 是**负数**（约等于 `-fontSize`），所以 `- fm.ascent`
     * 等于**加了一整个字号的高度** → 文字整体下移一大截。
     * 用户实测："这回不是向右了，是向下偏，而且其他样式也有这个问题" ——
     * 因为所有样式都走这一段。
     *
     * 而 `StaticLayout` **自己已经处理好了基线**：
     * - `getLineBaseline(0)` 就是正确的基线（含 ascent）；
     * - `layout.height` 就是完整排版高度。
     *
     * 我们只需要把 layout 在节点里**原样画**，不需要任何垂直补偿。
     * 如果将来真需要微调，也应该基于 `layout.height` 与节点高度之差，
     * 绝不能再用 `FontMetrics.ascent`（它与 `StaticLayout` 的口径不同）。
     */
    return TextMetrics(widthPx = width)
}

/**
 * 构造 `StaticLayout`。
 *
 * ⚠️ 宽度**必须有限**：`Int.MAX_VALUE` 或超大的常数会让内部浮点累加
 * 溢出成 `NaN`，`getLineWidth` 返回 NaN，随后画到 NaN 坐标 → 整段被丢弃
 * （用户实测的"文字和描边全消失"）。
 *
 * @param widthPx 排版宽度（像素）。必须是一个**有限正数**
 */
private fun buildLayout(
    text: String,
    fontSizePx: Float,
    typeface: android.graphics.Typeface?,
    letterSpacingEm: Float,
    lineHeightPx: Float?,
    align: AndroidLayout.Alignment,
    widthPx: Float,
): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize = fontSizePx
        this.typeface = typeface
        this.letterSpacing = safeLetterSpacing(letterSpacingEm)
    }

    val safeWidth = ceil(widthPx).toInt().coerceIn(1, Int.MAX_VALUE - 1)

    return StaticLayout.Builder
        .obtain(text, 0, text.length, paint, safeWidth)
        .setAlignment(align)
        .setIncludePad(false)
        .apply {
            if (lineHeightPx != null && lineHeightPx.isFinite() && lineHeightPx > 0f) {
                val extra = lineHeightPx - fontSizePx
                setLineSpacing(extra.coerceAtLeast(0f), 1f)
            }
        }
        .build()
}

/**
 * 逐行绘制（描边与填充各调一次，**位置必须完全一致**）。
 *
 * 不用 `StaticLayout.draw` 的原因：它内部那支 `TextPaint` 只能画一遍填充，
 * 没法"先描边再填充"。逐行 `drawText` 与参考实现一致，只多一个循环。
 */
private fun drawLayoutText(
    canvas: android.graphics.Canvas,
    layout: StaticLayout,
    text: CharSequence,
    paint: Paint,
) {
    for (line in 0 until layout.lineCount) {
        val start = layout.getLineStart(line)
        val end = layout.getLineEnd(line)
        if (end <= start) continue
        val x = layout.getLineLeft(line)
        val baseline = layout.getLineBaseline(line).toFloat()
        canvas.drawText(text, start, end, x, baseline, paint)
    }
}

/** 位图字体的描边半径上限（见 [bitmapOutlineOffsets]） */
internal const val BITMAP_OUTLINE_MAX_RADIUS = 24

/**
 * 位图字体的描边偏移序列（**步长 1px 的多圈**）。
 *
 * ============================================================
 * 为什么不再只用"8 个方向"
 * ============================================================
 * 位图字形是贴图，没有矢量轮廓，用不了 `Paint.Style.STROKE`，
 * 只能用"偏移副本堆叠"近似。但**副本怎么摆**很关键：
 *
 * | 摆法 | 效果 |
 * |---|---|
 * | 8 个方向、偏移 = 宽度 | 宽度一大就出现 8 段缝隙（用户："割裂"） |
 * | **每 1px 一圈、每圈 8 方向** | 任意宽度都连续，边缘只差 1px 台阶 |
 *
 * 半径 24px 以内逐圈铺，再大只铺外圈 —— 那时描边已很粗，内圈缺失看不出来。
 */
internal fun bitmapOutlineOffsets(radiusPx: Float): List<Pair<Float, Float>> {
    if (radiusPx <= 0f || !radiusPx.isFinite()) return emptyList()
    val r = radiusPx.coerceAtMost(BITMAP_OUTLINE_MAX_RADIUS.toFloat())
    val rings = ceil(r).toInt().coerceAtLeast(1)
    val out = ArrayList<Pair<Float, Float>>(rings * 8)
    for (ring in 1..rings) {
        val radius = ring.toFloat()
        if (radius > r + 0.5f) break
        out += (-radius) to 0f
        out += radius to 0f
        out += 0f to (-radius)
        out += 0f to radius
        val d = radius * 0.7071f
        out += (-d) to (-d)
        out += d to (-d)
        out += (-d) to d
        out += d to d
    }
    return out
}
