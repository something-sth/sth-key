package com.something.sthkey.ui.feature.setup

import android.Manifest
import android.content.Intent
import com.something.sthkey.R
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.something.sthkey.capture.accessibility.AccessibilityGrant
import com.something.sthkey.capture.accessibility.SthKeyAccessibilityService
import com.something.sthkey.data.permission.PermissionHelper
import com.something.sthkey.ui.component.findActivity
import com.something.sthkey.ui.component.ScreenScaffold
import com.something.sthkey.ui.component.SectionHeader
import com.something.sthkey.ui.component.collapsibleSection
import com.something.sthkey.ui.component.SettingsCard
import com.something.sthkey.ui.MainViewModel



/**
 * 首次启动的权限引导。
 *
 * 设计原则：**文案尽量短**。每张卡片只有"要什么、一句话为什么、状态、按钮"，
 * 详细排查提示只在真的缺东西时才出现 —— 这是用户第一次看到的页面，
 * 不该先读一大段文字。
 *
 * 行为上的三点优化（相对旧项目）：
 * 1. 权限齐全时本页**不会出现**（由 MainActivity 判断）；
 * 2. 从系统设置页返回后自动重新检查，无需手动刷新；
 * 3. 允许"暂不授权"进入（带二次确认），不把人卡在这一页。
 */
@Composable
fun SetupScreen(
    viewModel: MainViewModel,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    /*
     * ============================================================
     * ⚠️⚠️ 这里**不再检查悬浮窗权限**（那一步已经整个去掉了）
     * ============================================================
     * 用户拍板"走 Axon 那条路":所有悬浮窗改用
     * `TYPE_ACCESSIBILITY_OVERLAY`，于是**不需要 SYSTEM_ALERT_WINDOW**。
     *
     * ⚠️ 取而代之的是**无障碍服务**:
     *
     * | 以前 | 现在 |
     * |---|---|
     * | 悬浮窗权限（用户去系统里点一下） | 无障碍服务（用户去系统里点一下） |
     *
     * ⭐ 对用户来说**步骤数一样**，但我们少了一个权限、少了一张卡 ——
     * 而且无障碍这一项**本来就要有**（纯无障碍通道也要它）。
     */
    var accessibilityOn by remember { mutableStateOf(SthKeyAccessibilityService.isConnected()) }
    var batteryIgnored by remember {
        mutableStateOf(PermissionHelper.isIgnoringBatteryOptimizations(context))
    }
    var showSkipDialog by remember { mutableStateOf(false) }

    /** Shell 授权折叠盒：默认收起，里面是 Shizuku + ADB */
    var shellExpanded by remember { mutableStateOf(false) }
    val adbActivationLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.refreshAdbState()
            onFinished()
        }
    }

    /** 从系统页面返回时重新检查 */
    fun recheck() {
        accessibilityOn = SthKeyAccessibilityService.isConnected()
        batteryIgnored = PermissionHelper.isIgnoringBatteryOptimizations(context)
        viewModel.refreshAdbState()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                recheck()
                viewModel.refreshCapabilities(force = true)
                viewModel.refreshAdbPort()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCapabilities()
    }

    val rootAvailable = viewModel.capabilities.rootAvailable
    val shizukuGranted = viewModel.capabilities.shizukuReady

    /*
     * ============================================================
     * ⚠️ 有 root 或 Shizuku，就**能自动开无障碍**
     * ============================================================
     * 用户的原话:
     *
     * > 有 shizuku / root / 无障碍三者其一应该**都可以进入软件**，虽然悬浮窗是
     * > 无障碍悬浮窗，但是 shizuku 和 root 不是都可以使用 shell 授权无障碍吗，
     * > 所以**不需要让用户已经授权 shizuku/root 的时候还单独开启无障碍**
     *
     * ⚠️ 所以这里分成两种"能用":
     *
     * | 情况 | 判据 | 用户要做什么 |
     * |---|---|---|
     * | 有 shell | [canGrantByShell] | ⚠️ **什么都不用做** —— 我们启动时自动开无障碍 |
     * | 只有无障碍 | `accessibilityOn` | 用户自己点一下（没有别的路） |
     */
    val canGrantByShell = rootAvailable || shizukuGranted || viewModel.capabilities.adbReady

    /** 三条通道任一可用（用户说的"三者其一"） */
    val captureReady = canGrantByShell || accessibilityOn

    /**
     * ⚠️ 「全部就绪」= **能用**，而不是"每样都授权了"。
     *
     * ⚠️ 硬要求无障碍会让"只给了 Shizuku 的用户"卡在引导页 ——
     * 但他其实**完全能用**（我们替他开无障碍）。那正是用户报的问题。
     *
     * ⚠️ 唯一的例外是"什么特权都没有、无障碍也没开"时才拦 ——
     * 那种情况确实一个窗口都建不出来。
     */
    val allReady = captureReady

    /*
     * ⚠️⚠️ 这里**曾经有一张"上次配好的权限没了"的红卡，已经删掉**
     * ============================================================
     * 用户的原话:
     *
     * > 而且你**也不需要加一个"上次配好的权限没了"的卡片，很丑**，
     * > **别做这些无用的**
     *
     * ⚠️ 他说得对，而且那张卡不只是"丑"—— 它当时还是**错的结论**:
     * 有 root 的用户被误判成"无障碍没了"，于是看到一张根本不成立的红卡。
     *
     * ⚠️ 现在校验只在**真的什么都用不了**时才把人送到这一页
     * （见 `MainViewModel.evaluateStartupIssue`），
     * 而这一页本身的卡片已经清楚标出哪一项没完成 ——
     * 再加一层横幅是**重复**，而且还更难看。
     */

    ScreenScaffold(
        title = "准备一下",
        subtitle = if (allReady) "全部就绪" else "完成后即可使用按键显示",
        modifier = modifier,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                /* ============================================================
                 * 采集模式（三选一）
                 * ============================================================
                 * ⚠️ 用户定的分组（2026-11-08）:
                 * 无障碍最省事（大多数用户）、Shizuku 次之、Root 最少人用，
                 * 所以顺序就是 无障碍 → Shizuku → Root。
                 *
                 * ⚠️ **三张卡各自的勾选只看它自己**（用户报过"授一个权限三个都打勾"）:
                 * - 无障碍:只看 `accessibilityOn`（不再因为"有 shell 能替你开"就算已授权）
                 * - Shizuku:只看 `shizukuGranted`
                 * - Root:只看 `rootAvailable`
                 * 「有 shell 时无障碍会自动开」这条信息放在 summary 里说明，不参与打勾。
                 */
                item { SectionHeader("采集模式") }

                item {
                    SetupCard(
                        icon = Icons.Default.Accessibility,
                        title = "无障碍授权",
                        required = !canGrantByShell,
                        granted = accessibilityOn,
                        summary = "兼容性最好，但功能不完整，只支持读物理键盘",
                        actionLabel = when {
                            accessibilityOn -> null
                            canGrantByShell -> "立即开启"
                            else -> "去开启"
                        },
                        onAction = {
                            if (canGrantByShell) {
                                viewModel.grantAccessibilityByShell()
                            } else {
                                AccessibilityGrant.openSettings(context)
                            }
                        },
                    )
                }

                item {
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { shellExpanded = !shellExpanded }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Shell 授权",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (shellExpanded) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (shellExpanded) "收起" else "展开",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (shellExpanded) {
                    item {
                        SetupCard(
                            icon = Icons.Default.Key,
                            title = "Shizuku 授权",
                            required = false,
                            granted = shizukuGranted,
                            summary = "功能完整，适合大多数设备",
                            isBusy = viewModel.isProbing,
                            actionLabel = if (shizukuGranted || viewModel.isProbing) null else "申请授权",
                            onAction = { viewModel.requestShizukuPermission(context.findActivity()) },
                        )
                    }

                    item {
                        AdbSetupCard(viewModel = viewModel) {
                            adbActivationLauncher.launch(
                                Intent(context, AdbActivationActivity::class.java),
                                androidx.core.app.ActivityOptionsCompat.makeCustomAnimation(
                                    context,
                                    R.anim.adb_slide_in,
                                    0,
                                ),
                            )
                        }
                    }
                }

                item {
                    SetupCard(
                        icon = Icons.Default.Security,
                        title = "Root 授权",
                        required = false,
                        granted = rootAvailable,
                        summary = if (rootAvailable) {
                            "功能完整，设备已 root"
                        } else {
                            "功能完整，适合已 root 的设备"
                        },
                        isBusy = viewModel.isProbing,
                        actionLabel = if (viewModel.isProbing) null else "检测 Root",
                        onAction = { viewModel.refreshCapabilities(force = true) },
                    )
                }

                /* ============================================================
                 * 其它
                 * ============================================================ */
                item { SectionHeader("其它") }

                item {
                    SetupCard(
                        icon = Icons.Default.BatteryAlert,
                        title = "忽略电池优化",
                        required = false,
                        granted = batteryIgnored,
                        summary = "避免后台被冻结导致按键中断",
                        actionLabel = if (batteryIgnored) null else "去设置",
                        onAction = { PermissionHelper.requestIgnoreBatteryOptimizations(context) },
                    )
                }

                /*
                 * ⚠️ 这里**不再有**"还差：…"或"需要 root"的提示（2026-11-15）。
                 *
                 * 用户的原话:
                 *
                 * > 未授权时下方文字显示的红字不对……三选一授权，无障碍、shizuku、
                 * > root 三选一都可以授权，但下面红字显示的是还差：无障碍服务、
                 * > 采集通道。这很明显不符。我建议把这个红字删了，毕竟标题已经
                 * > 写了三选一即可，没必要红字提示。
                 *
                 * ⚠️ 原来的红字与 `RootProbe.hint()` 都只站在"必须 root"的角度，
                 * 与"三选一"直接矛盾 —— 删掉比改一版更不容易再错。
                 * 每张卡片自己会显示"已授权 / 未开启 / 会自动开启"，
                 * 底部按钮 `enabled = allReady` 也已经表达了"还差东西"。
                 */
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { showSkipDialog = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("暂不授权")
                    }

                    Button(
                        onClick = {
                            /*
                             * ⚠️⚠️ **只有"真的授权齐全"才写这个标记**
                             * ============================================================
                             * 它决定**下次启动是否还走引导页**（见 `MainActivity`）。
                             *
                             * ⚠️ 这个按钮 `enabled = allReady`，所以走到这里
                             * 一定是"有可用的采集通道"了 —— 标记可以放心写。
                             */
                            viewModel.markSetupCompleted()
                            onFinished()
                        },
                        modifier = Modifier.weight(1f),
                        enabled = allReady,
                    ) {
                        Text("进入应用")
                    }
                }
            }
        }
    }

    if (showSkipDialog) {
        AlertDialog(
            onDismissRequest = { showSkipDialog = false },
            title = { Text("确认跳过？") },
            /*
             * ⚠️ **原文案已删除**（2026-12-12，A 方案）。
             *
             * 原来写的是"这一步只有本次生效 / 没授权的话按键读不到、悬浮窗也不会
             * 显示内容 / 下次打开应用会再校验一次，那时再授权也可以"。
             *
             * 用户判断：标题「确认跳过？」+ 按钮「仅本次跳过 / 继续授权」已经
             * 把后果说完了；而且重启软件会重新校验授权，**不存在"跳过一次就永远
             * 不能用"**，所以不需要额外安慰性说明。
             *
             * skill 第 1 条：不描述功能 —— 确认对话框本身就是"说明"。
             */
            confirmButton = {
                TextButton(
                    onClick = {
                        showSkipDialog = false
                        /*
                         * ============================================================
                         * ⚠️⚠️ **跳过：只进这次，不写"引导已完成"**
                         * ============================================================
                         * 用户的原话:
                         *
                         * > 跳过授权只是**本次**的跳过授权，**下次进入应该仍然再次校验**
                         *
                         * ⚠️ 所以这里**故意不调** `markSetupCompleted()` ——
                         * 那个标记是"已经真的配好了"，只在「进入应用」时写。
                         *
                         * ⚠️ 我原来在这里也调了它，后果是"点过一次跳过，
                         * 以后永远不再校验"（用户报的正是这个）。
                         *
                         * ⚠️ 另外**主动清一次标记**:万一用户以前完成过引导、
                         * 从设置里重新进来又点了跳过，也要回到"未完成"状态，
                         * 这样下次启动的校验才是有效的。
                         */
                        viewModel.resetSetupCompleted()
                        onFinished()
                    },
                ) {
                    Text("仅本次跳过")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSkipDialog = false }) { Text("继续授权") }
            },
        )
    }
}

/**
 * 引导项卡片。
 *
 * 固定结构：标题行（图标 + 标题 + 状态）、一句话说明、可选细节、可选按钮。
 * 没有大段正文，保证一眼能扫完。
 */
@Composable
private fun SetupCard(
    icon: ImageVector,
    title: String,
    required: Boolean,
    granted: Boolean,
    summary: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    isBusy: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    SettingsCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )

                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else if (granted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "已完成",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (detail != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = detail, style = MaterialTheme.typography.bodyMedium)
            }

            if (actionLabel != null || secondaryActionLabel != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (actionLabel != null && onAction != null) {
                        FilledTonalButton(onClick = onAction) { Text(actionLabel) }
                    }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        OutlinedButton(onClick = onSecondaryAction) { Text(secondaryActionLabel) }
                    }
                }
            }
        }
    }
}

/**
 * ADB 授权卡片（Shell 折叠盒里的第二张）。
 *
 * 按钮三态：
 * - 有 5555：`通过 5555 端口启动`
 * - 无端口、Android 11+：`启动` + `配对`
 * - 无端口、Android 10-：`不可用`
 */
/**
 * ADB 授权卡片（Shell 折叠盒里的第二张）。
 *
 * 配对码不再在应用内输入：点「配对」会打开开发者设置并挂一个**通知**，
 * 用户在通知栏的输入框里填 6 位码，配对服务收到后再调用 pair()。
 */
@Composable
private fun AdbSetupCard(viewModel: MainViewModel, onOpenActivation: () -> Unit) {
    val port = viewModel.adbPort
    val connected = viewModel.adbStatus.startsWith("已连接")

    LaunchedEffect(Unit) { viewModel.refreshAdbPort() }

    SetupCard(
        icon = Icons.Default.Terminal,
        title = "ADB 授权",
        required = false,
        granted = connected,
        summary = "功能完整，较为便捷",
        detail = if (connected) null else viewModel.adbStatus,
        isBusy = viewModel.adbBusy,
        actionLabel = "启动",
        onAction = onOpenActivation,
    )
}
