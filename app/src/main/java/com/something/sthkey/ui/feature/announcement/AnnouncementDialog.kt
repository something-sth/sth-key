package com.something.sthkey.ui.feature.announcement

import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.composed
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Color
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.something.sthkey.data.permission.PermissionHelper
import com.something.sthkey.ui.AppLinks
import kotlinx.coroutines.delay




/** 阅读倒计时：这段时间内"确认"不可点 */
private const val READ_SECONDS = 3

/**
 * 更新公告弹窗（**可翻页看历史公告**）。
 *
 * ============================================================
 * 行为约定
 * ============================================================
 * 1. **只弹一次**：确认后把当前版本号写进设置，同一版本不再打扰
 *    （判断逻辑在 MainViewModel，这里只负责展示）；
 * 2. **首次阅读不能随手关掉**：点弹窗外部或按返回键都不会关闭
 *    （`onDismissRequest` 传空实现），必须点"确认"——
 *    否则一个"必读公告"点一下空白就没了，等于没发；
 * 3. **三秒后才能确认**：按钮在倒计时期间置灰并显示剩余秒数；
 * 4. **可以往前翻历史**：默认显示最新一版，用"上一版 / 下一版"翻。
 *    历史是给"忘了上版改了什么"的人查的，所以翻页**不受倒计时限制**。
 *
 * 从「关于」页进来时是浏览模式：可以随时关掉，也不需要倒计时。
 *
 * 链接不用富文本注解，而是在正文末尾单列成可点的行：
 * 弹窗里手指点小字上的链接很难点准，单独一行整行可点要可靠得多，
 * 也顺带避开了已废弃的 ClickableText。
 *
 * @param initialVersion 一进来显示哪一版；通常传最新版
 * @param requireReading 是否要求读满倒计时才能确认（首次阅读为 true）
 * @param onConfirm 首次阅读时点"确认"
 * @param onDismiss 浏览模式下关闭；为 null 表示不可关闭（首次阅读）
 */
@Composable
fun AnnouncementDialog(
    initialVersion: String,
    requireReading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: (() -> Unit)?,
) {
    val releases = AppAnnouncement.releases
    val release = remember(initialVersion) {
        releases.firstOrNull { it.version == initialVersion } ?: releases.first()
    }

    var remaining by remember { mutableStateOf(if (requireReading) READ_SECONDS else 0) }

    /*
     * 搜索关键词。
     *
     * ⚠️ 搜索框放在**滚动内容顶部**而不是常驻在标题下方（用户要求）：
     * 常驻的搜索框在这种"读一次就走"的弹窗里很突兀，
     * 而它与列表一起滚动、滚到下面就看不见 —— 这正说明它不是常驻控件。
     */
    var query by remember { mutableStateOf("") }

    /* 过滤结果；空关键词时就是全部 */
    val filtered = remember(query, releases) { releases.search(query) }

    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1000L)
            remaining--
        }
    }

    AlertDialog(
        // null = 点外部 / 按返回键都不关闭，必须走"确认"
        onDismissRequest = { onDismiss?.invoke() },

        /*
         * ⚠️ 标题**不带版本号**（用户要求）:版本号在各版本卡片的表头里，
         * 标题只说明"这是更新公告"，不随翻到哪一版变化。
         */
        title = { Text("${AppAnnouncement.APP_NAME} 更新公告") },

        text = {
            /*
             * ⚠️ **支持长按选中复制**（用户要求：像备忘录那样调系统光标）。
             *
             * `SelectionContainer` 必须在**滚动容器外面**：
             * 包在里面的话，滚出可视区的部分不在选择树里，
             * 选中跨越可视区边界就会断掉。
             *
             * ⚠️ 这里的 Column 不加 `fillMaxWidth`，因为外层的
             * `VerticalScroll` 需要一个确定的高度约束，宽度由 AlertDialog 给。
             */
            SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 内容可能比屏幕高（小屏 + 大字体），给个上限后内部滚动，
                    // 不要让它把按钮挤出屏幕
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                /*
                 * ============================================================
                 * 搜索
                 * ============================================================
                 * ⚠️ 用 `OutlinedTextField` 而不是 SearchBar 那类组件：
                 * 后者自带一套展开/收起动画与全屏状态，对这种"窄弹窗内的
                 * 一次性过滤"来说太重了。
                 */
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索公告内容", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "清空搜索")
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(10.dp),
                )

                /*
                 * ============================================================
                 * 各版本公告:**全部做成折叠卡片**，最新的一版默认展开
                 * ============================================================
                 * ⚠️ 用户定的设计（2026-11-08）:
                 * - 标题不再带版本号（统一叫「sth key 更新公告」），版本号放卡片表头;
                 * - 最新版也是卡片，只是默认展开 —— 这样"翻历史"与"看当前"是同一种操作;
                 * - 历史版本默认收起，避免一进来滚好几屏。
                 */
                if (filtered.isEmpty()) {
                    /*
                     * 搜不到：**只替换列表区**，搜索框与页脚都留着 ——
                     * 整块清空会让人以为页面挂了，而且搜索框没了就没法改关键词。
                     */
                    Text(
                        text = "没有匹配的关键词",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    filtered.forEach { item ->
                        ReleaseCard(
                            release = item,
                            initiallyExpanded = item.version == release.version,
                            isLatest = item.version == releases.first().version,
                            highlight = query.trim().ifEmpty { null },
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                LinkLine(
                    label = "GitHub 开源仓库",
                    url = AppLinks.GITHUB_REPO,
                )
                LinkLine(
                    label = "QQ 交流反馈群：${AppLinks.QQ_GROUP_NUMBER}",
                    url = AppLinks.QQ_GROUP,
                )

                Text(
                    text = AppAnnouncement.footer,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            }
        },

        confirmButton = {
            if (onDismiss == null) {
                // 首次阅读：读满倒计时才能点
                TextButton(
                    onClick = onConfirm,
                    enabled = remaining == 0,
                ) {
                    Text(
                        if (remaining > 0) {
                            "确认（$remaining）"
                        } else {
                            "确认"
                        },
                    )
                }
            } else {
                // 浏览模式（从「关于」页进来）：随时可关
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

/**
 * 一版公告的**正文**（简介 + 各分区）。
 *
 * 抽出来是因为"当前版本"和"历史版本展开后"要渲染同一套内容。
 */
@Composable
private fun ReleaseBody(
    release: AppAnnouncement.Release,
    /*
     * 是否在正文最上面显示"版本号 · 日期"。
     *
     * ⚠️ 历史版本**不显示**（它的卡片标题里已经有版本号与日期）;
     * 当前版本是直接铺开的，不加这一行就看不到更新时间（用户反馈）。
     */
    showDate: Boolean = false,
    /** 搜索关键词；非空时正文里命中处会加底色（默认不传 = 不高亮） */
    highlight: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showDate) {
            Text(
                text = "v${release.version} · ${release.date}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = markdown(release.intro, highlight),
            style = MaterialTheme.typography.bodyMedium,
        )

        release.sections.forEach { section ->
            Text(
                text = section.title.asAnnotatedWithHighlight(highlight),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )

            section.lines.forEach { line ->
                Text(
                    text = markdown("· $line", highlight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 历史版本的**折叠卡片**（标题 = 版本号 + 日期，主题色）。
 *
 * ⚠️ 默认收起:弹窗里已经有当前版本的完整正文，历史版本一进来全展开会滚好几屏。
 */
@Composable
private fun ReleaseCard(
    release: AppAnnouncement.Release,
    /** 是否默认展开（最新版 true；历史版 false） */
    initiallyExpanded: Boolean = false,
    /** 是不是最新一版（表头会标「最新」） */
    isLatest: Boolean = false,
    /**
     * 搜索关键词。
     *
     * ⚠️ 搜索命中时**不强制展开**（用户要求）：
     * 一律展开会把列表撑成好几屏，反而看不清"哪几版命中了"。
     * 改为收起状态下把命中的那几行**摘要出来**（见 [MatchingLinesPreview]），
     * 用户扫一眼就知道命中在哪，想看全文再自己展开。
     */
    highlight: String? = null,
) {
    var expanded by remember(release.version) { mutableStateOf(initiallyExpanded) }

    Column(modifier = Modifier.fillMaxWidth()) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    /*
                     * ⚠️ 表头用 `clickable`（用户要求，要它的水波纹），
                     * 并用 [DisableSelection] 把它**排除在选区之外**。
                     *
                     * 为什么这样可行：表头上只有版本号、体量与日期，没人需要复制；
                     * 而正文在下面那个 `if (expanded)` 分支里，**不在** `DisableSelection` 内，
                     * 仍然可以长按选中。
                     *
                     * 反过来说：如果拿掉 `DisableSelection`，`clickable` 会把长按消费掉，
                     * 表头看起来"选中会闪一下光标却又弹出展开" —— 那种误触才是问题。
                     */
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "v${release.version}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (isLatest) {
                    Spacer(modifier = Modifier.width(6.dp))
                    /*
                     * ⚠️ 用中文「最新」而不是英文 "Latest":
                     * 整个界面都是中文，混一个英文标签反而更跳;
                     * 而且这里宽度紧，中文两个字最省地方。
                     */
                    Text(
                        text = "最新",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                ScaleBadge(release.scale)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = release.date,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (expanded) {
            Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp)) {
                ReleaseBody(release, highlight = highlight)
            }
        } else if (!highlight.isNullOrBlank()) {
            /*
             * 收起 + 搜索中：把命中的那几行摘要出来（点了照样能展开看全文）。
             *
             * ⚠️ 展开后**不显示**摘要 —— 正文里已经带着高亮了，
             * 再重复一遍是废话。
             */
            Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp)) {
                MatchingLinesPreview(release = release, keyword = highlight)
            }
        }
    }
}


/** 一行可点击的外部链接 */
@Composable
private fun LinkLine(
    label: String,
    url: String,
) {
    val context = LocalContext.current

    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                // 没有浏览器 / 没有 QQ 时不能静默失败，否则用户以为点坏了
                if (!PermissionHelper.openUrl(context, url)) {
                    Toast.makeText(
                        context,
                        "没有可打开链接的应用，请手动搜索「$label」",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            .padding(vertical = 6.dp),
    )
}

/**
 * **极简 markdown**：只认 `**粗体**`，其余一律按原文显示。
 *
 * ============================================================
 * ⚠️ 为什么要这个
 * ============================================================
 * 用户的原话:
 *
 * > 更新公告是**纯 text 不支持 markdown**，如果你能支持 markdown 的话也好，不能也罢
 *
 * ⚠️ 不引入第三方 markdown 库（一个公告弹窗不值得多一个依赖，
 * 而且那些库会把 `*`、`#`、`-` 都解释掉，中文文案里出现这些字符很容易被误伤）。
 *
 * ⚠️ 只支持 `**` 一种标记，理由:
 *
 * | 标记 | 要不要 | 原因 |
 * |---|---|---|
 * | `**粗体**` | ✅ | 公告里最需要强调的就是几句关键提示 |
 * | `` `代码` `` | ❌ | 公告是给用户看的，等宽字体在这里没有意义 |
 * | `#` 标题 / `-` 列表 | ❌ | 公告本来就有 `Section` 结构与 `·` 前缀，再加一层会乱 |
 *
 * ⚠️ 未配对的 `**`（写错时）**原样保留**，不会把后面的文字吞掉 ——
 * 宁可显示成字面的星号，也不要整段消失。
 */
private fun markdown(text: String, highlight: String? = null): AnnotatedString {
    val base = markdownBase(text)
    if (highlight.isNullOrBlank()) return base
    return base.highlightAll(highlight)
}

/**
 * 在**已经解析好的**文本上叠加关键词底色（搜索结果高亮）。
 *
 * ⚠️ 必须在 markdown **之后**做：
 * 先高亮再走 markdown 的话，`**` 标记会被当成普通字符一起命中，
 * 区间就错位了。
 *
 * ⚠️ 用**背景色**而不是改字色：正文本来就有主色/次要色两种，
 * 改字色会和原样式打架；底色叠上去在深浅主题下都读得清。
 */
private fun AnnotatedString.highlightAll(keyword: String): AnnotatedString {
    val needle = keyword.trim()
    if (needle.isEmpty()) return this
    return buildAnnotatedString {
        append(this@highlightAll)
        var from = 0
        while (true) {
            val at = text.indexOf(needle, from, ignoreCase = true)
            if (at < 0) break
            addStyle(
                SpanStyle(background = HIGHLIGHT_BG, fontWeight = FontWeight.Bold),
                at,
                at + needle.length,
            )
            from = at + needle.length
        }
    }
}

/** 关键词底色：琥珀色。浅色主题上像荧光笔，深色主题上也够醒目 */
private val HIGHLIGHT_BG = Color(0x66FFC107)

private fun markdownBase(text: String): AnnotatedString = buildAnnotatedString {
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

/**
 * 「更新体量」徽章（大 / 中 / 小）。
 *
 * ============================================================
 * ⚠️ 为什么不给三种**不同的色相**（绿/黄/红）
 * ============================================================
 * 一是那种配色在 UI 里等于"状态告警"（成功/警告/危险），
 * 而"这一版改得多不多"不是好坏事，用告警色属语义错位；
 * 二是三种饱和色放进一行小字里非常花，破坏整个表头的克制感。
 *
 * 这里用**同一色系的三级强调** —— 越往大越"实"：
 *
 * | 体量 | 底色 | 字色 |
 * |---|---|---|
 * | 大 | `primary` 实心 | `onPrimary` |
 * | 中 | `primaryContainer` | `onPrimaryContainer` |
 * | 小 | `surfaceContainerHighest` | `onSurfaceVariant` |
 *
 * 「小」刻意做成无彩色：修复为主的版本本来就该"不抢眼"。
 */
@Composable
private fun ScaleBadge(scale: AppAnnouncement.Scale) {
    val bg = when (scale) {
        AppAnnouncement.Scale.MAJOR -> MaterialTheme.colorScheme.primary
        AppAnnouncement.Scale.MINOR -> MaterialTheme.colorScheme.primaryContainer
        AppAnnouncement.Scale.PATCH -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = when (scale) {
        AppAnnouncement.Scale.MAJOR -> MaterialTheme.colorScheme.onPrimary
        AppAnnouncement.Scale.MINOR -> MaterialTheme.colorScheme.onPrimaryContainer
        AppAnnouncement.Scale.PATCH -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = scale.label,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * 给不带 markdown 标记的纯文本加关键词高亮。
 *
 * ⚠️ 小节标题**不经过** [markdown]（它本来就是纯文字），
 * 所以单独走这条路径，不要为了复用它去给标题也过一遍 markdown。
 */
private fun String.asAnnotatedWithHighlight(highlight: String?): AnnotatedString {
    val base = AnnotatedString(this)
    if (highlight.isNullOrBlank()) return base
    return base.highlightAll(highlight)
}

/**
 * 收起状态下的**命中摘要**（搜索时显示）。
 *
 * ============================================================
 * ⚠️ 为什么是"摘要"而不是"自动展开"
 * ============================================================
 * 搜索命中多版时，全部自动展开会把列表撑成好几屏，
 * 用户反而看不出有哪几版命中。
 *
 * 摘要让他扫一眼就知道"命中在哪一行"，
 * 想读全文再自己点开 —— 展开后正文里带着高亮，摘要自动消失。
 */
@Composable
private fun MatchingLinesPreview(
    release: AppAnnouncement.Release,
    keyword: String,
) {
    val lines = remember(release.version, keyword) { release.matchingLines(keyword) }
    if (lines.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            /*
             * 淡背景 + 左侧一条主色竖线：与卡片表头区分开，
             * 又不会喧宾夺主（它只是个预告）。
             */
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        lines.forEach { line ->
            val isHeading = line.startsWith("# ")
            Text(
                text = markdown(line.removePrefix("# "), keyword),
                style = MaterialTheme.typography.bodySmall,
                color = if (isHeading) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
