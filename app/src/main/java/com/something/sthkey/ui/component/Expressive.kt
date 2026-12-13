package com.something.sthkey.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp




/**
 * 设置列表的**视觉基元**（照 SukiSU 的 Material 侧组件）。
 *
 * ============================================================
 * ⚠️ 与旧版的三处区别（用户点名要的）
 * ============================================================
 * | 项 | 旧 | 新 |
 * |---|---|---|
 * | 分组内的行 | 共用一张卡片 + 之间画**分割线** | 每行一张**独立圆角矩形**，行与行之间留 2dp 缝 |
 * | 左侧图标 | 一个光秃秃的 22dp 图标 | 图标装在 **36dp 圆角方块**里（`secondaryContainer` 底） |
 * | 开关 | Material3 默认（纯色圆点） | 圆点里带 **对勾 / 叉**，切换动画更明显 |
 *
 * ⚠️ 为什么"独立圆角矩形"比"一张卡片 + 分割线"好看:
 * 分割线要求两侧必须严丝合缝，任何一处内边距不一致都会露出断线；
 * 独立矩形之间靠**缝隙**分隔，天然不会有这种问题，而且按下时的水波
 * 被自己的圆角裁住，不会糊到相邻行上。
 *
 * ⚠️ 与 SukiSU 的一处**有意偏差**:它按"组内第几项"区分圆角
 * （首尾 24dp、中间 6dp），我们统一用 18dp。
 * 原因是它那套需要知道**组内一共几项**，而我们的
 * `SettingsCard { ... }` 是个普通 lambda，数不出子项数量 ——
 * 硬数（用计数器）在有条件分支的页面里会错位。
 * 统一 18dp 视觉上同样是"每行独立圆角矩形"，且不会出错。
 */

/** 设置行的圆角。⚠️ 改这里会同时影响所有行，不要给单个页面单独调 */
private val RowShape = RoundedCornerShape(18.dp)

/**
 * 设置行的**垂直内边距**（2026-12-12，对齐 SukiSU / M3）。
 *
 * ============================================================
 * 为什么分两档，以及为什么是这两个数
 * ============================================================
 * SukiSU 的列表项直接用 M3 的 `ListItem`，它的规范高度是：
 *
 * | 内容 | 高度 |
 * |---|---|
 * | 只有标题 | **56dp** |
 * | 标题 + 副标题 | **72dp** |
 *
 * 而 SukiSU 设置页底部那几个「卸载 / 发送日志 / 关于」就是**只有标题**的，
 * 看起来明显更矮、也更紧凑 —— 用户要的就是这个观感。
 *
 * ⚠️ 我们原来是固定 `vertical = 14.dp`，结果：
 * - 有副标题 ≈ 24 + 2 + 20 + 28 = **74dp**（比 M3 高 2）
 * - 无副标题 ≈ 24 + 28 = **52dp**（比 M3 矮 4）
 *
 * 两个状态都偏，而且**差值 22dp 比 M3 的 16dp 大** —— 这就是"不协调"的来源。
 *
 * 现在按 M3 反推内边距（图标已同步缩到 36dp）：
 * - 有副标题：内容 24 + 2 + 20 = 46，`(72 - 46) / 2 = 13` → **13dp**
 * - 无副标题：内容 = **图标 36dp**（文字只有 24，被图标撑高），
 *   `(56 - 36) / 2 = 10` → **10dp**
 *
 * ⚠️ 无副标题那档的 10dp **正是 SukiSU 的留白**（它 36 图标 + 10×2 = 56）——
 * 这也是"必须先把图标从 40 缩到 36"的原因：40 的话 `40 + 10×2 = 60`，
 * 凑不出 56。
 * ⚠️ 内边距**不能小于 10dp**，否则图标会贴到行的上下边缘（用户明确要求
 * "不能出现组件上下区域抵到 icon 上的情况"）。
 */
private val RowPaddingWithSubtitle = 13.dp
private val RowPaddingWithoutSubtitle = 10.dp

/** 图标方块的圆角 */
private val IconTileShape = RoundedCornerShape(12.dp)

/**
 * 一行设置项的容器。
 *
 * ⚠️ 它**不画底色**，底色由外层 SettingsCard 提供（见 Common.kt 里的说明）。
 * 这里只负责两件事:圆角裁剪（让水波不糊到相邻行）与点击反馈。
 *
 * @param onClick 为 null 时不可点（纯展示行）
 * @param hasSubtitle 决定垂直内边距（见 [RowPaddingWithSubtitle] 的推导）
 */
@Composable
fun SettingRowSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    hasSubtitle: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    /*
     * 垂直内边距按"有没有副标题"取两档，见 [RowPaddingWithSubtitle] 的推导。
     */
    val verticalPadding = if (hasSubtitle) {
        RowPaddingWithSubtitle
    } else {
        RowPaddingWithoutSubtitle
    }

    /*
     * ⚠️ 分段圆角已**废弃**（2026-12-12 收尾）。
     *
     * 试过"SukiSU 式切开 + 首尾 20dp / 内部 6dp 圆角"，一共 5 个版本，
     * 全部否掉了。最后一条最关键：让行"浮出来"的唯一办法是把卡片底调暗
     * （`surfaceContainerLow`），但**卡片比周围暗一块观感很诡异**，
     * 比"没有分段圆角"更难看。用户决定不做。
     *
     * 结论：整块卡片同色 + `CardDivider` 横线分隔，用最早的可靠方案。
     * 圆角统一 `RowShape`（18dp）。
     */

    /*
     * ⚠️ 两种 `Surface` 重载分开用:
     * 可点版本会自带水波 + 语义 role，不可点版本则完全没有交互反馈。
     * 判断写成 `if` 而不是给 onClick 传空 lambda —— 传空 lambda 的话
     * 纯展示行也会响应点击（按下去有水波），用户会以为它能点。
     */
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = RowShape,
            /*
             * ============================================================
             * ⚠️⚠️ **行必须自己画底色**，否则分段圆角根本看不见（2026-12-12）
             * ============================================================
             * 这是"中间没有圆角"的真正原因：之前这里是 `Color.Transparent`，
             * 圆角虽然设了，但**画在一个透明层上** —— 视觉上的白底来自外层
             * `SettingsCard` 那一整块（20dp 圆角、不分段），
             * 于是所有行看起来都是同一个矩形，圆角全都白设。
             *
             * SukiSU 的 `ListItem` 是**每行自带** `surfaceBright` 底色的，
             * 圆角才有意义。现在对齐它。
             *
             * ⚠️ 代价：卡片里**非行内容**（`Text` / 滑块 / 自定义 Column）
             * 也需要底色，否则会糊到页面背景上。见 [SettingsCard] 里的处理。
             */
            color = Color.Transparent,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RowShape,
            /* 同上：分段圆角必须画在不透明的底色上才可见 */
            color = Color.Transparent,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * 图标方块：把图标装进一个圆角方块里。
 *
 * ⚠️ 这是 SukiSU 观感里很关键的一笔。纯图标排在左边会显得"散"，
 * 装进方块之后每行左侧有了一块**等宽的色块**，整列就对得很齐。
 *
 * ⚠️ 尺寸 40→36、图标 22→20（2026-12-12，对齐 SukiSU）
 * ============================================================
 * 原来 40dp 方块 + 22dp 图标。用户对比 SukiSU 后发现：我们的行想变紧凑时
 * **会被图标撑住** —— 40 + 12×2 = 64dp，做不下来。
 *
 * SukiSU 的 `IconTile` 是 **36dp + 20dp**，而它"只有标题"的行高是 **56dp**，
 * 因为 `36 + 10 × 2 = 56`，正好是 M3 `ListItem` 的默认留白。
 *
 * 用户选择对齐：**36 + 10 × 2 = 56**，与 SukiSU 数值完全一致。
 *
 * ⚠️ 改这里会影响**所有**列表行（设置 / 关于 / 调试 / 主页…）：
 * 整列图标会略微收窄。这是有意的 —— 观感更精致、也更紧凑。
 * ⚠️ 图标仍占方块的 55%（20/36），比例不变，只是整体小了一号。
 *
 * @param enabled 为 false 时整块压暗 —— 禁用态必须**看得出来**，
 *                否则用户会以为点了没反应。
 * @param rotationDegrees 图标自身的旋转角度（**方块不转**）。
 *                ⚠️ 主页组合行的展开三角用它:方块保持不动、只转三角，
 *                这样和"其它行左侧的方块"是同一个形状，观感才统一
 *                （用户的要求:「配置组合左侧的小三角按钮，应该加上圆角正方形底」）。
 */
@Composable
fun IconTile(
    icon: ImageVector,
    contentDescription: String? = null,
    enabled: Boolean = true,
    rotationDegrees: Float = 0f,
) {
    val alpha = if (enabled) 1f else 0.38f
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(IconTileShape)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = alpha)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotationDegrees),
            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = alpha),
        )
    }
}

/**
 * 可点的图标方块（主页配置行左侧那个「编辑」按钮、组合行的展开三角）。
 *
 * ⚠️ 单独一个函数而不是给 [IconTile] 加可空的 `onClick`:
 * 不可点的图标方块在列表里到处都是（当装饰用），
 * 加一个可空的 `onClick` 会让「这块能不能点」变得含糊。
 */
@Composable
fun IconTileButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    rotationDegrees: Float = 0f,
) {
    Box(
        modifier = modifier
            .clip(IconTileShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        IconTile(
            icon = icon,
            contentDescription = contentDescription,
            enabled = enabled,
            rotationDegrees = rotationDegrees,
        )
    }
}

/**
 * 带对勾 / 叉的开关。
 *
 * ⚠️ 只是 Material3 `Switch` 加上 `thumbContent` —— 圆点里画图标，
 * 切换时图标跟着**转**（Material3 自带），这就是"更灵动"的来源。
 * 自己画一个的话这些细节都要重做，而且容易和系统动效对不上。
 *
 * ⚠️ 未选中时画**叉**而不是留空:留空的话用户分不清"关闭"与"不可用"。
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SwitchColors = expressiveSwitchColors(),
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
        enabled = enabled,
        colors = colors,
    )
}

/**
 * 开关配色。
 *
 * ⚠️ 只覆盖**图标**与**禁用态**几项，其余保持 Material3 默认 ——
 * 自己把轨道色也改掉的话，深色模式下很容易和行背景糊在一起。
 */
@Composable
fun expressiveSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedIconColor = MaterialTheme.colorScheme.primary,
    uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
)

/**
 * 分组之间的空隙（`CardDivider` 的新实现）。
 *
 * ⚠️ 现在**不再画线**了:行与行本来就靠 `SettingsCard` 的 2dp 缝隙分隔。
 * 保留这个函数是为了不改动二十来个页面的调用点 ——
 * 它现在只额外多留一点点缝，用来区分"同一张卡片里的两小组"。
 */
@Composable
fun RowGap() {
    Spacer(modifier = Modifier.height(2.dp))
}

/** 行内的横向间隔（图标与文字之间） */
@Composable
internal fun RowLeadingGap() {
    Spacer(modifier = Modifier.width(12.dp))
}

/** 行内的文字列（标题 + 副标题），占满剩余宽度 */
@Composable
internal fun RowScope.RowTextColumn(
    title: String,
    subtitle: String?,
) {
    Column(
        modifier = Modifier.weight(1f),
        /*
         * ⚠️ 主标题与副标题之间留 **2dp**:
         * 用户对比 SukiSU 后指出「主标题与副标题之间有一点间隔，
         * 让组件整体看起来不会太高」—— 紧紧贴在一起会显得行更笨重。
         */
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        androidx.compose.material3.Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (subtitle != null) {
            androidx.compose.material3.Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
