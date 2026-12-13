package com.something.sthkey.ui.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * 通用列表项。
 *
 * 设置页、关于页、调试页大量使用"标题 + 副标题 + 尾部"的结构，
 * 统一到这里，避免每个页面重复写 Row/Column 排版。
 *
 * ============================================================
 * ⚠️ 现在的样子（照 SukiSU 的 Material 侧组件）
 * ============================================================
 * | 部分 | 做法 |
 * |---|---|
 * | 整行 | **独立圆角矩形**（`SettingRowSurface`，18dp 圆角），不再是"卡片 + 分割线" |
 * | 左图标 | 装在 36dp 圆角方块里（`IconTile`），整列对齐 |
 * | 可点行 | 自动在尾部补一个 ‹ 箭头 |
 *
 * ============================================================
 * ⚠️ 副标题受「显示设置项说明」开关控制（2026-12-12）
 * ============================================================
 * 用户的想法：默认给副标题（新用户看得懂），老用户可以在
 * 设置 → 主题设置 里关掉，界面就变紧凑。
 *
 * 但**不是所有副标题都该消失**，它们分两类：
 *
 * | 类 | `essential` | 开关关掉后 | 例子 |
 * |---|---|---|---|
 * | 解释性 | `false`（默认） | **隐藏** | "沿键帽外框画一圈" |
 * | 必需信息 | `true` | **保留** | 状态、错误诊断、版本号、群号、路径 |
 *
 * ⚠️ 判 `essential = true` 的判据是**"没有它用户会丢失事实"**，
 * 而不是"它有用"：开关状态（`root → Shizuku`）、错误原因、
 * 文件路径、版本号都属于事实；而"这个功能是干嘛的"属于解释。
 *
 * @param onClick 为 null 时整行不可点击（纯展示项）
 * @param essential 见上面的表
 */
@Composable
fun SettingItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    essential: Boolean = false,
) {
    /*
     * ⚠️ 只在**需要**时读 prefs（`essential = true` 的行不影响），
     * 但 Compose 的 `remember` 不能条件调用，所以统一读一次。
     *
     * ⚠️ 用全局的 [SettingSubtitlesVisibility] 而不是把开关值一层层传下来：
     * 这个开关是**全局**的，每个调用点都传一遍参数等于给"加新设置项"制造门槛 ——
     * 而"新加的行忘了传"的表现就是"这个开关有时候不生效"，那种 bug 极难发现。
     */
    val showSubtitles = SettingSubtitlesVisibility.enabled
    val effectiveSubtitle = if (essential || showSubtitles) subtitle else null

    /*
     * ⚠️ `hasSubtitle` 传的是**实际会显示的那个**（`effectiveSubtitle`），
     * 不是调用方传进来的 `subtitle` —— 关掉「显示设置项说明」后副标题不画了，
     * 行高也必须跟着变矮，否则会留出一条空白的行高。
     */
    SettingRowSurface(
        modifier = modifier,
        onClick = onClick,
        hasSubtitle = effectiveSubtitle != null,
    ) {
        if (leadingIcon != null) {
            IconTile(icon = leadingIcon)
            RowLeadingGap()
        }

        RowTextColumn(title = title, subtitle = effectiveSubtitle)

        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        } else if (onClick != null) {
            /*
             * ⚠️ 可点行**自动**补箭头:这是"点进去"的通用暗示。
             * 只在 `trailing == null` 时补 —— 传了 `trailing` 说明调用方
             * 自己画了右边的东西（开关、数值…），再挤一个箭头会很难看。
             */
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 开关列表项。
 *
 * 整行可点（点哪都能切换）比只有开关本身可点要好用得多，
 * 触摸目标更大，也是 Material 的推荐做法。
 */
@Composable
fun SwitchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    /** 副标题是否属于**必需信息**（状态/诊断），见 [SettingItem] 的说明 */
    essential: Boolean = false,
) {
    SettingItem(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        essential = essential,
        onClick = { if (enabled) onCheckedChange(!checked) },
        trailing = {
            /*
             * ⚠️ 用 `ExpressiveSwitch`（圆点里带对勾/叉），不是裸的 `Switch`。
             * 开关自己的 `onCheckedChange` 也要判 `enabled` ——
             * 禁用态下 Material3 虽然不响应，但这里再判一次更保险。
             */
            ExpressiveSwitch(
                checked = checked,
                onCheckedChange = { if (enabled) onCheckedChange(it) },
                enabled = enabled,
            )
        },
    )
}
