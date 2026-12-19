package com.something.sthkey.ui.feature.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.something.sthkey.data.config.ConfigPackageManager
import com.something.sthkey.data.config.JsonConfigCodec

/**
 * 导入结果报告。
 *
 * ============================================================
 * 为什么要有这个弹窗
 * ============================================================
 * 配置结构会随版本演进，导入一份"来自其它版本"的配置时，
 * 双方字段不可能完全对齐。如果不说明，用户只会看到
 * "有些设置没生效/有些设置丢了"却不知道为什么。
 *
 * 因此这里**双向都报**：
 * - **未识别字段**：配置里有、本版本没有 —— 通常是新版功能，已跳过；
 * - **缺失字段**：本版本有、配置里没写 —— 已使用默认值。
 *
 * 只报"缺失"会漏掉一半信息（导入新版配置到旧版时，用户看不到设置被丢了）。
 * 默认折叠，避免一次刷出几十行；需要细节时再展开。
 *
 * ============================================================
 * ⚠️ 两个导入入口**共用这一份**
 * ============================================================
 * 配置页里的「导入配置」与外部分享/打开 `.sthkey` 是**同一个功能**，
 * 只是入口不同。早先外部导入那边自己写了一个"只显示配置名"的简易结果框 ——
 * 于是同一个包从两个入口导入，看到的**信息量不一样**（外部导入看不到
 * 字段差异、版本号、字体去向）。
 *
 * 那是设计缺陷，不是少写几行。所以现在只有一个报告实现：
 * - [ImportReportDialog]：带对话框外壳，给配置页用；
 * - [ImportReportContent]：只有内容，给外部分享那条已经自带对话框的流程用。
 *
 * 以后要加报告项，**改 [ImportReportContent] 一处**，两个入口同时生效。
 */
@Composable
fun ImportReportDialog(
    report: ConfigPackageManager.ImportResult,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (report.hasDifferences) "导入完成（有差异）" else "导入成功") },
        text = { ImportReportContent(report) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        },
    )
}

/**
 * 报告正文（标题与按钮由调用方提供）。
 *
 * 抽成独立 composable 是为了让外部分享那条流程能把它放进自己的对话框里 ——
 * 那条流程多一个"确认"阶段，不能直接套 [ImportReportDialog]。
 */
@Composable
fun ImportReportContent(
    report: ConfigPackageManager.ImportResult,
    /**
     * 是否显示「已导入「配置名」」这一行。
     *
     * ============================================================
     * ⚠️ 为什么要有这个开关（2026-12-19 用户反馈）
     * ============================================================
     * 两个入口挂载方式不同：
     *
     * | 入口 | 有没有外层列表（ResultList） | 配置名在哪儿显示 |
     * |---|---|---|
     * | 配置页导入 | ❌ 没有 | 只能靠这里 |
     * | **外部导入** | ✅ 有，且写着「已导入为配置」 | **这里再写一遍就是重复** |
     *
     * 用户截图里同一个名字出现了两次："已导入为配置" 与
     * "已导入「xxx」（原名称…）" —— 后者还带一长串重名说明，很绕。
     *
     * 所以外部导入传 false，只留来源与报告；
     * 配置页导入传 true，保留这一行（那边没有别处显示）。
     */
    showImportedLine: Boolean = true,
) {
    /*
     * ⚠️ 布局（2026-12-18 用户要求重排）
     * ============================================================
     * 之前把「已导入…」「导出自…」「字体/模型」「字段差异」全铺成一列，
     * 读起来像三条互相重复的"导入"声明；加上一个"展开详情"的折叠，
     * 层级更乱。
     *
     * 现在分三层，各自负责一件事：
     *
     * | 层 | 内容 | 干什么 |
     * |---|---|---|
     * | 结果 | 已导入「配置名」 | 一件事：导进来了 |
     * | 来源 | 导出自 / 导出时间 | 一件事：这份包从哪来 |
     * | 报告 | 导入报告（含字体、模型、字段差异、缺失） | 一件事：过程中发生了什么 |
     *
     * ⚠️ 整块内容**可滚动**（`verticalScroll` + `heightIn(max)`）：
     * 报告一节被展开时内容会很长，不能把按钮挤出屏幕。
     *
     * ⚠️ 报告**不再折叠**：它里面有"字体缺失"这类**必须看到**的信息，
     * 折起来等于没有 —— 用户不看报告，只在出问题时才需要，
     * 那时候应该直接看到，而不是还要点一下。
     */
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        /* ---------------- 结果 ---------------- */

        if (showImportedLine) {
            /*
             * ⚠️ 只写配置名，**不加"已导入"**：对话框标题已经是
             * 「导入成功 / 导入完成（有差异）」，再写一遍"已导入"是复读。
             * 标题管状态、正文管是谁。
             */
            Text(
                text = report.config.name,
                style = MaterialTheme.typography.titleMedium,
            )
            /*
             * 重名改名的说明**单独一行**、用更小的字。
             *
             * ⚠️ 之前是拼在主行括号里的："已导入「新名字」（原名称「旧名字」，
             * 因重名已自动改名）" —— 一层套一层的括号，读起来很绕。
             * 而且改名这件事是**补充信息**，不该占主行的位置。
             */
            if (report.renamed) {
                Text(
                    text = "原名「${report.originalName}」已被占用，已自动改名",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        /* ---------------- 来源 ---------------- */

        if (report.packageAppVersion.isNotBlank() || report.exportedAt > 0L) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (report.packageAppVersion.isNotBlank()) {
                    Text(
                        text = buildString {
                            append("导出自 ")
                            /* ⚠️ 包里的 appVersion 常带平台后缀（`2.9.0-Android`），
                             *    这里直接显示；老包没有后缀时补平台名 */
                            append("v${report.packageAppVersion}")
                            val platform = when (report.packagePlatform) {
                                "android" -> "Android"
                                else -> report.packagePlatform
                            }
                            if (platform.isNotBlank() &&
                                !report.packageAppVersion.contains(platform)
                            ) {
                                append("（$platform）")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (report.exportedAt > 0L) {
                    Text(
                        text = "导出时间 ${formatExportTime(report.exportedAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        /* ---------------- 导入报告 ---------------- */

        val hasAnyReport = report.importedFonts.isNotEmpty() ||
            report.reusedFonts.isNotEmpty() ||
            report.missingFonts.isNotEmpty() ||
            report.importedModels.isNotEmpty() ||
            report.reusedModels.isNotEmpty() ||
            report.modelMissing ||
            report.unknownKeys.isNotEmpty() ||
            report.missingKeys.isNotEmpty() ||
            report.otherStyleKeys.isNotEmpty()

        if (hasAnyReport) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            /* 报告标题：**不是折叠盒**，直接展开 */
            Text(
                text = "导入报告",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
            )

            /* ---- 字体 ---- */

            if (report.importedFonts.isNotEmpty()) {
                ReportSection(
                    title = "已加入字体库",
                    lines = report.importedFonts,
                    hint = "这些字体对所有配置可用，无需重复导入",
                )
            }

            if (report.reusedFonts.isNotEmpty()) {
                ReportSection(
                    title = "复用了已有的字体",
                    lines = report.reusedFonts,
                    hint = "内容相同，没有重复占用空间",
                )
            }

            if (report.missingFonts.isNotEmpty()) {
                ReportSection(
                    title = "⚠ 字体缺失（已回落为默认字体）",
                    lines = report.missingFonts,
                    hint = "包里没带这些字体。用到它们的地方已回落为默认字体 —— " +
                        "到「自定义编辑 → 外观」里给那些组件重新选一个即可，其余组件不受影响",
                    titleColor = MaterialTheme.colorScheme.error,
                )
            }

            /* ---- Live2D 模型 ---- */

            if (report.importedModels.isNotEmpty()) {
                ReportSection(
                    title = "已加入模型库",
                    lines = report.importedModels,
                    hint = "该模型对所有配置可用，无需重复导入",
                )
            }

            if (report.reusedModels.isNotEmpty()) {
                ReportSection(
                    title = "复用了已有的模型",
                    lines = report.reusedModels,
                    hint = "内容相同，没有重复占用空间",
                )
            }

            if (report.modelMissing) {
                Text(
                    text = "⚠ 配置包里的 Live2D 模型缺失或导入失败，该配置已回落到内置模型。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            /* ---- 字段差异 ---- */

            /*
             * ⚠️ 三类都算进"有没有差异" —— 但[别的样式的字段]是**提示**，
             * 不是问题（见下面每一节自己的说明）。
             */
            val hasDiff = report.unknownKeys.isNotEmpty() ||
                report.missingKeys.isNotEmpty() ||
                report.otherStyleKeys.isNotEmpty()

            if (hasDiff) {
                Text(
                    text = "字段差异 " +
                        "（未识别 ${report.unknownKeys.size} · " +
                        "默认值 ${report.missingKeys.size} · " +
                        "别的样式 ${report.otherStyleKeys.size}）",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )

                if (report.unknownKeys.isNotEmpty()) {
                    ReportSection(
                        title = "未识别的字段（已跳过）",
                        lines = report.unknownKeys.map { JsonConfigCodec.labelOf(it) },
                        hint = "这些多半来自更新版本的功能，本版本无法应用",
                    )
                }
                if (report.missingKeys.isNotEmpty()) {
                    ReportSection(
                        title = "配置中未定义的项（已用默认值）",
                        lines = report.missingKeys.map { JsonConfigCodec.labelOf(it) },
                        hint = "这些项在配置包里没有写，因此使用本版本的默认值",
                    )
                }
                if (report.otherStyleKeys.isNotEmpty()) {
                    /*
                     * ⚠️ 措辞刻意**不叫"问题"** —— 这一类不影响这份配置:
                     * 上一版导出时每种样式都把全部字段写进去，
                     * 所以自定义 Key 的包里带着键盘、手柄的字段。
                     * 导入时它们本来就不参与（不读它们），值会被忽略。
                     */
                    ReportSection(
                        title = "属于别的样式的字段（已忽略）",
                        lines = report.otherStyleKeys.map { JsonConfigCodec.labelOf(it) },
                        hint = "这份配置用不到它们，忽略即可 —— " +
                            "它们来自旧版本导出的包（那时每种样式都会写全部字段）",
                    )
                }
            }
        }
    }
}

/** 报告里的一个小节：标题 + 若干条目 + 一句说明 */
@Composable
private fun ReportSection(
    title: String,
    lines: List<String>,
    hint: String,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = titleColor)
        lines.forEach { line ->
            Text(
                text = "· $line",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 把导出的 Unix 毫秒时间格式化成 `2026-12-18 21:30`。
 *
 * ⚠️ 用本地时区（`TimeZone.getDefault()`）而不是 UTC ——
 * 用户看的是自己的墙上时间；包里的 `exportedAt` 是绝对时刻，换算到本地才对。
 */
private fun formatExportTime(millis: Long): String {
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
    formatter.timeZone = java.util.TimeZone.getDefault()
    return formatter.format(java.util.Date(millis))
}
