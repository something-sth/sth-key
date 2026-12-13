package com.something.sthkey.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * **文档用的 Markdown 渲染器**（2026-12-13）。
 *
 * ============================================================
 * 与 [com.something.sthkey.ui.component.MarkdownText] 的区别
 * ============================================================
 * 那个只处理 `**粗体**`，用于对话框里的一行说明。
 * 这里的文档有成段的标题、列表、代码块、表格，需要**结构**而不只是行内样式。
 *
 * ============================================================
 * 支持的语法（**其余一律当普通文字**）
 * ============================================================
 * | 语法 | 渲染 |
 * |---|---|
 * | `# 标题` | `headlineSmall` |
 * | `## 标题` | `titleLarge` |
 * | `### 标题` | `titleMedium` |
 * | `- 项目` | 无序列表（• 前缀） |
 * | `1. 项目` | 有序列表（保留序号） |
 * | `> 引用` | 左侧竖线 + 淡背景 |
 * | ` ``` ` 包围 | 等宽字体块 |
 * | `---` | 分隔线 |
 * | `**粗体**` / `` `代码` `` | 行内样式 |
 *
 * ⚠️ **不支持的**：链接、图片、斜体、嵌套列表。
 * 文档里别写这些 —— 写了会原样显示成文字，很难看。
 * （链接要能点就得处理点击事件，那是另一套东西，目前用不上。）
 *
 * ⚠️ 空行只是分段，不产生额外间距 —— 间距统一由行与行之间的 `spacedBy` 给，
 * 否则文档里空行多的时候会挤出一大段空白。
 */
@Composable
fun DocsMarkdown(text: String, modifier: Modifier = Modifier) {
    val blocks = rememberDocBlocks(text)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is DocBlock.Heading -> Text(
                    text = block.text,
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = if (block.level == 1) 0.dp else 8.dp),
                )

                is DocBlock.Bullet -> DocRow(
                    marker = "•",
                    text = block.text,
                )

                is DocBlock.Ordered -> DocRow(
                    marker = "${block.number}.",
                    text = block.text,
                )

                is DocBlock.Quote -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(8.dp),
                        ),
                ) {
                    /* 左侧竖线用一条窄色块表示，比 Border 更好控制圆角 */
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(intrinsicHeightPlaceholder())
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        text = inline(block.text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                is DocBlock.Code -> Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )

                /*
                 * 表格：文档里用于"三种方式怎么选"、"占位符对照"这类对照信息。
                 *
                 * ⚠️ 用固定比例分列（等分）而不是测量内容宽度：
                 * 文档表格都很短，等分已经够看，而测量每列宽度要两层布局，不值得。
                 */
                is DocBlock.Table -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(vertical = 4.dp),
                ) {
                    block.rows.forEachIndexed { rowIndex, row ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            row.forEach { cell ->
                                Text(
                                    text = inline(cell),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (rowIndex == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                DocBlock.Divider -> Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )

                is DocBlock.Paragraph -> Text(
                    text = inline(block.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * 引用块的竖线高度。
 *
 * ⚠️ 这里不能真的去测量文字高度（那是两层布局）。用 `IntrinsicSize` 会与
 * 内部的 `Text` 形成循环依赖风险；改用固定 padding 撑出来的近似高度即可 ——
 * 引用的文字一般只有一两行。
 */
private fun intrinsicHeightPlaceholder() = 40.dp

/** 列表的一行：标记 + 文字 */
@Composable
private fun DocRow(marker: String, text: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = marker,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp),
        )
        Text(
            text = inline(text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/* ============================================================
 * 解析：先把整篇切成块，块内再处理行内样式
 * ============================================================ */

/** 一个渲染单元 */
sealed interface DocBlock {
    data class Heading(val level: Int, val text: String) : DocBlock
    data class Paragraph(val text: String) : DocBlock
    data class Bullet(val text: String) : DocBlock
    data class Ordered(val number: Int, val text: String) : DocBlock
    data class Quote(val text: String) : DocBlock
    data class Code(val text: String) : DocBlock

    /** 第一行是表头 */
    data class Table(val rows: List<List<String>>) : DocBlock
    data object Divider : DocBlock
}

/**
 * 把 Markdown 切成块。
 *
 * ⚠️ 用 `remember(text)` 缓存：文档是常量，但这个函数会跑一遍全文，
 * 每次重组都跑是白费。
 */
@Composable
private fun rememberDocBlocks(text: String): List<DocBlock> =
    androidx.compose.runtime.remember(text) { parseDocBlocks(text) }

/**
 * 解析成块列表（纯函数，可单测）。
 *
 * 逐行扫描、按"当前在哪个块里"累积，遇到块结束（空行、语法变化）就落一个块。
 * 这是最小实现的写法 —— 文档只有几百行，不需要真正的解析器。
 */
internal fun parseDocBlocks(text: String): List<DocBlock> {
    val blocks = mutableListOf<DocBlock>()
    val lines = text.lines()

    var index = 0
    while (index < lines.size) {
        val raw = lines[index]
        val line = raw.trimEnd()

        when {
            line.isBlank() -> index++

            /* 代码块：把 ``` 之间的整段收进来 */
            line.trimStart().startsWith("```") -> {
                val body = mutableListOf<String>()
                index++
                while (index < lines.size && !lines[index].trimStart().startsWith("```")) {
                    body += lines[index]
                    index++
                }
                /* 跳过收尾的 ``` */
                index++
                blocks += DocBlock.Code(body.joinToString("\n"))
            }

            line.startsWith("### ") -> {
                blocks += DocBlock.Heading(3, line.removePrefix("### ").trim())
                index++
            }

            line.startsWith("## ") -> {
                blocks += DocBlock.Heading(2, line.removePrefix("## ").trim())
                index++
            }

            line.startsWith("# ") -> {
                blocks += DocBlock.Heading(1, line.removePrefix("# ").trim())
                index++
            }

            line.trim() == "---" -> {
                blocks += DocBlock.Divider
                index++
            }

            line.startsWith("> ") -> {
                /*
                 * 连续的 `> ` 行合并成**一个**引用块：
                 * 文档里引用是多行的，拆成多块会出现多条竖线，很碎。
                 */
                val body = mutableListOf<String>()
                while (index < lines.size && lines[index].startsWith("> ")) {
                    body += lines[index].removePrefix("> ").trim()
                    index++
                }
                blocks += DocBlock.Quote(body.joinToString(" "))
            }

            /* 表格：连续的 | 开头行 */
            line.trimStart().startsWith("|") -> {
                val rows = mutableListOf<List<String>>()
                while (index < lines.size && lines[index].trimStart().startsWith("|")) {
                    val cells = lines[index].trim().trim('|').split("|").map { it.trim() }
                    /*
                     * 跳过 Markdown 的分隔行（| --- | --- |）——
                     * 我们不用它，但要能容忍它出现在文档里。
                     */
                    val isSeparator = cells.all { it.matches(Regex("-{2,}:?")) }
                    if (!isSeparator) rows += cells
                    index++
                }
                blocks += DocBlock.Table(rows)
            }

            line.startsWith("- ") -> {
                blocks += DocBlock.Bullet(line.removePrefix("- ").trim())
                index++
            }

            /* 有序列表：`1. ` 这种 */
            ORDERED.matchEntire(line) != null -> {
                val match = ORDERED.matchEntire(line)!!
                blocks += DocBlock.Ordered(
                    number = match.groupValues[1].toInt(),
                    text = match.groupValues[2].trim(),
                )
                index++
            }

            else -> {
                /*
                 * 普通段落：把连续的普通行合成一段。
                 *
                 * ⚠️ 这样"一句话折成两行写"会渲染成一行，符合 Markdown 习惯；
                 * 要靠空行才断开。
                 */
                val body = mutableListOf<String>()
                while (index < lines.size) {
                    val candidate = lines[index].trimEnd()
                    if (candidate.isBlank() || startsNewBlock(candidate)) break
                    body += candidate.trim()
                    index++
                }
                blocks += DocBlock.Paragraph(body.joinToString(" "))
            }
        }
    }

    return blocks
}

/** 这一行是不是新块的开头（用于截断段落） */
private fun startsNewBlock(line: String): Boolean =
    line.startsWith("# ") || line.startsWith("## ") || line.startsWith("### ") ||
        line.startsWith("- ") || line.startsWith("> ") || line.trimStart().startsWith("|") ||
        line.trimStart().startsWith("```") || line.trim() == "---" ||
        ORDERED.matchEntire(line.trimEnd()) != null

private val ORDERED = Regex("""^(\d+)\.\s+(.*)$""")

/**
 * 行内样式：`**粗体**` 与 `` `代码` ``。
 *
 * ⚠️ 只处理这两种。**不处理斜体 `*x*`** —— 文档里用不到，
 * 而 `*` 在占位符说明里会频繁出现（`(fps*2)`），处理斜体会误伤。
 */
@Composable
private fun inline(text: String) = rememberInline(text)

@Composable
private fun rememberInline(text: String) = androidx.compose.runtime.remember(text) {
    buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end < 0) {
                        append(text.substring(i))
                        i = text.length
                    } else {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    }
                }

                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end < 0) {
                        append(text.substring(i))
                        i = text.length
                    } else {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = Color(0x1F888888),
                            ),
                        ) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    }
                }

                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}
