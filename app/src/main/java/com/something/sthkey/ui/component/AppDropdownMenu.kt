package com.something.sthkey.ui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * ============================================================
 * **SukiSU 风格的菜单**（Material 3 Expressive，2026-12-19）
 * ============================================================
 *
 * 用户的原话：
 * > "把 menu 组件样式换一下，换成 sukisu 的 menu 组件那样"
 *
 * SukiSU 的菜单（源码 `ui/component/material/ExpressiveMenu.kt` +
 * `SegmentedList.kt` 的 `SegmentedDropdownItem`）是 **M3 Expressive** 的分组菜单：
 *
 * ```kotlin
 * DropdownMenuPopup(expanded, onDismissRequest) {
 *     DropdownMenuGroup(shapes = MenuDefaults.groupShapes()) {
 *         SelectableDropdownMenuItem(
 *             text = { Text(...) },
 *             selected = index == safeIndex,
 *             shapes = MenuDefaults.itemShape(index = index, count = items.size),
 *             selectedLeadingIcon = { Icon(Icons.Filled.Check, ...) },
 *         )
 *     }
 * }
 * ```
 *
 * 与旧 `DropdownMenu` 的差别：
 *
 * | 旧（Material 3 standard） | 新（Expressive / SukiSU） |
 * |---|---|
 * | 整块一条，4dp 圆角 | **分组卡片**，圆角约 16dp；首/末项圆角不同 |
 * | 选中项右侧打勾文字 | **选中项前面带 Check 图标** + 选中容器色 |
 * | 菜单本身是圆角矩形 | 菜单内**可分多组**，组间有间隙 |
 *
 * ⚠️ 这些 API 都在我们用的 material3 1.5.0-alpha28 里 ——
 * **不需要新增依赖**（与 SukiSU 用的是同一套版本，见 `libs.versions.toml`）。
 *
 * ⚠️ 全部标了 `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` ——
 * 它们在 Material3 里还是实验 API，升级依赖时可能需要跟着改。
 */

/**
 * 打开一个 SukiSU 风格的菜单。
 *
 * @param content 菜单内容（通常是一组 [AppMenuItem] 或 [AppSelectableMenuItem]）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        /*
         * ⚠️ `groupShapes()` 给的是**单组**的四个角形状
         * （第一组的上圆/下圆等）—— 我们的菜单只有一个组，用默认即可。
         *
         * 想要多组的话：在 content 里放多个 `DropdownMenuGroup`，
         * 每组按 `itemShape` 的 `index/count` 分配形状（SukiSU 就是这么做的）。
         */
        DropdownMenuGroup(shapes = MenuDefaults.groupShapes()) {
            content()
        }
    }
}

/**
 * 菜单里的一条**普通项**（不可选中/勾选）。
 *
 * ⚠️ 与旧 `DropdownMenuItem` 的差异：形状由 `shapes` 决定，
 * 首项/中间/末项圆角不同（`MenuDefaults.itemShape(index, count)`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    /*
     * ⚠️ 普通项用**带 `shape: Shape` 的 `DropdownMenuItem` 重载**，
     * 不用 `SelectableDropdownMenuItem(selected = false)` ——
     * 后者是为"可选项"设计的，传 selected=false 也会走可选样式，
     * 可能会为 check 图标预留位置（文字右移一截）。
     *
     * `shape` 与可选项目的 `MenuDefaults.itemShape(index, count).shape`
     * 用同一个值，保证首/末项圆角一致。
     *
     * ⚠️ 不能用 `shapes: MenuItemShapes` 那个重载：它的参数名在这版里
     * 不是 `shapes`（编译报 `No parameter with name 'shapes'`），用 `shape` 版最稳。
     */
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = {
            if (enabled) onClick()
        },
        shape = MenuDefaults.itemShape(index = index, count = count).shape,
        modifier = modifier,
        leadingIcon = leadingIcon,
        enabled = enabled,
    )
}

/**
 * 菜单里的一条**可选中项**（SukiSU 的 `SegmentedDropdownItem` 就是它）。
 *
 * 选中项：
 * - 前面有一个 **Check 图标**（`selectedLeadingIcon`）
 * - 背景/文字用**选中容器色**（`MenuDefaults.selectableItemColors()` 里的
 *   `SecondaryContainer` 一套，与 SukiSU 的 `ListItemSelectedContainerColor` 对应）
 *
 * ⚠️ `selectedLeadingIcon` 传的是 `Icons.Filled.Check` ——
 * 与 SukiSU 的 `SegmentedList.kt` 传入的是同一个图标。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppSelectableMenuItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    enabled: Boolean = true,
) {
    SelectableDropdownMenuItem(
        selected = selected,
        onClick = {
            if (enabled) onClick()
        },
        text = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        shapes = MenuDefaults.itemShape(index = index, count = count),
        modifier = modifier,
        selectedLeadingIcon = {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        },
        enabled = enabled,
    )
}
