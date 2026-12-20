package com.something.sthkey.ui.feature.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.something.sthkey.BuildConfig
import com.something.sthkey.data.permission.PermissionHelper
import com.something.sthkey.ui.AppLinks
import com.something.sthkey.ui.MainViewModel
import com.something.sthkey.ui.component.CardDivider
import com.something.sthkey.ui.component.ScrollableScreen
import com.something.sthkey.ui.component.SectionHeader
import com.something.sthkey.ui.component.SectionHint
import com.something.sthkey.ui.component.SettingItem
import com.something.sthkey.ui.component.SettingsCard
import com.something.sthkey.ui.feature.announcement.AnnouncementDialog
import com.something.sthkey.ui.feature.announcement.AppAnnouncement



/**
 * 关于页。
 *
 * 内容沿用旧项目的"关于"：GitHub 仓库、GPLv3 许可证、QQ 交流群、开发者信息。
 * 链接统一走 [PermissionHelper.openUrl]，内部会捕获"没有浏览器"这类异常，
 * 不会出现点了没反应或直接崩溃。
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel,
) {
    val context = LocalContext.current

    /** 是否打开更新公告（**浏览模式**：可随时关闭，也不需要读满倒计时） */
    var showAnnouncement by remember { mutableStateOf(false) }

    /** 是否打开「捐赠」弹窗 */
    var showDonate by remember { mutableStateOf(false) }

    ScrollableScreen(
        title = "关于",
        subtitle = "版本 v${BuildConfig.VERSION_NAME}",
        onBack = onBack,
        modifier = modifier,
    ) {
        /*
         * ============================================================
         * 应用介绍
         * ============================================================
         */

        item {
            SettingsCard {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "sth key",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    /*
                     * 构建标记。
                     *
                     * 显示的格式固定为 `月日-时分秒`（例如 0926-143207），
                     * 显示成 `构建 0926-143207`，用来回答"我装的是哪一次构建"。
                     * 排查问题时先看它 —— "手机上还是旧包"是排查里最常见的假象之一。
                     */
                    Text(
                        text = "构建 ${BuildConfig.BUILD_TAG}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "读取外接键盘、鼠标与手柄输入，并在悬浮窗中实时显示按键状态。" +
                            "支持 root / Shizuku / 无障碍三种通道。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (BuildConfig.DEBUG) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "调试构建（debug）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        /*
         * ============================================================
         * 链接
         * ============================================================
         */

        /*
         * ============================================================
         * 更新
         * ============================================================
         * 「检查更新」手动触发一次；开关控制**启动时**是否自动检查（默认开）。
         *
         * ⚠️ 自动检查有 24h 冷却，手动检查不受限 —— 滑块/开关的判断都在 ViewModel，
         * 这里只负责点与显示。
         */
        item { SectionHeader("更新") }

        item {
            SettingsCard {
                SettingItem(
                    title = "检查更新",
                    subtitle = when {
                        viewModel.updateChecking -> "正在检查…"
                        viewModel.updateInfo != null -> "发现新版本 v${viewModel.updateInfo?.versionName}"
                        else -> "当前已是最新版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
                    },
                    leadingIcon = Icons.Rounded.Refresh,
                    onClick = { viewModel.checkForUpdates(manual = true) },
                )

                CardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "启动时检查更新",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    com.something.sthkey.ui.component.ExpressiveSwitch(
                        checked = viewModel.checkUpdateOnLaunch,
                        onCheckedChange = viewModel::setCheckUpdateOnLaunchEnabled,
                    )
                }
            }
        }

        /*
         * ============================================================
         * 支持项目
         * ============================================================
         * ⚠️ 单独一栏而不是塞进「项目链接」里:
         * 上面那几行都是"出去看"（浏览器/QQ），这一行是"点开一个窗口"，
         * 混在一起会让用户以为点捐赠也会跳走。
         */

        item { SectionHeader("支持项目") }

        item {
            SettingsCard {
                SettingItem(
                    title = "捐赠",
                    subtitle = "支持开发者",
                    leadingIcon = Icons.Rounded.Favorite,
                    onClick = { showDonate = true },
                )
            }
        }

        item { SectionHeader("项目链接") }

        item {
            SettingsCard {
                SettingItem(
                    title = "GitHub 开源仓库",
                    leadingIcon = Icons.Rounded.Code,
                    subtitle = "something-sth/sth-key",
                    /* 仓库路径是**元数据**，关掉说明也要显示 */
                    essential = true,
                    onClick = { PermissionHelper.openUrl(context, AppLinks.GITHUB_REPO) },
                    trailing = { Chevron() },
                )

                CardDivider()

                SettingItem(
                    title = "GPL-3.0 License",
                    leadingIcon = Icons.Rounded.Description,
                    subtitle = "查看许可证原文",
                    onClick = { PermissionHelper.openUrl(context, AppLinks.LICENSE) },
                    trailing = { Chevron() },
                )

                CardDivider()

                SettingItem(
                    title = "QQ 交流反馈群",
                    leadingIcon = Icons.Rounded.Groups,
                    subtitle = "群号 ${AppLinks.QQ_GROUP_NUMBER}",
                    /* 群号是**元数据**，关掉说明也要显示 */
                    essential = true,
                    onClick = {
                        if (!PermissionHelper.openUrl(context, AppLinks.QQ_GROUP)) {
                            Toast.makeText(
                                context,
                                "没有可打开链接的应用，请手动搜索群号 ${AppLinks.QQ_GROUP_NUMBER}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    trailing = { Chevron() },
                )
            }
        }

        item {
            SectionHint(
                text = "唤不起 QQ 时搜群号 ${AppLinks.QQ_GROUP_NUMBER}",
                /* 兜底操作建议 —— 关掉说明后仍要留着，否则用户唤不起 QQ 就卡住了 */
                essential = true,
            )
        }

        /*
         * ============================================================
         * 支持的人（2026-12-20）
         * ============================================================
         * ⚠️ 名单为空时**整节不显示**（`supporters` 现在是空的，等名单补上
         * 自动出现）。所以这里用 `if (supporters.isNotEmpty())` 包起来，
         * 否则会出现一个「支持的人」标题下面空着一张卡。
         *
         * ⚠️ 每行**不可点**（用户要求："点击不做交互，简单一些"）——
         * 所以用的是 `SupporterRow` 而不是 `SettingItem`（后者带 ripple）。
         */
        if (supporters.isNotEmpty()) {
            item { SectionHeader("支持的人") }

            /*
             * ⚠️ **`essential = true`**（用户要求）—— 这行"顺序不代表排名"是**重要信息**，
             * 不能被「显示设置项说明」开关隐藏（那开关是给"看着烦的解释文案"用的，
             * 而这行是防止用户误读成排行榜的事实说明）。
             */
            item {
                SectionHint(
                    text = "顺序不代表排名",
                    essential = true,
                )
            }

            item {
                SettingsCard {
                    supporters.forEachIndexed { index, supporter ->
                        SupporterRow(supporter = supporter)
                        if (index != supporters.lastIndex) {
                            CardDivider()
                        }
                    }
                }
            }
        }

        /*
         * ============================================================
         * 开发者
         * ============================================================
         */

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "开发者：${AppLinks.DEVELOPER}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "多多支持谢谢喵~",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    /*
     * ============================================================
     * 更新公告（浏览模式）
     * ============================================================
     * 从「关于」页进来是回看历史，不是"必读公告"：
     * 所以随时可以关掉，也不需要读满倒计时。
     */
    if (showDonate) {
        DonateDialog(onDismiss = { showDonate = false })
    }

    if (showAnnouncement) {
        AnnouncementDialog(
            initialVersion = AppAnnouncement.latest.version,
            requireReading = false,
            onConfirm = { showAnnouncement = false },
            onDismiss = { showAnnouncement = false },
        )
    }
}

/** 列表项右侧的指示箭头 */
@Composable
private fun Chevron() {
    Text(
        text = "›",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
