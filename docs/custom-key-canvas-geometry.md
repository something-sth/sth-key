# 自定义 Key 编辑器画布：坐标系与尺寸

> 记录 2026-12-12 这一轮排查（"组件被压缩"、"画布渲染不完整"、"缩放崩溃"）
> 的全部发现，避免以后重复踩坑。

---

## 1. 坐标系原点固定是 (0, 0)

这是所有几何问题的**共同前提**：

| 东西 | 怎么算 | 结论 |
|---|---|---|
| 组件摆放 | `CustomKeyGrid` 里 `.offset(component.x * scale, component.y * scale)` | 绝对基础坐标 |
| 窗口边框绘制 | `drawCanvasFrame` 里 `bounds.offsetX * pxPerBase` | 绝对基础坐标 |
| 定位区（网格刻度） | 从 `(0,0)` 开始画 | 绝对 |

**没有"容器原点平移"这一步** —— 容器越大，能从原点看到的区域越多。

---

## 2. 三个历史 bug 与它们的关系

### 2.1 组件被"压缩"（右侧往左挤、下方往上挤）

**现象**：组件在 (0,0)、100×100，手机缩放到 **100%** 就开始压缩，平板要 **137%**，
而且**先压缩下面、再压缩右边**。

**关键推论**：组件在原点、尺寸 100，根本不可能超出画布 ⇒
**不是内容超界，是画布自己被压小了**。

**真正的根因：`Modifier.size()` 只是"请求"，不是"保证"。**

```
BoxWithConstraints            ← 尺寸 = 预览区（屏幕上能看到的那一块）
  └─ Box(Modifier.size(画布尺寸))
       └─ 组件
```

`Modifier.size()` 向父级**请求**尺寸，但父级给的最大约束更小时，
子项会被**压到父级上限**。画布一放大就超过预览区，于是被压扁 ——
先到上限的是高度，所以"先压缩下面"。

**修法**：给画布 Box 加 `wrapContentSize(unbounded = true)`：

```kotlin
Box(
    modifier = Modifier
        .wrapContentSize(unbounded = true)   // ⚠️ 必须在 .size() 之前
        .graphicsLayer { … }
        .size(画布尺寸)
)
```

⚠️ **顺序不能反**：`wrapContentSize` 要在 `.size()` **之前**（外层），
它才能把"无限约束"传给里面的 `size()`。

⚠️ 超出预览区的部分由外层的 `clipToBounds()` 裁掉 —— 那是**想要的**：
画布平移出视野时就该看不见。

### 2.2 画布渲染不完整（编辑栏在左/右时）

**现象**：修了 2.1 之后新出现 —— 编辑栏放在左/右时画布不完整。

**根因**：改成只用 `bounds.width` 之后，容器**不再从原点开始**覆盖。
而组件用的是绝对坐标、边框绘制也是绝对坐标 ——
内容左上角不在原点时，原点附近的区域就没了。

**修法**：同样是「定位区 ∪ 内容包围盒」，**两边都要覆盖**。

### 2.3 缩放崩溃

```
IllegalArgumentException: Can't represent a width of 32767 and height of 32767 in Constraints
```

**根因**：Compose 的 `Constraints` 用 `Short` 存尺寸，上限 **32767**。
而 `scaleDp = fitScale × zoom`，两者**各自**被夹到 `MAX_ZOOM = 6f`，
**乘积最大 36 倍** —— 内容包围盒一大就必然突破。

⚠️ 注意：`MAX_ZOOM` 夹的是两个因子**各自**，不是乘积。

**修法**：尺寸算出后**夹住**（两处都要夹）。

---

## 3. 正确写法

```kotlin
// 容器尺寸：定位区 ∪ 包围盒
.size(
    safeDp(canvasExtentX(bounds, canvasWidth) * scaleDp).dp,
    safeDp(canvasExtentY(bounds, canvasHeight) * scaleDp).dp,
)

// ⚠️ baseWidth/baseHeight 必须与上面完全一致
baseWidth = canvasExtentX(bounds, canvasWidth),
baseHeight = canvasExtentY(bounds, canvasHeight),
```

```kotlin
private fun canvasExtentX(bounds: CustomLayout.Bounds, baseCanvas: Float): Float =
    maxOf(baseCanvas, bounds.offsetX + bounds.width, 0f)

private fun canvasExtentY(bounds: CustomLayout.Bounds, baseCanvas: Float): Float =
    maxOf(baseCanvas, bounds.offsetY + bounds.height, 0f)
```

### 为什么是 `maxOf(baseCanvas, offset + size)`

| 只用 `baseCanvas` | 只用 `bounds` |
|---|---|
| 组件超出定位区 → 被挤压 | 内容不在原点 → 画布不完整 |
| **✅ 定位区始终完整** | **✅ 超出部分的组件不被挤** |

两边都要：`maxOf(定位区, 内容右边界)`。

### ⚠️⚠️ 关于负坐标（2026-12-19 修正：**必须**扩大容器）

**旧结论是错的**——曾经写着"负坐标不扩大容器"，
结果用户碰到一个稳定复现的 bug：

> "把组件的宽拉到 600 以上，画布里怎么拖都始终是 600，
>   但蓝色定位框却能正常渲染实际边缘，实际悬浮窗也没问题"

**根因**（用 `phigros上隐.sthkey` 算出来的）：
那个宽 882 的组件是 `x = -550`、`width = 882`。

- `bounds`：`left = -550`、`right = 332`、`width = 882`
- 旧 `canvasExtentX = maxOf(600, offsetX + width) = maxOf(600, 332) = 600`
  → 容器只有 `0..600`
- 组件 `.size(882 × scale)` 被父容器 `600 × scale` 约束夹住 → **看着只有 600 宽**
- 而蓝框是 `drawBehind` 的 `drawRect`（`DrawScope` 不裁剪），
  画在 `-550` 也能画出去 → **"多余部分蓝框能识别、组件渲染不出来"**

**修法**：容器覆盖 `min(0, offsetX) .. max(600, offsetX + width)`，
内容层整体右移 `-left`：

```kotlin
private fun canvasLeftX(bounds) = minOf(0f, bounds.offsetX)   // 负坐标要往左扩
private fun canvasExtentX(bounds, baseCanvas) =
    maxOf(baseCanvas, bounds.offsetX + bounds.width) - canvasLeftX(bounds)
```

对这个配置：`canvasLeft = -550`、`extentX = max(600,332) − (−550) = **1150**`，
容器 `-550..600`；内容右移 550 → 组件画在 `0..882`，父约束 1150 不夹 → **完整 882**。

⚠️ `left = 0` 时一切不变（正常配置行为相同）。

### ⚠️ 居中 / 取景也要用「容器尺寸」（同一轮修）

修完负坐标后，"每次进入画布自动定位很偏（偏左/偏右/偏上）"：
**`centerShift` 用 `bounds.width`，而容器是 `canvasExtentX`** ——
两者只在 `canvasLeft == 0` 时相等。现在统一用容器：

```kotlin
val containerLeftDp = canvasLeftX(bounds) * scaleDp
val containerWidthDp = canvasExtentX(bounds, canvasWidth) * scaleDp
val freeWidthDp = maxWidth.value - containerWidthDp
val centerShiftXDp = maxOf(freeWidthDp / 2f, 0f)
val offsetXDp = centerShiftXDp - containerLeftDp + panX
```

⚠️ `graphicsLayer` 里**不要再减一次 `canvasLeft`** —— 上面已经扣过了，否则双倍偏移。

验证（该配置 + 预览区 500×600、zoom=0.5）：
容器视觉 `87..413`（左右留白各 87）、`215..385`（上下各 215）—— 居中。

### ⚠️ 侧栏模式下画布只占上半部分（同一轮修）

用户实测：操作栏放左/右、默认 50% 缩放时画布**只占上半部分**，下半是空白。

**根因**：`Row` 里 `CanvasPreview` 只给了 `.weight(1f)`（**宽度**权重），
**没给 `.fillMaxHeight()`** —— `Row` 子项默认高度是「内容高度」，
于是预览区高度由内容决定，缩放小时就不满。

**修**：侧栏分支两处 `CanvasPreview` 都加 `.fillMaxHeight()`。

### 网格已删除（2026-12-19）

`drawCanvasFrame` 里的网格（`0x1A3380FF`）删掉了，只留**窗口范围框**（`bounds` 轮廓）。
用户原话："一个无限大的画布里有个 600×600 的网格，还啥都没用，不是很奇怪吗"。

---

## 4. 尺寸夹取（防崩溃）

```kotlin
private fun safeDp(value: Float): Float {
    if (!value.isFinite()) return 0f
    return value.coerceIn(0f, COMPOSE_MAX_CANVAS_DP)
}
private const val COMPOSE_MAX_CANVAS_DP = 8_000f
```

⚠️ **取 8000 而不是 32767**：那个上限是**像素**，`size()` 收的是 **dp**。
高密度屏（density 3+）下 `10000dp × 3 = 30000px` 已逼近上限。

⚠️ 同时挡 `NaN` / `Infinity`：`size(NaN.dp)` 一样会崩。

⚠️ **两处都要夹**：
- `CustomKeyGrid` 内部（`clampedCanvasSide`）
- `CustomLayoutEditorScreen` 的画布容器（`safeDp`）

只夹一处会漏 —— 最初只夹了组件层，崩溃照旧。

---

## 5. 仍未解决的问题

### 压缩感（已解决）

**根因**是 `Modifier.size()` 被父级最大约束夹住（见 §2.1），
不是倍率上限、也不是组件内部尺寸漏乘 scale。

⚠️ 反过来：`fitScale` 和 `zoom` 各自上限 6、**乘积 36 倍**这个隐患仍在。
一旦画布尺寸 × 36 超过 `COMPOSE_MAX_CANVAS_DP`（8000dp）就会被 `safeDp` 夹住，
那时内容会被裁 —— 与"压缩"表现相似但成因不同。
真要根治，可以把 `MAX_ZOOM` 从 6 降到 4，正常内容下永不触顶。

---

## 6. 缩放与平移的手感（2026-12-12 重写）

### 6.1 组件"往右下角跑"

**现象**：平板放大到 **300%+** 时，组件开始朝右下角跑（坐标没动，只是渲染位置）。

**根因**——居中公式在内容超出预览区后**变成负数**：

```kotlin
// ❌ 旧写法
val offsetX = (previewWidth - contentWidth * scale) / 2f - contentLeft + panX
```

`previewWidth` 固定。内容一旦比预览区宽，`(previewWidth - 内容宽) / 2` 是**负数**，
且随缩放**线性变大** → 整块画布被越推越往左，视觉上组件往右跑。

触发点正好是"内容刚好塞满预览区"那一刻，与用户实测对得上。

**修法**——负数截成 0：

```kotlin
val free = previewWidth - contentWidth * scale
val centerShift = maxOf(free / 2f, 0f)   // ← 放不下就不居中
val offsetX = centerShift - contentLeft + panX
```

放得下 → 居中；放不下 → 画布左上角钉在原点，靠 `pan` 看别处。

### 6.2 手感不像画画软件

**两个问题**：

| 问题 | 后果 |
|---|---|
| `pan.x * PAN_SENSITIVITY`（0.5） | 手指走 100px、画布只走 50px → **拖起来发黏** |
| `panX * ratio` | 只是等比缩放平移量，**不是以手指为锚点** → 捏合时内容"滑走" |

**画画软件的规则**：
1. **平移 1:1 跟手**（手指动多少，画布动多少）；
2. **缩放时手指下面那个点不动**。

锚点缩放的推导：设平移 `t`、缩放 `s`，屏上点 `p` 对应内容坐标 `(p - t) / s`。
要求缩放后同一内容坐标仍落在 `p`：
```
(p - t') / s' = (p - t) / s
⇒ t' = p - (p - t) * (s'/s) = p - (p - t) * ratio
```

**正确写法**：

```kotlin
val density = localDensity.density
val panDpX = pan.x / density        // ⚠️ pan 是像素，panX 是 dp
val panDpY = pan.y / density

val pivotX = centroid.x / density - previewSize.width / 2f
val pivotY = centroid.y / density - previewSize.height / 2f

panX = pivotX - (pivotX - panX) * ratio + panDpX
panY = pivotY - (pivotY - panY) * ratio + panDpY
zoom = next
```

⚠️ **`pan` 是屏幕像素，`panX/panY` 是 dp** —— 漏了除密度，
在 3x 屏上就是"手指走 3 倍距离画布才动 1 倍"，而且各设备表现还不一样。

⚠️ `pointerInput` 的 lambda **拿不到** `BoxWithConstraints` 的 `maxWidth/maxHeight`
（那在作用域内），所以预览区尺寸要用 `Modifier.onSizeChanged` 记进状态（`previewSize`）。


---

## 6. 相关的其他修复（同一轮）

### 软键盘不抬页

**根因**：`ScreenScaffold` 的 `contentWindowInsets` 只留了横向：

```kotlin
// ❌ 排除了包括 IME 在内的所有底部 inset
WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
```

**修法**：

```kotlin
WindowInsets.systemBars
    .only(WindowInsetsSides.Horizontal)
    .union(WindowInsets.ime)
```

⚠️ 顶部仍**不给**：外层 `MainActivity` 的 Scaffold 已经让过状态栏，
再让一次就是"顶部一大块空气"。

⚠️ `ColorPickerDialog` 之类的 `AlertDialog` **不受影响** ——
它们有独立 Window，系统自动 adjustResize，不经过这里。

### 编辑栏（IME）与 LazyColumn

不要用 `Modifier.imePadding()` 或往 `contentPadding.bottom` 加 IME 高度：
- `imePadding()` 会把整块 `LazyColumn` 压矮，滚动手感会跳；
- `contentPadding` 只是尾部空白，**内容不会自动滚到可见区**。

正确做法是让 `Scaffold` 的 `contentWindowInsets` 包含 IME ——
这样 `innerPadding` 自带键盘高度，列表可视区自然缩小。
