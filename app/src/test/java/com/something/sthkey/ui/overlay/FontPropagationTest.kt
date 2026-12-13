package com.something.sthkey.ui.overlay

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文字描边**必须把配置里的字体 id 传到原生绘制层**（2026-12-12 回归）。
 *
 * ============================================================
 * 为什么用"读源码"这种形式测
 * ============================================================
 * 这个 bug 没法用纯函数测出来：
 *
 * - Compose 的 `Text` 吃 `FontFamily`，走得好好的；
 * - 文字描边走 `StaticLayout` + `Paint`，只认 `Typeface`；
 * - 两者**不通用**，必须额外把 `fontId` 传下去。
 *
 * 我第一版在调用点写死了 `fontId = null`，注释还写着"矢量分支用常规字体" ——
 * 编译不报错、位图字体也正常，只有"选了矢量字体却全是默认字体"这一个表现。
 * 用户实测才发现。
 *
 * 所以这里直接查调用点：**不许再出现 `fontId = null` 把配置吞掉**。
 */
class FontPropagationTest {

    private fun source(relative: String): String {
        /*
         * 单测的工作目录是模块根（app/），源码在 src/main/java 下。
         * 两个候选都试一下，避免因为 Gradle 工作目录差异而假红。
         */
        val candidates = listOf(
            File("src/main/java/$relative"),
            File("app/src/main/java/$relative"),
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("找不到源文件：$relative（工作目录=${File(".").absolutePath}）")
    }

    /**
     * 剥掉注释，只留**代码**。
     *
     * ⚠️ 必须剥：这些注释里本来就写着"曾经写成 `fontId = null`"，
     * 不剥的话在描述 bug 的同时又把断言弄红了 —— 我第一版就栽在这。
     */
    private fun codeOnly(text: String): String =
        text.replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `KeyGrid 的矢量描边调用点必须传配置字体`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/KeyGrid.kt"))

        assertTrue(
            "⛔ KeyGrid 里不该再出现 `fontId = null` —— 那会让矢量描边强制用默认字体。",
            !code.contains("fontId = null"),
        )
        assertTrue(
            "KeyGrid 必须把 config.fontId 传给 KeyLabelText（否则矢量描边拿不到字体）",
            code.contains("fontId = config.fontId"),
        )
    }

    @Test
    fun `CustomKeyGrid 的矢量描边调用点必须传组件字体`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/CustomKeyGrid.kt"))

        assertTrue(
            "⛔ CustomKeyGrid 里不该再出现 `fontId = null`",
            !code.contains("fontId = null"),
        )
        assertTrue(
            "CustomKeyGrid 必须把 style.fontId 传下去",
            code.contains("fontId = style.fontId"),
        )
    }

    @Test
    fun `原生绘制组件不允许自己撑满宽度`() {
        /*
         * 用户实测："字符位置全部严重偏移，且跟随悬浮窗整体缩放动态变化"。
         *
         * 成因是 `OutlinedNativeText` 用 `fillMaxWidth` + `contentAlignment`
         * 自己居中，把外层 `Modifier.offset` 算好的位置覆盖掉了。
         * 这里钉住：**代码里**不许再出现 `fillMaxWidth`。
         */
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))
        assertTrue(
            "⛔ OutlinedNativeText 不能用 fillMaxWidth —— 会覆盖外层的偏移布局",
            !code.contains("fillMaxWidth"),
        )
    }

    /**
     * 用户实测："文字描边一打开，文字和描边全消失"。
     *
     * 根因：`StaticLayout` 宽度传了 `Int.MAX_VALUE`，
     * `layout.width` 随之接近上限，居中算式 `(size.width - layout.width) / 2`
     * 得到超大负数，`translate` 把文字推到屏幕外。
     *
     * 现在宽度有限、且对齐用 `ALIGN_NORMAL` + 真实行宽居中。
     */
    @Test
    fun `StaticLayout 不能使用无限宽度`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))

        assertTrue(
            "⛔ buildLayout 的宽度不许传 Int.MAX_VALUE —— 会让居中算出极大负数，文字消失",
            !code.contains("Int.MAX_VALUE,"),
        )
        assertTrue(
            "⛔ 不许再用 `size.width - layout.width` 算水平平移（那是文字消失的直接成因）",
            !code.contains("size.width - layout.width"),
        )
    }

    /**
     * 用户实测："字符向右偏"、"单个字符右移、多字符不居中"。
     *
     * ============================================================
     * 六轮之后才定位到的真正结构问题
     * ============================================================
     * 同一段文字被**两套引擎各量了一次**：
     *
     * | 谁 | 用什么量 | 决定了什么 |
     * |---|---|---|
     * | Compose `Text`（占位） | Compose 字体管线 | `Box` 尺寸与居中基准 |
     * | `StaticLayout`（真正画的） | `Paint` | 文字画在哪 |
     *
     * 两者字体度量口径不同，差值就是那个右偏。在 `dx` 里找补偿永远对不齐 ——
     * 所以以前每一版都"看着修好了"，换个字号/字体/字距又偏。
     *
     * 现在的做法是**一套测量**：`measureWithPaint` 量出宽度 →
     * `requiredSize` 钉死节点尺寸 → `StaticLayout` 用同一个宽度 →
     * 水平方向不平移。
     */
    @Test
    fun `尺寸必须用 Paint 量 且水平不许自动平移`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))

        assertTrue(
            "必须用 measureWithPaint 量尺寸（唯一一套数）",
            code.contains("measureWithPaint("),
        )
        assertTrue(
            "节点尺寸必须用 requiredSize 钉死成测量值",
            code.contains("requiredSize("),
        )
        assertTrue(
            "⛔ 不许自己算水平平移 —— 任何 dx 补偿都是在两套度量间找补偿，必然偏",
            !code.contains("translate(dx"),
        )
        assertTrue(
            "水平居中由 StaticLayout 在同一宽度上完成",
            code.contains("ALIGN_CENTER"),
        )
        assertTrue(
            "排版宽度不许夹下限（会让单字符在更宽画布上居中）",
            !code.contains("coerceAtLeast(fontSizePx * 2f)"),
        )
    }

    /**
     * 用户实测："这回不是向右了，是向下偏，而且其他样式也有这个问题"。
     *
     * 根因是垂直方向**多加了一次偏移**：
     *
     * ```kotlin
     * ((lineHeight - glyphHeight) / 2f - fm.ascent).coerceAtLeast(0f)
     * ```
     *
     * `FontMetrics.ascent` 是**负数**（约 `-fontSize`），`- fm.ascent`
     * 等于加了整整一个字高 → 文字整体下移。而 `StaticLayout` 的
     * `getLineBaseline()` **已经包含了 ascent**，不需要再补。
     *
     * 现在：节点高度 = `layout.height`，垂直方向**零平移**。
     */
    @Test
    fun `垂直方向不许额外平移 基线由 StaticLayout 负责`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))

        assertTrue(
            "⛔ 不许用 FontMetrics.ascent 算垂直偏移 —— 它会多加一个字高，文字下移",
            !code.contains("fm.ascent") && !code.contains("fontMetrics.ascent"),
        )
        assertTrue(
            "⛔ 不许出现任何 translate(0f, …) —— 节点高度已等于 layout.height，再平移必偏",
            !code.contains("translate(0f,"),
        )
        assertTrue(
            "节点高度必须用 layout.height（与绘制同一套数）",
            code.contains("layout.height"),
        )
    }

    /**
     * 用户实测：自定义 Key + 矢量字体 + 文字描边 → 字符直接消失。
     *
     * 诊断日志给出的铁证：
     * ```
     * container=0.0x63.0 layout=100000x63 textWidth=NaN dx=NaN dy=0.0
     * ```
     *
     * `StaticLayout.getLineWidth()` 在排版宽度过大时会溢出成 `NaN`，
     * 于是 `dx` 也是 `NaN`，`translate(NaN, y)` 让 Skia **整段丢弃**。
     *
     * 现在：排版宽度用 `measureText` 量出的真实宽度；
     * `NaN` 一律被 `isFinite()` 挡住，并用 `measureText` 兜底。
     */
    @Test
    fun `描边绘制必须挡住 NaN 平移`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))

        assertTrue(
            "⛔ 不许再给 StaticLayout 传超大的固定排版宽度 —— 会让行宽溢出成 NaN",
            !code.contains("100_000f") && !code.contains("100000f"),
        )
        assertTrue(
            "排版宽度必须由 measureText 量出（真实文字宽度 + 余量）",
            code.contains("measureText("),
        )
        assertTrue(
            "getLineWidth 的结果必须先判 isFinite —— NaN 会让整段文字被丢弃",
            code.contains("isFinite()"),
        )
    }

    /**
     * 用户实测：自定义 Key + 矢量字体 + 文字描边 → 字符完全看不见。
     *
     * 诊断日志的铁证是 **`measured=NaN`** —— `Paint.measureText()` 对任何文字
     * 都返回 NaN，说明**画笔本身坏了**，不是排版或位置问题。
     *
     * 真因：自定义 Key 的字间距滑块下限是 **-30%**（转 em 为 `-0.3`），
     * 而原生 `Paint.letterSpacing` **只接受非负值**。设成负数后整支 Paint
     * 的测量全部退化，`StaticLayout` 也跟着废掉，文字被画到 NaN 坐标上。
     *
     * 键盘样式字距通常为 0，所以那边一直正常 —— 这解释了"为什么只有自定义 Key"。
     */
    @Test
    fun `letterSpacing 必须夹到非负 否则整支 Paint 会返回 NaN`() {
        val code = codeOnly(source("com/something/sthkey/ui/overlay/OutlinedNativeText.kt"))

        assertTrue(
            "⛔ 不许把 letterSpacingEm 直接赋给 Paint.letterSpacing —— 负值会让测量变 NaN",
            !code.contains("this.letterSpacing = letterSpacingEm"),
        )
        assertTrue(
            "必须有一个 safeLetterSpacing（有限值 + 夹到非负）",
            code.contains("safeLetterSpacing") && code.contains("coerceAtLeast(0f)"),
        )
        assertTrue(
            "strokePaint / fillPaint 的 letterSpacing 都必须用安全值",
            !code.contains("strokePaint.letterSpacing = letterSpacingEm") &&
                !code.contains("fillPaint.letterSpacing = letterSpacingEm"),
        )
    }
}
