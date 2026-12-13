# 自定义 Key 图层管理（已实现）

> 2026-12-13 实现完成。本文记录最终方案、踩过的坑、以及为什么用第三方库。

---

## 1. 功能

| 项 | 说明 |
|---|---|
| 入口 | 编辑器顶栏的**图层图标**，点击在按钮下方展开面板 |
| 列表 | 每个组件一行，**只显示名称**（不做预览图） |
| 选择 | 单击行 → 选中（`primary` 主题色 + 半粗体） |
| 隐藏 | 行左侧**眼睛**图标；隐藏后画布/悬浮窗都不显示、不计入窗口尺寸 |
| 排序 | **长按整行拖动**（`sh.calvin.reorderable`） |
| 操作 | 顶部：添加 / 复制 / 删除 |
| 恢复默认布局 | **不在面板里**，改由配置编辑页的「重置参数」统一处理 |

---

## 2. ⚠️ 图层方向的约定（最容易搞错）

| 层 | 方向 |
|---|---|
| **配置字段** | **靠后 = 图层高**（数组末尾最后画，`CustomKeyGrid` 顺序 `forEach`） |
| **面板显示** | **上面 = 图层高**（`components.asReversed()`） |
| **新建组件** | 追加到字段**末尾** → 显示在面板**最上**、图层最高 |

⚠️ **反转只发生在面板这一处**：
- 显示时 `asReversed()` 翻一次
- 提交重排时再 `asReversed()` 翻回去

渲染层 `CustomKeyGrid` **顺序遍历、不反转**。

---

## 3. 数据结构

`CustomComponent` 接口新增：

```kotlin
/**
 * 是否隐藏。隐藏 = 不渲染、不计入窗口尺寸，但数据完整保留。
 */
val hidden: Boolean
```

4 个实现（Key / Text / Joystick / Media）都是 `override val hidden: Boolean = false`。

### 持久化

```json
{ "id": "conv_w_0", "type": "key", "hidden": true, ... }
```

- 编码：**只在 `hidden == true` 时写**
- 解码：`optBoolean("hidden", false)`
- **不需要迁移**：缺省即 `false`，老配置读进来全是可见的

### 隐藏要影响的地方

| 位置 | 处理 |
|---|---|
| `CustomKeyGrid` 渲染 | 跳过（`if (component.hidden) return@forEach`） |
| `CustomLayout.bounds()` | 排除（否则窗口留空白） |
| `MainViewModel.mediaIdsOf()` | ⚠️ **不排除**：隐藏的媒体仍占资源，排除会导致垃圾回收删文件 |

---

## 4. ⚠️ 拖拽排序用第三方库，不要手写

依赖：`sh.calvin.reorderable:reorderable:3.1.0`（Apache-2.0）

```kotlin
val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
    val moved = displayList.moved(from.index, to.index)
    onReorder(moved.asReversed().map { it.id })
}

LazyColumn(state = lazyListState) {
    items(displayList, key = { it.id }) { component ->
        ReorderableItem(reorderableState, key = component.id) { isDragging ->
            LayerRow(
                modifier = Modifier
                    .longPressDraggableHandle()
                    .clickable { onSelect(component.id) },
                ...
            )
        }
    }
}
```

### ⚠️ 库的 FAQ：`onMove` 必须同步更新列表

> `onMove` expects the list to be **updated before it returns**.
> If the list is updated after `onMove` returns, the dragging item will **flicker**.

所以 `onMove` 里**直接提交**，不能 `launch`。

### ⚠️ `ReorderableItem` 的 key 必须与外层 `items` 的 key 一致

不一致就会"拖 A 动 B"。

---

## 5. ⚠️ `LazyColumn` 在 `DropdownMenu` 里的 intrinsic 陷阱

面板装在 `DropdownMenu` 里，它会向内容**求 intrinsic 尺寸**来决定自己的宽度。
而 `LazyColumn` 是 `SubcomposeLayout`，**不支持 intrinsic 测量**，直接崩：

```
IllegalStateException: Asking for intrinsic measurements of SubcomposeLayout
layouts is not supported. This includes components that are built on top of
SubcomposeLayout, such as lazy lists, BoxWithConstraints, TabRow, etc.
```

### 修法：给**确定性**尺寸，不用 `heightIn`

```kotlin
// ❌ heightIn(max = 360.dp) —— intrinsic 仍可能往下递归
// ✅ height(360.dp) —— 求 intrinsic 时立即返回
Box(Modifier.height(LAYER_LIST_HEIGHT)) {
    LazyColumn(Modifier.fillMaxSize()) { ... }
}
```

宽度同理：`Modifier.width(280.dp)`。

---

## 6. 手写拖拽的 6 个 bug（为什么放弃）

改库前自己实现，连出 6 个：

| # | 现象 | 原因 |
|---|---|---|
| 1 | 完全拖不动 | `dragOffset` 先清零再用来算目标位置，`to` 恒等于 `from` |
| 2 | 拖不到最上面 | 目标行在可视区外，没有边缘自动滚动 |
| 3 | 拖到边缘回弹 | 外层 `verticalScroll` 抢走手势 → `onDragCancel` |
| 4 | 长按后闪一下脱手 | `.clickable` 在 `.layerDrag` **之后**（外层），先消费了事件 |
| 5 | 自己取消自己的手势 | `pointerInput` 的 key 含 `index`，重组时被重建 |
| 6 | 拖 A 动 B / 第二个回原位 | 用 `index` 认行，而让位/滚动后视觉位置与索引错位 |

还额外踩了日志陷阱：**先 `dragOffset = 0f` 再打日志**，导致日志里 `offset` 恒为 0，
误判成"一次 onDrag 都没发生"，白查一轮。

### 对比

| | 手写 | 库 |
|---|---|---|
| 代码 | ~200 行 | **~15 行** |
| Bug | 6 个 | **0** |
| 让位动画 | 手搓 `translationY` | `Modifier.animateItem` |
| 边缘滚动 | 手算 `dispatchRawDelta` | 内置（速度按距边缘远近） |

用户原话："早这样就好了，动画流畅，无任何 bug。"

---

## 7. 相关文件

| 内容 | 文件 |
|---|---|
| 面板 UI + 拖拽 | `ui/feature/custom/LayerPanel.kt` |
| 面板接线 | `ui/feature/custom/CustomLayoutEditorScreen.kt`（搜 `LayerPanel(`） |
| `hidden` 字段 | `domain/custom/CustomComponents.kt` |
| 编解码 | `data/config/CustomLayoutCodec.kt`（搜 `hidden`） |
| 渲染跳过 + 顺序 | `ui/overlay/CustomKeyGrid.kt`（搜 `component.hidden`） |
| 窗口尺寸排除 | `domain/custom/CustomLayout.kt`（`bounds()`） |
| 重置含布局 | `domain/config/KeyStrokesConfig.kt`（`resetParamsToDefault`，搜 `custom = preset.custom`） |
