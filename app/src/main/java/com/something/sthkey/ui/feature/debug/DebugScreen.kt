package com.something.sthkey.ui.feature.debug

import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.something.sthkey.capture.CaptureSession
import com.something.sthkey.capture.gamepad.RootGamepadLauncher
import com.something.sthkey.capture.gamepad.ShizukuGamepadLauncher
import com.something.sthkey.capture.OverlayService
import com.something.sthkey.capture.shizuku.ShizukuShell
import com.something.sthkey.capture.touch.TouchCapture
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.log.CrashLogger
import com.something.sthkey.core.log.LogLevel
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.data.config.ConfigExporters
import com.something.sthkey.data.config.ExportMethod
import com.something.sthkey.data.config.exportTextToDownloads
import com.something.sthkey.data.config.TextExportRequest
import com.something.sthkey.ui.component.CardDivider
import com.something.sthkey.ui.component.EmptyHint
import com.something.sthkey.ui.component.findActivity
import com.something.sthkey.ui.component.ScrollableScreen
import com.something.sthkey.ui.component.SectionHeader
import com.something.sthkey.ui.component.SectionHint
import com.something.sthkey.ui.component.SettingItem
import com.something.sthkey.ui.component.SettingsCard
import com.something.sthkey.ui.component.SwitchItem
import com.something.sthkey.ui.feature.config.ExportMethodDialog
import com.something.sthkey.ui.MainViewModel
import com.something.sthkey.ui.overlay.cpsDiagnosticReport
import com.something.sthkey.ui.overlay.keyLayoutDiagnosticReport
import com.something.sthkey.ui.overlay.liveWindowPickerHint
import com.something.sthkey.ui.overlay.noLiveWindowReport
import com.something.sthkey.ui.theme.monoSmall
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext







/**
 * 调试页。
 *
 * 两个用途，分别对应两类问题：
 *
 * 1. **模式切换**：手动指定 root 或 Shizuku，用于排查"某条采集路径在这台设备上
 *    到底能不能用"。默认「自动」优先 root，失败回退 Shizuku。
 * 2. **运行日志**：带毫秒时间戳的应用内日志。真机复现问题时不必连电脑看 logcat，
 *    直接把日志复制发出来即可。
 *
 * 日志只保留最近 [AppLog.DISPLAY_LIMIT] 条，且反过来显示（最新在最上方），
 * 避免每次刷新都要滚到底部。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val prefs = remember { AppPrefs.get(context) }

    /*
     * ============================================================
     * MCP 服务状态（2026-12-19）
     * ============================================================
     * ⚠️ `mcpPortText` 是输入的草稿字符串：用户输入时不该立刻改端口
     * （打到一半的 "18" 会被当成合法端口重启），
     * 要点「应用并重启」才生效。
     */
    var mcpPortText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        mcpPortText = com.something.sthkey.mcp.McpSettings.port.toString()
    }
    var allowMcpConfig by remember { mutableStateOf(com.something.sthkey.mcp.McpSettings.allowConfig) }
    var allowMcpOverlay by remember { mutableStateOf(com.something.sthkey.mcp.McpSettings.allowOverlay) }

    // 订阅日志计数以触发刷新；这里只观察计数，不承载日志内容本身
    val logVersion by AppLog.updates.collectAsState()

    var minLevelName by remember { mutableStateOf(prefs.logMinLevel) }
    var query by remember { mutableStateOf(prefs.logQuery) }

    /*
     * ⚠️ 这里原来还有两个状态量，**已经跟着「采集模式」一起搬走**:
     *
     * | 搬走的 | 现在在哪 |
     * |---|---|
     * | `pendingMode`（待应用的采集模式） | `CaptureModeScreen` |
     * | `probeResult`（Shizuku 直连自检结果） | `CaptureModeScreen` |
     *
     * ⚠️ 留在这里只会是**死变量** —— 它们不参与任何界面，
     * 下一个人读到会以为这一页还有采集模式相关的逻辑。
     */

    val minLevel = remember(minLevelName) {
        minLevelName?.let { name -> LogLevel.entries.firstOrNull { it.name == name } }
    }

    val records = remember(logVersion, minLevelName, query) {
        /* UI 仍倒序展示：最新一条在最上方 */
        AppLog.recent(limit = AppLog.DISPLAY_LIMIT, minLevel = minLevel, query = query).asReversed()
    }
    val filteredRecords = remember(logVersion, minLevelName, query) {
        AppLog.recent(limit = AppLog.DISPLAY_LIMIT, minLevel = minLevel, query = query)
    }
    /* 导出严格用当前筛选结果；recent() 是时间正序，文件可从头读到尾 */
    val filteredLogText = remember(filteredRecords) {
        filteredRecords.joinToString("\n") { it.toLine() }
    }
    var showLogExport by remember { mutableStateOf(false) }
    var showAllLogs by remember { mutableStateOf(false) }

    /* 日志导出用:文件名（时间戳）与协程作用域、手动保存的 launcher */
    val logFileName = remember {
        "log-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
            .format(java.util.Date()) + ".log"
    }
    val logScope = rememberCoroutineScope()
    val logManualLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        logScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(filteredLogText.toByteArray(Charsets.UTF_8))
                    } ?: error("系统未提供文件输出流")
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) "日志已导出：$logFileName" else "日志导出失败",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    /*
     * CPS 自诊断的刷新节拍。
     *
     * CPS 是"最近一秒内的点击数"，会随时间自然衰减 —— 只在进入页面时取一次的话，
     * 面板会永远停在"那一刻"的值上，用户点了鼠标也看不到变化，
     * 反而会以为是诊断本身坏了。一秒一跳，与 CPS 的统计窗口同一个节拍。
     */
    var cpsTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            cpsTick++
        }
    }

    /*
     * 上次崩溃的内容。
     *
     * 必须在**组合上下文**里读（remember 是 @Composable），
     * 不能写在下面 LazyColumn 的 item 块里 —— 那里是 LazyListScope。
     *
     * 用独立的 crashRevision 而不是 logVersion 做 key：
     * 日志每次追加都会让 logVersion 变化，那样"清除记录"后画面会立刻又读回旧内容。
     */
    var crashRevision by remember { mutableIntStateOf(0) }
    val crashText = remember(crashRevision) { CrashLogger.readLast(context) }

    ScrollableScreen(
        title = "调试",
        /*
         * ⚠️ 副标题原来写的是「采集模式切换与运行日志」——
         * 采集模式已经搬到 `CaptureModeScreen`，再这么写就是**指错地方**。
         */
        subtitle = "能力检测与日志",
        onBack = onBack,
        modifier = modifier,
        actions = {
            IconButton(onClick = { viewModel.refreshCapabilities(force = true) }) {
                Icon(Icons.Default.Refresh, contentDescription = "重新检测")
            }
        },
    ) {
        /*
         * ⚠️ 「采集模式」那一整块**已经搬到 `CaptureModeScreen`**（从主页
         * 「工作状态」大卡片点进去）。
         *
         * ⚠️ 为什么搬走:切换采集通道是**日常操作**，不是调试功能。藏在
         * 「调试」里会让普通用户以为它是个危险开关。
         *
         * ⚠️ 用户的原话:
         *
         * > 调试页的工作模式切换的卡片，也可以做在我们这一班搞的工作状态
         * > 卡片里，sukisu 的卡片点开后是关于 boot 之类的功能，
         * > 我们把那个页面换一下就行了
         *
         * ⚠️ 这一页**留下的都是真正的诊断**（能力检测 / Shizuku 直连自检 /
         * 悬浮窗 / 日志）—— 那些才是"出问题才来看"的东西。
         */

        /*
         * ============================================================
         * 能力检测
         * ============================================================
         */

        item { SectionHeader("能力检测") }

        item {
            SettingsCard {
                if (viewModel.isProbing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("正在检测 root…", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    SettingItem(
                        title = "Root",
                        leadingIcon = Icons.Rounded.Security,
                        subtitle = if (viewModel.capabilities.rootAvailable) {
                            "可用 · ${viewModel.capabilities.rootDetail}"
                        } else {
                            "不可用 · ${viewModel.capabilities.rootDetail}"
                        },
                        /* 状态事实 —— 关掉「显示设置项说明」也要显示 */
                        essential = true,
                    )

                    CardDivider()

                    SettingItem(
                        title = "Shizuku",
                        leadingIcon = Icons.Rounded.Terminal,
                        subtitle = if (viewModel.capabilities.shizukuReady) {
                            "已授权，可作为 root 之外的采集通道"
                        } else {
                            "未授权（点击下方按钮申请）"
                        },
                        /* 状态事实 */
                        essential = true,
                    )
                }

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.refreshCapabilities(force = true) },
                        enabled = !viewModel.isProbing,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("重新检测")
                    }
                    OutlinedButton(
                        onClick = { viewModel.requestShizukuPermission(context.findActivity()) },
                        enabled = !viewModel.isProbing,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("授权 Shizuku")
                    }
                }
            }
        }

        /*
         * ============================================================
         * Shizuku 诊断
         *
         * 用户报"Shizuku 用不了"时，这一块要能直接回答"卡在哪一步"：
         * 未运行 → 未授权 → 设备读不到。
         * 因此把每一步的状态都摊开显示，而不是一句"不可用"。
         *
         * ⚠️ 这里原来还有「UserService」「服务进程」「服务 uid」
         * 「远端读取」四行 + 「重连服务」「断开服务」两个按钮 ——
         * 那些是 UserService 通道的专属诊断，那条通道已经删掉了。
         * 留着只会让用户对着一堆永远显示"—"的行发愣。
         * ============================================================
         */

        item { SectionHeader("Shizuku 诊断") }

        item {
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    DiagnosticRow(
                        label = "Shizuku 服务",
                        value = if (ShizukuShell.isShizukuRunning()) "运行中" else "未运行",
                        ok = ShizukuShell.isShizukuRunning(),
                    )
                    DiagnosticRow(
                        label = "本应用授权",
                        value = if (ShizukuShell.hasPermission()) "已授权" else "未授权",
                        ok = ShizukuShell.hasPermission(),
                    )

                    val version = remember(viewModel.capabilities) { ShizukuShell.shizukuVersion() }
                    DiagnosticRow(
                        label = "Shizuku 版本",
                        value = if (version >= 0) "v$version" else "未知",
                        // 直连要求 v11+：`newProcess` 的行为从 v11 起才稳定
                        ok = version >= 11,
                        hint = if (version in 0..10) "版本过低，需要 v11 及以上" else null,
                    )
                }

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            // 重新查一遍能力：诊断行会因 StateFlow 变化自动刷新
                            viewModel.refreshCapabilities(force = true)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("刷新状态")
                    }
                    OutlinedButton(
                        onClick = { viewModel.restartCapture() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("重启采集")
                    }
                }
            }
        }

        item {
            SectionHint(
                text = "Shizuku 通道：服务在运行 → 已授权 → 能读到输入设备；" +
                    "哪一步异常就是问题所在。",
            )
        }

        /*
         * ============================================================
         * 悬浮窗按键模拟
         *
         * 输入采集（root / Shizuku）还没接，但悬浮窗已经能画了。
         * 这里提供"手动按一下"的入口：既能验证悬浮窗渲染是否正确，
         * 也方便调按键大小/配色时立刻看到效果。
         * ============================================================
         */

        item { SectionHeader("悬浮窗") }

        item {
            val overlayRunning = OverlayService.isRunning()

            /*
             * 实际挂着的窗口。
             *
             * 与"哪几个开关开着"对比即可定位多窗口的常见问题：
             * - 开关开着、这里没有 → 窗口没建起来（服务没收到通知 / 权限被收回）
             * - 这里有、屏幕上却看不到 → 位置出屏、或不透明度为 0
             *
             * 用 configVersion 作 key：改了配置之后重新取一次（配置名可能变了）。
             */
            val windows = remember(overlayRunning, viewModel.configVersion) {
                OverlayService.renderedWindowLabels()
            }
            val enabledCount = viewModel.overlayEnabledIds.size

            SettingsCard {
                SettingItem(
                    title = "悬浮窗状态",
                    leadingIcon = Icons.Rounded.Layers,
                    subtitle = if (overlayRunning) {
                        "正在运行 · 实际显示 ${windows.size} 个窗口"
                    } else {
                        "未运行（可在主页打开某个配置的开关）"
                    },
                    /* 运行时状态 —— 关掉「显示设置项说明」也要显示 */
                    essential = true,
                )

                CardDivider()

                SettingItem(
                    title = "正在显示的配置",
                    leadingIcon = Icons.Rounded.Visibility,
                    subtitle = if (windows.isEmpty()) {
                        "—（没有窗口）"
                    } else {
                        windows.joinToString(separator = "\n")
                    },
                    /* 运行时状态 */
                    essential = true,
                )

                CardDivider()

                /*
                 * 开关集合与实际窗口的差集。
                 *
                 * 两者不一致就是问题所在，所以直接把差集摆出来，
                 * 不用让用户自己去比对两串 id。
                 */
                SettingItem(
                    title = "开关与窗口是否一致",
                    leadingIcon = Icons.Rounded.CompareArrows,
                    subtitle = buildString {
                        append("开着的开关：$enabledCount 个")
                        if (enabledCount == windows.size) {
                            append(" · 一致")
                        } else {
                            append(" · ⚠ 不一致（窗口没建起来，看日志里的「添加悬浮窗失败」）")
                        }
                    },
                    /* 一致性结论 = 诊断信息 */
                    essential = true,
                )

                CardDivider()

                /*
                 * 几何诊断。
                 *
                 * "窗口能拖到哪"涉及三份尺寸（我们算的边界 / 系统允许的最大区域 /
                 * 窗口实际落位），任何一份对不上都表现为"边界不对"。
                 * 这个按钮把三者一起复制出来 —— 排查边界问题时，
                 * 有这三行数字就不用猜了。
                 */
                SettingItem(
                    title = "悬浮窗边界数据",
                    leadingIcon = Icons.Rounded.Straighten,
                    subtitle = "复制位置信息",
                    trailing = {
                        OutlinedButton(
                            onClick = {
                                copyText(context, OverlayService.geometryReport())
                                Toast.makeText(context, "边界数据已复制", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text("复制")
                        }
                    },
                )

                CardDivider()

                /*
                 * CPS 自诊断。
                 *
                 * 直接把"组件绑了什么 / 翻译成哪个槽位 / 现在数值多少 / 显示成什么"
                 * 摆出来 —— 这类问题光看悬浮窗只能看到最后一层（一个空串），
                 * 分不清是没绑上、翻译不出来，还是数值确实是 0。
                 *
                 * 做成面板而不是让用户翻日志：日志会被过滤、会被挤出缓冲区。
                 */
                val cpsReport = remember(overlayRunning, viewModel.configVersion, cpsTick) {
                    cpsDiagnosticReport(
                        configs = viewModel.allConfigs(),
                        cpsBySlotOf = { id -> CaptureSession.cpsSnapshotOf(id) },
                    )
                }

                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CPS 自诊断",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                copyText(context, cpsReport)
                                Toast.makeText(context, "CPS 诊断已复制", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text("复制")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = cpsReport,
                        style = monoSmall,
                        modifier = Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                CardDivider()

                /*
                 * 按键布局的真实像素尺寸。
                 *
                 * 排查"悬浮窗上某个键右边短一截"这类问题时，光看代码里的
                 * 常量算不出结论（窗口宽度与内容宽度在数值上是刚好相等的）——
                 * 需要看**真实取值**。这个面板把每一步的实际数字摊开，
                 * 包括取整前后的窗口尺寸与每个键的像素左右边界。
                 */
                val layoutReport = remember(viewModel.configVersion, cpsTick) {
                    /*
                     * ⚠️ 只读**运行中那些窗口**自己的配置。
                     *
                     * 早先这里是"从全部配置里挑第一份非自定义样式的"——
                     * 结果屏幕上那个窗口用的是另一份配置，
                     * 面板算出来的尺寸与真实窗口对不上，白查了两轮。
                     */
                    val live = OverlayService.liveWindows()
                    if (live.isEmpty()) {
                        noLiveWindowReport()
                    } else {
                        buildString {
                            appendLine(liveWindowPickerHint(live.size))
                            live.forEachIndexed { index, window ->
                                if (index > 0) appendLine()
                                appendLine(keyLayoutDiagnosticReport(window))
                            }
                        }.trimEnd()
                    }
                }

                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "按键布局尺寸",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                copyText(context, layoutReport)
                                Toast.makeText(context, "布局尺寸已复制", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text("复制")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = layoutReport,
                        style = monoSmall,
                        modifier = Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                CardDivider()

                SettingItem(
                    title = "全部关闭",
                    leadingIcon = Icons.Rounded.Close,
                    subtitle = "关闭所有悬浮窗",
                    trailing = {
                        OutlinedButton(
                            onClick = { viewModel.clearAllOverlays() },
                            enabled = enabledCount > 0,
                        ) {
                            Text("关闭")
                        }
                    },
                )
            }
        }

        item {
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "模拟按键",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "点击某个键可以让悬浮窗上的对应位置亮起，用于验证显示效果（" +
                            "真实输入采集尚未接入）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    /*
                     * 用**第一个开着悬浮窗的配置**的键位：模拟按键就是为了看
                     * 屏幕上的窗口有没有反应，那就该按屏幕上那份配置来。
                     * 一个窗口都没开时回退到第一份配置。
                     */
                    val config = viewModel.debugConfig()
                    /*
                     * ⚠️ 必须 `collectAsState()`，不能直接读 `.value`。
                     *
                     * 直接读 `.value` 拿到的是**那一刻的快照**，`StateFlow` 更新时
                     * 不会触发重组 —— 表现是"按键高亮永远不亮"。
                     * 这正是 lint 的 `StateFlowValueCalledInComposition` 在报的问题
                     * （本项目里同一类坑在 `capabilities` 那段也踩过一次）。
                     */
                    val pressedCodes by CaptureSession.pressedKeys.collectAsState()

                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        config.keyMappings.forEach { mapping ->
                            val code = mapping.inputKeyCodes.firstOrNull()
                            if (code == null) return@forEach

                            val pressed = code in pressedCodes
                            FilledTonalButton(
                                /*
                                 * 传 context：模拟按键会**同时算一次 CPS 点击**，
                                 * 否则调试页按得再欢 CPS 也是 0，看起来像功能坏了。
                                 */
                                onClick = { CaptureSession.simulate(code, !pressed, context) },
                                colors = if (pressed) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                            ) {
                                Text(mapping.displayText.ifBlank { mapping.id })
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = { CaptureSession.clearKeys() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("全部松开")
                    }
                }
            }
        }

        /*
         * ============================================================
         * 上次崩溃
         *
         * 真机闪退时通常拿不到 logcat，所以崩溃堆栈会落盘，
         * 在这里展示并支持一键复制 —— 复现一次就能把原因贴出来。
         * ============================================================
         */

        /*
         * ============================================================
         * 触屏采集（验证用）
         * ============================================================
         * 触屏功能还在做，这一步**只验证采集通道** ——
         * 也就是"helper 能不能在这台机器上认出触屏设备、读出触点"。
         *
         * ⚠️ 为什么先做这个、而不是先做界面:
         * native 挑设备是**靠打分猜的**（扫 /dev/input/event*，
         * 按能力位与设备名打分），不同 ROM 表现可能不一样。
         * 万一这台机器挑不中，上层的样式与编辑器全白做。
         *
         * ⚠️ 所以这里显示两样最容易出问题的东西:
         * **认得是哪个设备**（挑错了要看得出来）与**实时的触点坐标**。
         */
        item { SectionHeader("触屏采集（验证）") }

        item {
            val touchState by TouchCapture.state.collectAsState()
            val scope = rememberCoroutineScope()

            SettingsCard {
                SettingItem(
                    title = "采集状态",
                    leadingIcon = Icons.Rounded.Sensors,
                    subtitle = touchState.status,
                    /* 采集状态 = 运行时事实 */
                    essential = true,
                )

                if (touchState.device.isNotEmpty()) {
                    CardDivider()
                    SettingItem(
                        title = "认到的设备",
                        leadingIcon = Icons.Rounded.Devices,
                        subtitle = touchState.device,
                        /* 设备名 = 运行时事实 */
                        essential = true,
                    )
                }

                touchState.startError?.let { error ->
                    CardDivider()
                    SettingItem(
                        title = "启动失败",
                        leadingIcon = Icons.Rounded.ErrorOutline,
                        subtitle = error,
                        /* 错误原因 = 诊断信息 */
                        essential = true,
                    )
                }

                CardDivider()

                SettingItem(
                    title = "当前触点",
                    leadingIcon = Icons.Rounded.TouchApp,
                    subtitle = if (touchState.points.isEmpty()) {
                        "—（屏幕上没有手指）"
                    } else {
                        touchState.points.joinToString("\n") { p ->
                            "id=${p.id}  " +
                                "x=%.3f  y=%.3f".format(p.x, p.y)
                        }
                    },
                    /* 实时触点坐标 = 运行时事实 */
                    essential = true,
                )

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                /*
                                 * ⚠️ 通道**必须在这里按实际能力选** ——
                                 * 与 `CaptureController` 的规则一致（root 优先）。
                                 *
                                 * ⚠️ `TouchCapture` 自己不判可用性:
                                 * launcher 只回答"怎么起进程"，
                                 * 而"这条通道现在通不通"是采集层的事
                                 * （它有 rootProbe 与 Shizuku 状态）。
                                 * 在这里现判一次是可接受的 —— **这是调试页**，
                                 * 真实接入时会改成跟随采集层的模式。
                                 */
                                val launcher = when {
                                    viewModel.capabilities.rootAvailable ->
                                        RootGamepadLauncher()

                                    viewModel.capabilities.shizukuReady ->
                                        ShizukuGamepadLauncher()

                                    else -> null
                                }
                                if (launcher == null) {
                                    Toast.makeText(
                                        context,
                                        "root 与 Shizuku 都不可用，触屏采集需要其中之一",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } else {
                                    TouchCapture.start(context, launcher)?.let { reason ->
                                        Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        enabled = !touchState.running,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("开始采集")
                    }
                    OutlinedButton(
                        onClick = { TouchCapture.stop() },
                        enabled = touchState.running,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("停止")
                    }
                }
            }
        }

        if (crashText != null) {
            item { SectionHeader("上次崩溃") }

            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "应用上次运行以崩溃结束，下面是异常堆栈：",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = crashText.take(4000),
                            style = monoSmall,
                            modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    copyText(context, crashText)
                                    Toast.makeText(context, "崩溃日志已复制", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("复制崩溃日志")
                            }

                            OutlinedButton(
                                onClick = {
                                    CrashLogger.clear(context)
                                    crashRevision++
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("清除记录")
                            }
                        }
                    }
                }
            }
        }

        /*
         * ============================================================
         * 运行日志
         * ============================================================
         */

        /*
         * ============================================================
         * MCP 服务
         * ============================================================
         * 给本地 AI 用的 JSON-RPC 端点。
         *
         * ⚠️ 三个开关**默认全关**：AI 在用户同意前不该能改配置 / 操作悬浮窗。
         * ⚠️ 「读取日志」**始终开放**，所以这里没有它的开关。
         */
        item { SectionHeader("MCP 服务") }

        item {
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "本机 AI 可通过 127.0.0.1:端口 调用 sth key",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "端点：POST /mcp（JSON-RPC 2.0）· GET /logcat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "监听端口",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = mcpPortText,
                        onValueChange = { mcpPortText = it.filter(Char::isDigit).take(5) },
                        modifier = Modifier.width(110.dp),
                        singleLine = true,
                        isError = mcpPortText.toIntOrNull()?.let {
                            it < com.something.sthkey.mcp.McpSettings.PORT_MIN ||
                                it > com.something.sthkey.mcp.McpSettings.PORT_MAX
                        } ?: false,
                    )
                }

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (com.something.sthkey.mcp.McpServerState.running) {
                            "运行中"
                        } else {
                            "未运行（${com.something.sthkey.mcp.McpServerState.lastError ?: "未启动"}）"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (com.something.sthkey.mcp.McpServerState.running) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            val v = mcpPortText.toIntOrNull()
                            if (v != null) {
                                com.something.sthkey.mcp.McpServerState.setPort(context, v)
                                mcpPortText = com.something.sthkey.mcp.McpSettings.port.toString()
                            }
                        },
                    ) {
                        Text("应用并重启")
                    }
                }

                CardDivider()

                SwitchItem(
                    title = "允许操作配置",
                    subtitle = "AI 可列出、查看、新建、修改、删除配置",
                    leadingIcon = Icons.Rounded.Layers,
                    checked = allowMcpConfig,
                    onCheckedChange = { v ->
                        allowMcpConfig = v
                        com.something.sthkey.mcp.McpSettings.allowConfig = v
                    },
                )

                CardDivider()

                SwitchItem(
                    title = "允许操作悬浮窗",
                    subtitle = "AI 可开关各配置的悬浮窗",
                    leadingIcon = Icons.Rounded.Visibility,
                    checked = allowMcpOverlay,
                    onCheckedChange = { v ->
                        allowMcpOverlay = v
                        com.something.sthkey.mcp.McpSettings.allowOverlay = v
                    },
                )
            }
        }


        item { SectionHeader("运行日志") }

        item {
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "最近 ${records.size} 条 / 共记录 ${AppLog.totalCount} 条（最多保留 ${AppLog.DISPLAY_LIMIT} 条）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf<LogLevel?>(null) + LogLevel.entries
                        options.forEachIndexed { index, level ->
                            SegmentedButton(
                                selected = minLevelName == level?.name,
                                onClick = {
                                    minLevelName = level?.name
                                    prefs.logMinLevel = level?.name
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = options.size,
                                ),
                            ) {
                                Text(level?.label ?: "全部")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            prefs.logQuery = it
                        },
                        singleLine = true,
                        label = { Text("过滤关键字") },
                        placeholder = { Text("例如 root / Shizuku / 悬浮窗") },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (filteredLogText.isBlank()) {
                                    Toast.makeText(context, "当前筛选没有日志可导出", Toast.LENGTH_SHORT).show()
                                } else {
                                    showLogExport = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("导出")
                        }

                        OutlinedButton(
                            onClick = { showAllLogs = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("复制全部")
                        }

                        OutlinedButton(
                            onClick = { AppLog.clear() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("清空")
                        }
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item {
                SettingsCard {
                    EmptyHint(
                        icon = Icons.Default.Terminal,
                        text = if (query.isBlank()) {
                            "暂无日志。切换模式或点「检测并记录日志」后，这里会出现记录。"
                        } else {
                            "没有匹配「$query」的日志。"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            items(records, key = { it.seq }) { record ->
                LogRow(
                    record = record,
                    onLongClick = {
                        copyText(context, record.toLine())
                        Toast.makeText(context, "已复制这条日志", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        item {
            SectionHint(
                text = "长按任意一行可复制；导出只包含当前筛选结果。",
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    /*
     * 日志导出:**复用配置导出的那个方式选择框**（用户明确要求）。
     *
     * 与配置导出唯一的区别:
     * - 「导出到目录」写到 `下载/sthkeylogs/`（配置是 `下载/sthkeyconfigs/`）;
     * - 分享时 MIME 用 `text/plain`（配置是 zip）。
     *
     * ⚠️ 不要在这里另写一套对话框 —— 用户嫌丑，而且会丢「分享」这一项。
     */
    if (showLogExport) {
        ExportMethodDialog(
            configName = logFileName,
            downloadSubtitle = "下载/sthkeylogs",
            onPick = { method, _ ->
                showLogExport = false
                when (method) {
                    ExportMethod.DOWNLOAD -> logScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            exportTextToDownloads(
                                context,
                                TextExportRequest(logFileName, "sthkeylogs", filteredLogText),
                            )
                        }
                        val message = when (result) {
                            is ConfigExporters.ExportResult.Ok ->
                                "已导出「${result.displayName}」到 下载/sthkeylogs"
                            is ConfigExporters.ExportResult.Failed ->
                                "日志导出失败：${result.reason}"
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }

                    ExportMethod.MANUAL, ExportMethod.ASK -> logManualLauncher.launch(logFileName)

                    ExportMethod.SHARE -> logScope.launch {
                        val intent = withContext(Dispatchers.IO) {
                            ConfigExporters.buildShareIntent(
                                context = context,
                                displayName = logFileName,
                                fileName = logFileName,
                                write = { uri ->
                                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                                        it.write(filteredLogText.toByteArray(Charsets.UTF_8))
                                        true
                                    } ?: false
                                },
                                mimeType = "text/plain",
                            )
                        }
                        if (intent == null) {
                            Toast.makeText(context, "准备分享失败", Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent.createChooser(intent, "分享日志"),
                                )
                            }
                        }
                    }
                }
            },
            onDismiss = { showLogExport = false },
        )
    }

    if (showAllLogs) {
        AlertDialog(
            onDismissRequest = { showAllLogs = false },
            title = { Text("复制全部日志") },
            text = {
                Text("当前级别与关键字筛选匹配 ${filteredRecords.size} 条，将复制这部分日志。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAllLogs = false
                        copyText(context, filteredLogText)
                        Toast.makeText(context, "筛选后的日志已复制", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("复制") }
            },
            dismissButton = {
                TextButton(onClick = { showAllLogs = false }) { Text("取消") }
            },
        )
    }
}

/** 单条日志纯文本行；长按复制，不再做每条一张卡片。 */
@Composable
private fun LogRow(
    record: com.something.sthkey.core.log.LogRecord,
    onLongClick: () -> Unit,
) {
    val color = when (record.level) {
        LogLevel.ERROR -> MaterialTheme.colorScheme.error
        LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
        LogLevel.INFO -> MaterialTheme.colorScheme.onSurface
        LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = record.toLine(),
        style = monoSmall.copy(fontFamily = FontFamily.Monospace),
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/**
 * 诊断信息行：标签 + 值 + 通过/未通过标记。
 *
 * 用图标而不是纯文字，是为了让用户一眼扫出"哪一步没过"。
 */
@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    ok: Boolean,
    hint: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(96.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** 复制全部日志到剪贴板，方便直接发给开发者排查 */
private fun copyLogs(context: Context) {
    copyText(context, AppLog.dump().ifBlank { "（暂无日志）" })
}

/** 复制任意文本到剪贴板 */
private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("sth key 日志", text))
}
