# 文字描边 + gamepad 样式清理（2026-12-12）

> 目标：① 新增「文字描边」（与「键帽描边」并列，UI 上挨着放）；② 删除历史遗留的 gamepad1，
> 把 `gamepad2` 的 id 统一成 `gamepad`（带老配置迁移）。

---

## 1. 用户给定的三条硬要求

1. **UI 文案**把现在的「描边」改成「**键帽描边**」；**底层字段/JSON 键一个字都不改**
   （`outline` / `outlineUp` / `outlineDown` / `ComponentStyle.outline*` 保持原样）。
2. 文字描边与键帽描边在界面上**并列**，紧挨着放（不另开卡片、不另起分区）。
3. **文字描边的默认颜色 = 键帽色**（不是文字色）—— 与「键帽描边默认用文字色」互补，
   这样才能和键帽拉开对比。alpha（不透明度）与其它项一样单独存百分比、分按下/未按下。

---

## 2. 为什么只有两条渲染路径

| 配置类型 | 渲染入口 | 实际画文字的函数 | 文字描边 |
|---|---|---|---|
| 键盘 `keystrokes` | `KeyGrid` → `OverlayKey` → `KeyLabelText` | `KeyLabelText` | 要做 |
| 手柄 `gamepad`（原 gamepad2） | `Gamepad2Content` → `OverlayKeySlot` → `OverlayKey` | 同上 | **同一处自动生效** |
| 触屏 `touching` | `TouchContent` → `OverlayKeySlot` → `OverlayKey` | 同上 | **同一处自动生效** |
| 自定义 Key `custom_key` | `CustomKeyGrid` → `ComponentText` | `ComponentText` | 要做 |
| ~~gamepad1~~ | `Gamepad1Content` → `PadButton` | 硬编码 `PadColors` | **删除**（本次清理） |

所以只需改 **`KeyLabelText`** 与 **`ComponentText`** 两处文字绘制。

### 两条子路径

每个函数内部都再分两条：

1. **位图字体** → 走 `BitmapFontText`。给它加 `outlineWidthPx/outlineColor`，
   用**实心剪影**（`asSolidMask`）在圆周 8 方向偏移绘制（复用现有 `drawShadow` 的套路）。
2. **矢量字体** → 走 Compose `Text`。`TextStyle` **没有描边**，用「同文叠画」：
   在已有文字下叠 8 份 `graphicsLayer` 偏移的同文字、`color = 描边色`，再画正文。
   单行、多行（CPS 双行）都成立，不改原生 Canvas。

⚠️ 抠洞层（`DstOut`，阴影用的剪影）**不能**带描边，否则阴影会被描边"撑大"。

---

## 3. 字段（全部新增，默认关闭 → 老配置零变化）

### Key 样式（`KeyStrokesConfig.kt`）

```kotlin
data class TextOutline(val enabled: Boolean = false, val width: Float = 1f) {
    companion object { const val WIDTH_MIN = 0.5f; const val WIDTH_MAX = 5f }
}
```

- `ColorSet.textOutlineUp / textOutlineDown`，**默认 = `keyUp` / `keyDown`（键帽色）**
- `Opacity.textOutlineUp / textOutlineDown = 100`
- `KeyStrokesConfig.textOutline: TextOutline = TextOutline()`

### 自定义 Key（`ComponentStyle`）

`textOutlineEnabled / textOutlineWidth / textOutlineUp / textOutlineDown /
textOutlineOpacityUp / textOutlineOpacityDown`，默认同样**取键帽色**。

### JSON 键

| 位置 | 键 |
|---|---|
| 开关与粗细 | `"textOutline": {"enabled":…, "width":…}` |
| 颜色 | `colors.textOutlineUp / textOutlineDown` |
| 不透明度 | `opacity.textOutlineUp / textOutlineDown` |
| 自定义组件 | `textOutlineEnabled / textOutlineWidth / textOutlineUp / textOutlineDown / textOutlineOpacityUp / textOutlineOpacityDown` |

---

## 4. gamepad 迁移

- 删除：`Gamepad1Content.kt`、`GamepadLayout.kt`（只剩 gamepad1 用）、`GamepadHeights`
- `StyleId.GAMEPAD2 = "gamepad2"` → **`StyleId.GAMEPAD = "gamepad"`**
- 函数改名：`gamepad2KeyMappings()` → `gamepadKeyMappings()`
- **迁移**：`JsonConfigCodec.decode` 里把 `"gamepad2"` 映射成 `"gamepad"`
  （`OverlayStyleRegistry.migrateStyleId(id)`，未知值仍回落默认样式）
- 所有 `StyleId.GAMEPAD2` 引用改成 `StyleId.GAMEPAD`（主代码 + 测试）

⚠️ `GamepadLayout` 里的摇杆比例常量（`StickGeometry` 引用）要挪走/内联；
`Joystick.kt` 里的 `GamepadLayout.STICK_*` 是**摇杆比例来源**，必须保留数据。

---

## 5. UI

### 键盘 / 手柄 / 触屏（`ConfigEditorScreen.kt`）

「外观」区，键帽描边之后紧接文字描边：

```
键帽描边      [开关]
键帽描边宽度  [0.5..5 dp]
文字描边      [开关]      ← 新增
文字描边宽度  [0.5..5 dp]  ← 新增
文字阴影      [开关]
```

「颜色」区顺序：键帽 → 文字 → **键帽描边** → **文字描边** → 文字阴影
「不透明度」区顺序同上。

### 自定义 Key（`ComponentProperties.kt`）

`1234` 那段「外观」：键帽描边 → 文字描边（并排），颜色/不透明度段各拆两组。

---

## 6. 实施顺序

1. 数据 + 编解码 + 单测
2. 位图字体描边（`BitmapFontText`）
3. 矢量描边（`KeyLabelText` / `ComponentText`）
4. gamepad1 删除 + gamepad2 → gamepad 迁移
5. UI 改名 + 新控件 + 文档

---

## 7. 验收

- 老配置：视觉零变化（新开关默认关）
- 开启文字描边：键盘/手柄/触屏/自定义 Key 四种类型都生效
- 位图字体与矢量字体都生效
- 关闭时不额外绘制（性能）
- `gamepad2` 老配置打开后仍是手柄样式，且重新保存后写 `"gamepad"`

---

## 8. 实施记录（2026-12-12，已完成）

### 8.1 数据层

| 文件 | 改动 |
|---|---|
| `domain/config/KeyStrokesConfig.kt` | 新增 `TextOutline(enabled, width)`；`ColorSet.textOutlineUp/Down`（**默认 = keyUp/keyDown**）；`Opacity.textOutlineUp/Down = 100`；`KeyStrokesConfig.textOutline`；`KeyOutline` 的注释改为「键帽描边」（**字段名不变**） |
| `domain/custom/CustomComponents.kt` | `ComponentStyle` 新增 6 个 `textOutline*` 字段，颜色默认取 `fillUp/fillDown`（键帽色） |
| `domain/style/KeyStyleResolver.kt` | `textOutlineColor(config, pressed)` / `textOutlineWidth(config)` |
| `domain/custom/CustomLayout.kt` | `textOutlineColor(style, pressed)` / `textOutlineWidth(style)`；新增常量 `TEXT_OUTLINE_WIDTH_MIN=0.5 / MAX=12` |
| `domain/custom/KeyToCustomConverter.kt` | 转换时透传 6 个字段（否则"转成自定义 Key 后描边丢了"） |

### 8.2 编解码

- `AppearanceCodec`：`colors()` 读 `textOutlineUp/Down`（缺失时**跟随键帽色**）；
  `opacity()` 读 `textOutlineUp/Down`；新增 `textOutline()` 解析 `{enabled,width}`
- `JsonConfigCodec`：写/读 `textOutline`、`colors.textOutline*`、`opacity.textOutline*`；
  `STYLE_SPECIFIC_KEYS` 登记 `"textOutline" to KEY_GRID_STYLES`
- `CustomLayoutCodec`：写/读 6 个 `textOutline*`，默认颜色取 `fillUp/fillDown`
- `ConfigJsonComments`：注释改成"键帽描边 / 文字描边"两行

### 8.3 渲染

| 路径 | 做法 |
|---|---|
| **矢量字体**（`OutlinedNativeText`） | **原生矢量描边**：`StaticLayout` 排版 + `Paint.Style.STROKE` 画描边、`Style.FILL` 画填充 |
| **位图字体**（`BitmapFontText.drawOutline`） | 实心剪影 **逐圈 1px × 8 方向** 偏移（`bitmapOutlineOffsets`）；画在最底层（描边 → 阴影 → 正文）；抠洞层不画 |

⚠️ 阴影层与抠洞层（`DstOut`）**不画描边**：阴影层画了会变实，抠洞层画了会把描边一起擦掉。

---

## 9. 描边实现重写（2026-12-12 晚，用户反馈后）

### 9.1 问题

第一版矢量描边是「**同文叠画**」：把同一段文字在圆周 8 个方向各偏移 `width` 像素再画一遍。
用户实测：

> 描边宽度一拉大，你叠的文字就会分离出来，看着很割裂

**根因是原理性的，不是参数没调好**：

1. 8 份**实心**文字的外接轮廓，在笔画密集处填成一坨、稀疏处留断口；
2. 偏移量 = 宽度，宽度一大相邻副本之间就出现肉眼可见的缝隙；
3. 没有径向过渡，边缘永远是 8 段锯齿。

### 9.2 参考实现（朋友的开源只读悬浮窗）

`StrokeTextView.onDraw()`：

```java
Paint strokePaint = new Paint(base);
strokePaint.setStyle(Paint.Style.STROKE);   // ← 关键
strokePaint.setStrokeWidth(strokeWidth);
...
canvas.drawText(text, start, end, x, baseline, strokePaint);  // 先描边
canvas.drawText(text, start, end, x, baseline, fillPaint);    // 再填充
```

**要点**：`Style.STROKE` 让系统沿字形**轮廓线**按笔画宽度连续铺开，再由 Skia 一次光栅化 ——
连续、无缝、宽度任意大都不割裂。

### 9.3 我们的移植（方案 B：全走 `StaticLayout`）

| 项 | 决定 | 理由 |
|---|---|---|
| 排版 | `StaticLayout` | 换行 / 行高 / 对齐由它负责；CPS 双行也兼容 |
| 字体 | `TypefaceResolver.of(fontId)` | Compose 的 `FontFamily` 给不了原生绘制；与 `composeFontFamily` 读**同一份** `FontRegistry`，并缓存（`createFromFile` 每次几十毫秒） |
| 描边宽度 | 内部传 `width × 2` | `setStrokeWidth` 是**笔画总宽**，向外只扩一半；用户滑块的含义是"向外多粗" |
| 测量 | 仍由 Compose 负责（透明 `Text` 占位） | 保证"量的位置"与"画的位置"是同一个 |
| 关闭描边 | 走原 Compose `Text` | 零额外开销，不引入原生绘制 |
| 位图字体 | 逐圈 1px × 8 方向 | 位图没有矢量轮廓，用不了 `STROKE`；逐圈把内圈的空隙填满，任意宽度都连续 |

### 9.4 改动文件

| 文件 | 改动 |
|---|---|
| `ui/overlay/OutlinedNativeText.kt`（新） | `OutlinedNativeText` 组件 + `bitmapOutlineOffsets` 纯函数 |
| `ui/overlay/TypefaceResolver.kt`（新） | 字体 id → `android.graphics.Typeface`，带文件时间戳缓存 |
| `ui/overlay/KeyGrid.kt` | `OutlinedVectorText` 改为委托 `OutlinedNativeText`；删掉 8 方向常量 |
| `ui/overlay/CustomKeyGrid.kt` | `OutlinedComponentLine` 同样委托；删掉重复的方向常量 |
| `ui/overlay/BitmapFontText.kt` | `drawOutline` 改用 `bitmapOutlineOffsets` |

### 9.5 测试

`TextOutlineGeometryTest`（5 条）钉住位图偏移的几何：0 宽度不产生偏移、每圈 8 点、
相邻圈半径差 1px、对角点 45°、超大宽度被夹到 24 圈上限。


### 8.4 gamepad 清理与迁移

- **删除**：`Gamepad1Content.kt`、`GamepadLayout.kt`（含 `GamepadHeights`）
- **搬迁**：`Modifier.baseOffset` → `GamepadContent.kt`（3 个调用方仍在用）；
  摇杆比例标定值 → `JoystickSpec`（`CALIBRATION_*` 常量）
- **重命名**：`Gamepad2Content` → `GamepadContent`；`StyleId.GAMEPAD2` → `StyleId.GAMEPAD = "gamepad"`；
  `gamepad2KeyMappings` → `gamepadKeyMappings`
- **迁移**：`OverlayStyleRegistry.migrateStyleId()` 把老值 `"gamepad2"` 翻译成 `"gamepad"`，
  `resolveOrDefault()` 先迁移再查表 → 老配置仍是手柄样式
- `StyleId.LEGACY_GAMEPAD2 = "gamepad2"` **只用于读取**，不许再往外写

### 8.5 UI（用户要求：两者并列、紧挨着）

顺序统一为 **键帽描边 → 文字描边 → 文字阴影**，三处（外观 / 颜色 / 不透明度）一致：

- `ConfigEditorScreen`：键盘 / 手柄 / 触屏共用这一份
  - 外观：「键帽描边」+「键帽描边宽度」→「文字描边」+「文字描边宽度」
  - 颜色：`键帽描边（未按下/按下）` → `文字描边（未按下/按下）`，均带 alpha 输入
  - 不透明度：同上拆两组滑块
- `ComponentProperties`：自定义 Key 的三处同样对称

### 8.6 测试

- 新增 `TextOutlineTest`（7 条）：默认关闭、默认取键帽色、两个开关互不影响、
  宽度夹紧、alpha 合成、编解码往返、老配置保持关闭
- `StyleSpecificFieldsTest` 登记 `textOutline` 门控
- `StyleRegistryLayoutTest` 改成测 **gamepad2 → gamepad 迁移**与 gamepad1 安全回落
- `TouchKeyLightingTest` 的触屏分支起点改成同时接受 `if (` / `} else if (`
  （gamepad1 分支删除后触屏成了第一个分支）
- 全量：**910 条用例全绿**

### 8.7 已知边界

| 项 | 说明 |
|---|---|
| 矢量描边开销 | 每个文字层 8 份偏移副本；键面文字很少（1~2 行），关闭时零开销 |
| 描边宽度量程 | Key 样式 0.5~5 dp；自定义 Key 0.5~12 dp（组件能大到 1000，文字描边过粗会糊成块） |
| gamepad1 老配置 | 已彻底删除，出现时回落默认键盘样式（不会崩） |

---

## 10. 连续四轮的调试记录（2026-12-12）

这一段是**给未来的自己看的**：同一块代码连错四次，每次错法都不同，
但根因是同一个 —— **原生绘制与 Compose 布局是两套坐标系**。

| 轮次 | 现象 | 我的错判 | 真实原因 |
|---|---|---|---|
| 1 | 崩溃 `Only Sp can convert to Px` | — | `TextUnit.Unspecified/Em` 不能 `toPx()`；`style.lineHeight` 默认就是 Unspecified |
| 2 | 矢量字体失效（选哪个都是默认） | 以为 `composeFontFamily` 够 | 调用点写死 `fontId = null`，`Typeface` 从没传下去 |
| 3 | 文字位置偏移、随缩放变化 | 以为是偏移量没应用 | `fillMaxWidth` + 居中覆盖了外层 `Modifier.offset`；`fontSizePx` 漏了 `fontScale` |
| 4 | **开描边后文字和描边全消失** | 第一次以为是 `layout.width` 溢出 | 真因：`StaticLayout` 宽度用的是**估算值**（`fontSizePx × 256`），配 `ALIGN_CENTER` 把文字居中到那几千像素的中间 |

### 10.1 最终正确的做法

```
排版宽度 = 容器实际宽度（size.width，在 drawBehind 里现算）
对齐     = 按 textAlign 映射（此时 ALIGN_CENTER 才是"在容器内居中"）
垂直位置 = (size.height - layout.height) / 2，夹到非负
```

**关键教训**：`StaticLayout` 的对齐是**相对它自己的排版宽度**。
排版宽度 ≠ 容器宽度时，任何 `ALIGN_CENTER` 都会把文字推到别处。

### 10.2 防回归断言（`FontPropagationTest`）

1. 不许出现 `fontId = null`（否则矢量描边用默认字体）；
2. `OutlinedNativeText` 不许出现 `fillMaxWidth`（否则覆盖外层偏移）；
3. 不许用 `Int.MAX_VALUE` / 超大常数作排版宽度；
4. 不许自己算水平平移 `translate(dx)` —— 外层 Compose 已经居中过；
5. 必须保留垂直居中 `translate(0f, dy)`；
6. 不许把 `letterSpacingEm` 直接赋给 `Paint.letterSpacing`（负值会让测量变 NaN）。

⚠️ 断言前必须先**剥掉注释** —— 注释里写着"曾经写成 `fontId = null`"，
不剥就会在描述 bug 的同时把断言弄红。

### 10.3 第五轮：字符右偏 / 多字符不居中

渲染恢复后又出现右偏，根因是**居中了两次**：

1. 外层 `Box(contentAlignment = Center)` 已按占位 `Text` 的测量宽度居中；
2. 代码里又用 `(size.width - textWidth) / 2` 再居中一次。

而 `size.width`（Compose 度量）与 `textWidth`（`Paint` 度量）**不是同一个数**——
两者字体度量口径不同，加上为修 NaN 把负字距夹成了 0，差值就变成向右的偏移。
字符越多，差值越大，所以"单个偏、多个更偏"。

**最终唯一正确组合**：

```
排版宽度 = 容器宽度（size.width，为 0 时才退回 measureText + 余量）
对齐     = ALIGN_CENTER（容器宽）/ ALIGN_NORMAL（容器宽为 0）
平移     = translate(0f, dy)   ← 只动垂直，水平一律不动
```
