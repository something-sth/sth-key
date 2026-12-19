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
import androidx.compose.foundation.layout.size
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
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material3.Surface
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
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
/**
 * **图层面板浮层**（2026-12-19）：带展开/收起动画的外壳。
 *
 * ============================================================
 * ⚠️ 为什么从 `DropdownMenu` 换成 `Popup` + `AnimatedVisibility`
 * ============================================================
 * `DropdownMenu` 自带淡入 + 缩放，跟"从按钮下面展开一块面板"的感觉不搭：
 * 它更像"菜单"，而不是"展开的浮层"。
 *
 * 现在自己画：
 * - **容器高度**从 0 展开到目标高度；
 * - **内容**同时向上 8dp 位移 + 淡入（避免"突然弹出"的突兀感）；
 * - 收起时反向。
 *
 * ⚠️ 点外部关闭：`Popup` 的 `dismissOnClickOutside = true` ——
 * 与 `DropdownMenu` 的 `onDismissRequest` 等价。
 * `onDismissRequest` 参数在 Compose 1.5+ 叫 `dismissRequest` 的变体也有，
 * 这里用 `Popup(onDismissRequest = ...)` 的公开重载（它在所有版本都有）。
 *
 * ⚠️ 高度必须**确定**（见 [LayerPanel] 顶部 intrinsic 那条），
 * 动画的 `targetHeight` 也按同一份行数算法算。
 */
@Composable
fun LayerPanelPopup(
    components: List<CustomComponent>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onAdd: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    /*
     * ============================================================
     * 展开 / 收起动画（2026-12-19 加收起）
     * ============================================================
     * 之前只有展开：`visible` 一置 false 就立刻 `onDismiss()`，Popup 直接消失。
     *
     * 现在：
     * - 展开：`visible = true` → 高度 0 → 目标（弹簧，可轻微过冲）
     * - 收起：`closing = true` → 高度 → 0（弹簧，阻尼 1.0 不弹），
     *   **动画走完**再 `onDismiss()`
     *
     * ⚠️ 「等动画走完」用 `Animatable.animateTo`（suspend）——
     * 它返回时正是动画结束，比 `delay(固定毫秒)` 可靠
     * （弹簧没有固定时长，而且阻尼 0.6 会过冲）。
     */
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }

    /*
     * 启动动画：`visible` 先置 true（展开）。
     */
    LaunchedEffect(Unit) { visible = true }

    /*
     * ⚠️ **收起请求**：调用方点外面 / 返回键时，不直接真的关掉 ——
     * 先置 `closing = true`，等高度动画走完再 `onDismiss()`。
     */
    val requestClose: () -> Unit = {
        if (!closing) closing = true
    }

    /*
     * ⚠️ **锚定在按钮下方**。
     * ============================================================
     * `Popup(alignment = TopStart)` 是相对**父 `Box`** 定位的 ——
     * 而那个 `Box` 里放的正是图层按钮，所以不加 `offset` 的话
     * 面板会**盖住按钮**（之前 `DropdownMenu` 会自动放到下方，所以没这个问题）。
     *
     * 这里用 `offset` 往下挪一个按钮高度（`LAYER_ANCHOR_HEIGHT`）。
     * `alignment = TopStart` + `x = 0` → 与按钮左缘对齐。
     */
    /*
     * ⚠️⚠️ **`offset.x = LAYER_BUTTON_START_PADDING`（8dp）**（2026-12-19 第三次修正）。
     * ============================================================
     * 为什么不能是 0（踩过两次）：
     *
     * `Popup` 的 `anchorBounds` 取的是**父节点（Box）在窗口里的位置**
     * （Compose 源码 `Popup.kt`：`popupPosition += anchorBounds.left`）。
     * 而 `Box(padding(8dp))` 只会把**子项**往里推 ——
     * **Box 自己的 bounds 还在 0**。所以：
     *
     * | 写法 | 面板落点 |
     * |---|---|
     * | Box 有 padding，offset.x = 0 | **0** → 比按钮（8）**偏左** |
     * | 按钮有 padding，offset.x = 8 | **8** → 与按钮（8）**对齐** ✅ |
     *
     * ✅ 现在就是这么做的：**Box 不设 padding**（bounds 在 0），
     * 按钮自己 `.padding(start = LAYER_BUTTON_START_PADDING)`，
     * 面板 `offset.x` 取同一个值 —— 两边都从 0 起算，**严格对齐**。
     *
     * y：`LAYER_ANCHOR_HEIGHT` = 按钮的自然高度（约 40dp），
     * 面板从它**正下方**开始。
     */
    /*
     * ⚠️ **x = 0**（最终）。
     * ============================================================
     * 按钮的 modifier 现在是 `.width(220).padding(start = 8)` ——
     * `width` 在前，所以**按钮本身从 0 开始**（总宽 220），
     * `padding(start = 8)` 只是把**内容**往里缩。
     *
     * 而 `Popup` 的 anchor = Box 的位置（0）→ `offset.x = 0` 对齐按钮左缘。
     * （之前 `.padding(start)` 写在 `width` 前时，按钮总宽 228、左缘在 8，
     *   所以那时候需要 offset.x = 8 —— **两种写法对应不同的 offset**。）
     */
    val density = LocalDensity.current
    val anchorPx = with(density) { LAYER_ANCHOR_HEIGHT.roundToPx() }
    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(x = 0, y = anchorPx),
        /*
         * ⚠️ **点外面 / 返回键** → 走 `requestClose`（先播收起动画），
         * 不是直接 `onDismiss`。
         */
        onDismissRequest = requestClose,
        properties = PopupProperties(focusable = true),
    ) {
        /*
         * ⚠️ 目标高度要算出来（与 List 里那个算法一致），否则动画长度不对。
         *
         * ⚠️ 面板总高 = 顶部操作条 + 分隔线 + 列表区。
         * 顶部条/分隔线的高度是固定的，列表区按行数算。
         */
        val rowStep = LAYER_ROW_HEIGHT + LAYER_ROW_GAP
        val rows = components.size.coerceAtLeast(1).coerceAtMost(LAYER_MAX_VISIBLE_ROWS)
        val listHeight = rowStep * rows + LAYER_LIST_PADDING_VERTICAL * 2
        val targetHeight = LAYER_TOOLBAR_HEIGHT + LAYER_DIVIDER_HEIGHT + listHeight
        /*
         * ⚠️⚠️ **弹簧参数照 Material 3 的 fast spatial token**
         * ============================================================
         * 官方 `DropdownMenu` 的展开动画用的就是它
         * （`Menu.kt` 里 `scaleAnimationSpec = MotionSchemeKeyTokens.FastSpatial`）——
         * **不是**一个固定 200ms 的 tween。
         *
         * | 值 | 说明 |
         * |---|---|
         * | damping **0.6** / stiffness **800** | 边界类动画（可轻微过冲） |
         * | damping 1.0 / stiffness 3800 | 透明度类（不弹） |
         *
         * 所以这里也用 `spring`，`dampingRatio = 0.6f` — 展开时有一点点"弹出来"的
         * 生动感，又不至于晃。
         *
         * ⚠️ 之前用 `tween(200ms)`：匀速直线，机械感重，也不符合 Material 的
         * motion tokens。既然要"改动画"，就按官方这套来。
         */
        /*
         * ⚠️⚠️ **用 `Animatable` 而不是 `animateDpAsState`**（2026-12-19 加收起动画）。
         * ============================================================
         * 收起时要「**等动画走完**再关掉 Popup」—— `animateDpAsState` 只给你
         * 当前值，拿不到"结束了没有"。
         *
         * `Animatable.animateTo` 是 suspend 函数，结束后可以直接接着写
         * `onDismiss()` —— 天然就是「动画完了再关」。
         */
        val heightAnim = remember { Animatable(0.dp, Dp.VectorConverter) }
        LaunchedEffect(visible, closing) {
            if (closing) {
                /*
                 * 收起：先让高度回到 0，**动画结束**后再通知调用方移除 Popup。
                 * ⚠️ `animateTo` 返回时值恰好是目标 —— 这比 delay(固定毫秒) 可靠。
                 */
                heightAnim.animateTo(
                    targetValue = 0.dp,
                    animationSpec = spring(
                        dampingRatio = 1.0f,    /* 收起不弹，干脆利落 */
                        stiffness = 1400f,
                    ),
                )
                onDismiss()
            } else if (visible) {
                heightAnim.animateTo(
                    targetValue = targetHeight,
                    animationSpec = spring(
                        dampingRatio = 0.6f,
                        stiffness = 800f,
                    ),
                )
            }
        }
        val animatedHeight: Dp = heightAnim.value

        /*
         * ⚠️⚠️ **阴影/圆角交给 `Surface`（`shape` + `shadowElevation`），
         * 不要自己 `Modifier.shadow()` + 外层 `Box(clip)`**（2026-12-19）。
         * ============================================================
         * 之前同时写了 `Modifier.shadow(...)` 和 `Surface(shape = ..., )` ——
         * 两层阴影叠在一起，而且 `Modifier.shadow()` 挂在 `height` 动画的
         * modifier 链上，动画过程中经常**阴影/圆角不同步**（社区常见坑：
         * 动画时阴影和圆角消失）。
         *
         * `Surface` 的 `shadowElevation` 会跟着 `shape` 走，
         * 高度变化时它自己重算 —— 用官方这一套就够了。
         *
         * ⚠️ 高度剪辑也由 `Surface` 的 `shape` 负责（`Surface` 内部会 `clip`），
         * 不需要再包一层 `Box(clip(...))`。
         */
        Surface(
            modifier = modifier
                .width(LAYER_PANEL_WIDTH)
                .height(animatedHeight),
            /*
             * ⚠️ **左侧圆角处理**（2026-12-19 用户反馈）。
             * ============================================================
             * 面板贴在屏幕**左侧**（`offset x = 0`），所以**左上角**不该圆 ——
             * 抵着屏幕边却切个圆角，看着像缺了一块。→ `topStart = 0`
             *
             * **左下角**用户要「圆一点但程度小」：
             * 下面挨着属性面板/画布，留个小圆角（8dp）让边缘不那么硬，
             * 又不会被当成缺口。→ `bottomStart = 8.dp`
             *
             * 右侧两个角保持 16dp（正常面板的圆角）。
             * （RTL 下 start/end 会自动镜像，不用手动判断。）
             */
            shape = RoundedCornerShape(
                topStart = 0.dp,
                topEnd = 16.dp,
                bottomEnd = 16.dp,
                bottomStart = 8.dp,
            ),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shadowElevation = 12.dp,
        ) {
            LayerPanel(
                components = components,
                selectedId = selectedId,
                onSelect = onSelect,
                onToggleHidden = onToggleHidden,
                onReorder = onReorder,
                onAdd = onAdd,
                onDuplicate = onDuplicate,
                onDelete = onDelete,
            )
        }
    }
}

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
            /*
             * ⚠️ 图标按钮收到 40dp（默认 IconButton 是 48dp 的触摸区）——
             * 面板整体要"矮小"，48 的按钮撑一条 56dp 的操作条会显得头重脚轻。
             * 40 仍然大于 36dp 的可点击下限，配合行高 40 的比例正好。
             */
            IconButton(onClick = onAdd, modifier = Modifier.size(LAYER_ICON_BUTTON_SIZE)) {
                Icon(Icons.Default.Add, contentDescription = "添加组件")
            }
            IconButton(
                onClick = onDuplicate,
                enabled = selectedId != null,
                modifier = Modifier.size(LAYER_ICON_BUTTON_SIZE),
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "复制选中组件")
            }
            IconButton(
                onClick = onDelete,
                enabled = selectedId != null,
                modifier = Modifier.size(LAYER_ICON_BUTTON_SIZE),
            ) {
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
         * ⚠️ 高度**按行数算**（2026-12-19）。
         * ============================================================
         * 之前写死 360dp：3 个组件也占 360，底下空一大片。
         *
         * 但也不能改成 `heightIn` —— `DropdownMenu` 会对内容求 intrinsic 尺寸，
         * 而 `LazyColumn` 是 `SubcomposeLayout`、不支持，会直接崩
         * （这就是之前那个 `Asking for intrinsic measurements of SubcomposeLayout`）。
         *
         * 所以折中：**行数 × 步进**，算出一个确定值。少于 6 行时正好贴合，
         * 超过 6 行就固定 6 行高、内部滚动。
         *
         * ⚠️ 步进要含缝：`行高 + 缝`，否则最后一行下面会少一截。
         */
        /*
         * ⚠️ `height` 在 `padding` **之前**：`padding` 会在这个高度**内部**再收窄，
         * 所以 `List` 的实际可用高度 = `listHeight - 上下 padding`。
         * 要让 N 行完整显示，必须把 padding 算进去。
         */
        val rowStep = LAYER_ROW_HEIGHT + LAYER_ROW_GAP
        val rows = displayList.size.coerceAtLeast(1).coerceAtMost(LAYER_MAX_VISIBLE_ROWS)
        val boxHeight = rowStep * rows + LAYER_LIST_PADDING_VERTICAL * 2
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(boxHeight)
                .padding(horizontal = 6.dp, vertical = LAYER_LIST_PADDING_VERTICAL),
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
    /*
     * ⚠️ 选中态**改成 M3 Expressive 菜单的选中色**（2026-12-19）。
     * ============================================================
     * 用户看完了新的 SukiSU 风格菜单后说：
     * > "选中的颜色我觉得挺好的"
     *
     * 那个选中色是 `secondaryContainer`（柔和的一整条），
     * 不是 `primary`（实心高亮、太跳）。
     * 图层原来用的是 `primary` —— 现在跟菜单统一成 `secondaryContainer`。
     *
     * ⚠️ 前景色对应换成 `onSecondaryContainer`：
     * 配错的话对比度会不够（浅色主题上深底浅字会变成浅底浅字）。
     */
    val bg = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        dragging -> MaterialTheme.colorScheme.surfaceBright
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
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
        /*
         * 眼睛按钮同样收到 40dp：行高已经是 40，48 的默认触摸区会把行撑高。
         */
        IconButton(
            onClick = onToggleHidden,
            modifier = Modifier.size(LAYER_ICON_BUTTON_SIZE),
        ) {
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

/**
 * 图层行高。
 *
 * ⚠️ 从 56dp 收到 **40dp**（2026-12-19）。
 * 原来那个 56 是照 `SettingItem`（带副标题）抄的，但图层行**只有一行字**
 * （眼睛 + 名字），没有副标题 —— 同样的高度放在这里显得空。
 */
private val LAYER_ROW_HEIGHT = 40.dp

/** 行与行之间留的缝 —— 让拖动排序时每一行是独立的一块（行矮了，缝跟着收） */
private val LAYER_ROW_GAP = 3.dp

/**
 * 面板宽度。
 *
 * ⚠️ 从 240 提到 280：列表显示的是 `displayName()` 的完整名字
 * （`按键 · LMB`、`图片 · combat.png`），240 太窄会频繁截断。
 *
 * ⚠️ 固定宽度也是 `DropdownMenu` 求 intrinsic 时的快速返回值。
 */
internal val LAYER_PANEL_WIDTH = 220.dp

/**
 * 列表区**最多**能显示几行（超出就滚动）。
 *
 * ⚠️ 列表高度不再写死 360dp —— 3 个组件也占 360 会空出一大片。
 * 现在按「行数 × (行高 + 缝)」算，最多 6 行。
 */
private const val LAYER_MAX_VISIBLE_ROWS = 6

/**
 * 顶部操作条高度（3 个 IconButton + 上下 padding）。
 *
 * ⚠️ 动画里算「面板总高」要用到它 —— 与 `LayerPanel` 里那行的实际值保持一致。
 */

/**
 * 图标按钮尺寸。
 *
 * ⚠️ 默认 `IconButton` 的最小触摸区是 48dp，会把 40dp 的行撑高。
 * 收到 40 才能与行高对齐（仍然大于 36dp 的可点击下限）。
 */
private val LAYER_ICON_BUTTON_SIZE = 40.dp
/**
 * 图层按钮的高度（面板从它**下方**展开时要用作 `offset`）。
 *
 * ⚠️ **必须与 `CustomLayoutEditorScreen` 里那个长条按钮的总高度一致** ——
 * 不一致的话展开时会中间空一截（用户反馈："button 矮了一点"）。
 *
 * 2026-12-19 第二次调整：按钮改成"内容 + 上下 10dp padding"的自然高度
 * （≈ 40dp），**不再写死 48dp**（用户："其实按钮上下撑满更丑"）。
 *
 * 这里按 `图标(18) 与 labelLarge 行高(≈20) 取大 + 20 padding` 估出 40——
 * 若以后改了按钮的 padding 或字号，**这个值要跟着改**（否则又空一截）。
 */
internal val LAYER_ANCHOR_HEIGHT = 40.dp

/**
 * 图层按钮的**左侧留白** = 面板的 `offset.x`。
 *
 * ⚠️ 两处必须用同一个值（`CustomLayoutEditorScreen` 的按钮 `.padding(start = ...)`
 * 与这里的 `Popup.offset.x`）—— 不一致就会出现"面板与按钮错开"的 bug。
 */
internal val LAYER_BUTTON_START_PADDING = 8.dp


private val LAYER_TOOLBAR_HEIGHT = LAYER_ICON_BUTTON_SIZE + 8.dp   /* 按钮 40 + 上下各 4 的 padding */

/** 操作条与列表之间的分隔线高度 */
private val LAYER_DIVIDER_HEIGHT = 1.dp

/** 列表区上下 padding（`LAYER_LIST_PADDING_VERTICAL` 与 Box 的 vertical 对应） */
private val LAYER_LIST_PADDING_VERTICAL = 6.dp

