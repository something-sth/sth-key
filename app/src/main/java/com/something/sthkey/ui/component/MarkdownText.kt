package com.something.sthkey.ui.component

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

/**
 * **带 `**加粗**` 支持的文本**（2026-12-12）。
 *
 * ============================================================
 * 为什么需要它
 * ============================================================
 * 项目里大量文案用了 `**关键词**` 这种 Markdown 加粗写法 ——
 * 更新公告、摇杆说明、CJK 诊断、按键绑定提示……
 *
 * 但**只有公告**弹窗解析了它，其它地方直接 `Text(string)`，
 * 于是用户看到的是字面的 `**` 星号（用户反馈："大部分对话框没有兼容
 * markdown，编辑器设置里却使用了星号加粗"）。
 *
 * 两条路：① 把所有 `**` 删掉；② 加统一支持。
 * 选 ②：`**` 在这些文案里**有真实作用**（强调"点击次数会相加"
 * 这类容易看错的规则），删掉反而丢信息。
 *
 * ============================================================
 * 支持范围
 * ============================================================
 * | 标记 | 支持 | 原因 |
 * |---|---|---|
 * | `**粗体**` | ✅ | 项目里实际用到的只有这一种 |
 * | `` `代码` `` | ❌ | 等宽字体在这些说明里没有意义 |
 * | `#` / `-` | ❌ | 内容自带结构与「·」前缀，再加一层会乱 |
 *
 * ⚠️ 未配对的 `**`（写错时）**原样保留** —— 宁可显示字面星号，
 * 也不要吞掉后面的文字。
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    /** ⚠️ 传了它会覆盖 fontSize / fontWeight，与 Material3 `Text` 的语义一致 */
    style: TextStyle = LocalTextStyle.current,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text = rememberMarkdown(text),
        modifier = modifier,
        color = color,
        style = style,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * 把 `**粗体**` 解析成 `AnnotatedString`。
 *
 * ⚠️ 用 `remember` 缓存：这些文案大多在长列表 / 弹窗里，
 * 每帧重新扫字符串没必要。
 */
@Composable
fun rememberMarkdown(text: String): AnnotatedString {
    return androidx.compose.runtime.remember(text) { parseMarkdown(text) }
}

/**
 * 纯函数版本（给非 Compose 场景与单测用）。
 *
 * ⚠️ 没有 `**` 时直接返回原文的 `AnnotatedString`，不做多余分配。
 */
fun parseMarkdown(text: String): AnnotatedString {
    if (!text.contains("**")) return AnnotatedString(text)

    return buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            val open = text.indexOf("**", index)
            if (open < 0) {
                append(text.substring(index))
                break
            }
            val close = text.indexOf("**", open + 2)
            if (close < 0) {
                /* ⚠️ 没有配对的收尾标记 → 剩下的原样输出 */
                append(text.substring(index))
                break
            }
            append(text.substring(index, open))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(text.substring(open + 2, close))
            }
            index = close + 2
        }
    }
}
