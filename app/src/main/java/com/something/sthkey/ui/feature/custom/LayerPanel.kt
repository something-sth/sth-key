package com.something.sthkey.ui.feature.custom

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.something.sthkey.domain.custom.CustomComponent
import com.something.sthkey.domain.custom.displayName
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * **图层面板**（2026-12-13）。
 *
 * ============================================================
 * ⚠️⚠️ 拖拽排序用第三方库 [Calvin-LL/Reorderable]，**不要手写**
 * ============================================================
 * 手写那版连出 6 个 bug（长按脱手、松手回弹、拖 A 动 B、拖不到顶…），
 * 每一个都要单独排查手势竞争、pointerInput key、行距换算、边缘滚动……
 * 而这些正是该库的核心场景，已被 Lawnchair / Home Assistant / Mihon 等采用。
 *
 * 库的模型极简，`onMove` 里**直接改列表**即可：
 * ```kotlin
 * val state = rememberReorderableLazyListState(lazyListState) { from, to ->
 *     list = list.toMutableList().apply { add(to.index, removeAt(from.index)) }
 * }
 * ```
 * 让位动画、边缘自动滚动、拖动视觉都归库管。
 *
 * ⚠️ 库的 FAQ 有一条正好对应我们踩过的坑：
 * > `onMove` expects the list to be **updated before it returns**.
 * > If the list is updated after `onMove` returns, the dragging item will flicker.
 * 所以 `onMove` 里必须**同步**提交，不能 `launch`。
 *
 * ============================================================
 * 列表方向：**上面 = 图层高**
 * ============================================================
 * 配置字段的约定是**靠后 = 图层高**（`CustomKeyGrid` 顺序遍历，末尾最后画、盖在最上）。
 *
 * 面板显示时用 `asReversed()` 翻成直觉顺序：列表最上方 = 图层最高。
 * **反转只发生在这里**：显示时翻一次、提交重排时翻回去。
 *
 * ============================================================
 * ⚠️ 尺寸必须给**确定值**，不能用 `heightIn`
 * ============================================================
 * 面板装在 `DropdownMenu` 里，它会向内容求 **intrinsic 尺寸**来决定自己的宽度；
 * 而 `LazyColumn` 是 `SubcomposeLayout`，**不支持 intrinsic 测量**，会直接崩：
 * `IllegalStateException: Asking for intrinsic measurements of SubcomposeLayout...`
 *
 * 给固定 `.height()` 后，求 intrinsic 时能**立即返回**该值、不再往里递归。
 * 宽度同理（`width(LAYER_PANEL_WIDTH)`）。
 *
 * @param onReorder 新顺序的**字段 id 列表**（已按字段顺序排好）
 * @param onToggleHidden 切换某个组件的隐藏状态
 */
@Composable
fun LayerPanel(
    components: List<CustomComponent>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onAdd: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    /*
     * 显示顺序：字段反转。索引 0 = 列表最上面 = 图层最高。
     *
     * ⚠️ 拖动过程中库会**多次**回调 `onMove`，每次我们都直接提交 ——
     * 所以这里的 `displayList` 在每次重组后都会跟着 `components` 变。
     */
    val displayList = remember(components) { components.asReversed() }

    val lazyListState = rememberLazyListState()

    /*
     * ⚠️ `onMove` 里**同步**改列表（库的 FAQ 明确要求）：
     * 若在它返回之后才更新，被拖的那一项会闪烁/跳回。
     */
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val moved = displayList.moved(from.index, to.index)
        /* 显示顺序 → 翻回字段顺序提交 */
        onReorder(moved.asReversed().map { it.id })
    }

    Column(modifier = modifier.width(LAYER_PANEL_WIDTH)) {
        /* ---------------- 顶部操作条 ---------------- */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = "添加组件")
            }
            IconButton(onClick = onDuplicate, enabled = selectedId != null) {
                Icon(Icons.Default.ContentCopy, contentDescription = "复制选中组件")
            }
            IconButton(onClick = onDelete, enabled = selectedId != null) {
                Icon(Icons.Default.Delete, contentDescription = "删除选中组件")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (displayList.isEmpty()) {
            Text(
                text = "还没有组件",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }

        /*
         * ⚠️ **固定高度**（不是 `heightIn`）：见函数说明里 intrinsic 尺寸那条。
         * 高度按内容估一个，超出部分由 LazyColumn 自己滚。
         */
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(LAYER_LIST_HEIGHT)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                /*
                 * 留缝分隔（不用分割线）：分割线会让列表看起来是"一整块连通的面"，
                 * 拖动排序时视觉上分不清行。与主题设置页同一套做法。
                 */
                verticalArrangement = Arrangement.spacedBy(LAYER_ROW_GAP),
            ) {
                items(
                    items = displayList,
                    key = { it.id },
                ) { component ->
                    /*
                     * ⚠️ `ReorderableItem` 的 key 必须与外层 `items` 的 key 一致。
                     * 拖动靠它认"哪一项在动"，不一致就会拖 A 动 B。
                     */
                    ReorderableItem(reorderableState, key = component.id) { isDragging ->
                        LayerRow(
                            component = component,
                            selected = component.id == selectedId,
                            dragging = isDragging,
                            modifier = Modifier
                                /* 长按整行即可拖动；点击同时负责选中 */
                                .longPressDraggableHandle(
                                    onDragStarted = {},
                                    onDragStopped = {},
                                )
                                .clickable { onSelect(component.id) },
                            onToggleHidden = { onToggleHidden(component.id) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 一行图层。
 *
 * 布局：`[眼睛] [名称……]`。
 *
 * ⚠️ 右侧**不放拖动指示图标** —— 拖动是长按整行触发的，
 * 放个图标看起来像"点它能拖"，点了却只选中，反而误导。
 */
@Composable
private fun LayerRow(
    component: CustomComponent,
    selected: Boolean,
    dragging: Boolean,
    modifier: Modifier = Modifier,
    onToggleHidden: () -> Unit,
) {
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        dragging -> MaterialTheme.colorScheme.surfaceBright
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = LAYER_ROW_HEIGHT)
            .background(bg, RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleHidden) {
            Icon(
                imageVector = if (component.hidden) {
                    Icons.Default.VisibilityOff
                } else {
                    Icons.Default.Visibility
                },
                contentDescription = if (component.hidden) "显示组件" else "隐藏组件",
                tint = if (component.hidden) fg.copy(alpha = 0.38f) else fg,
            )
        }

        Text(
            /* ⚠️ 统一走 displayName()：含"类型 · 摘要"与媒体未选资源的特例 */
            text = component.displayName(),
            style = MaterialTheme.typography.bodyMedium,
            /* 隐藏的行文字变淡：这是"它当前不显示"的最快提示 */
            color = if (component.hidden) fg.copy(alpha = 0.45f) else fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
    }
}

/**
 * 把 [from] 位置的元素移到 [to]。
 *
 * ⚠️ **不能**用 `Collections.swap` —— 那是交换，不是移动。
 */
private fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to || from !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** 图层行高 —— 与 `SettingItem` 无副标题时一致（56dp） */
private val LAYER_ROW_HEIGHT = 56.dp

/** 行与行之间留的缝 —— 让拖动排序时每一行是独立的一块 */
private val LAYER_ROW_GAP = 4.dp

/**
 * 面板宽度。
 *
 * ⚠️ 从 240 提到 280：列表显示的是 `displayName()` 的完整名字
 * （`按键 · LMB`、`图片 · combat.png`），240 太窄会频繁截断。
 *
 * ⚠️ 固定宽度也是 `DropdownMenu` 求 intrinsic 时的快速返回值。
 */
private val LAYER_PANEL_WIDTH = 280.dp

/**
 * 列表区高度。
 *
 * ⚠️ **必须是确定值**（不能 `heightIn`）：`DropdownMenu` 求 intrinsic 时
 * 需要一个能立刻返回的高度，否则会递归进 `LazyColumn` 直接崩溃。
 *
 * 取 360dp：手机上约能看 6 行，再多靠内部滚动。
 */
private val LAYER_LIST_HEIGHT = 360.dp
