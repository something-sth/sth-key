# 配置单位与量程一致性

> 2026-12-13。记录"同一种视觉属性在不同样式下单位/量程不同"这个
> 积压已久的坑，以及已经统一的部分。

---

## 1. 根因：两套坐标体系

项目里存在**两套独立的配置模型**：

| 模型 | 用在 | 长度类字段的单位 |
|---|---|---|
| `KeyStrokesConfig.TextShadow` | 键盘 / 手柄 / 触屏 | **dp**（绝对值）|
| `ComponentStyle`（自定义 Key） | 自定义 Key | **基础坐标单位**（渲染时 × `scale`）|

自定义 Key 的画布有一个 `scale`（基础单位 → dp 的倍率），
所以组件宽高、字号都要 `× scale`。

⚠️ **问题就出在"不是所有长度字段都乘了 scale"。**

---

## 2. 曾经的错误（已修）

`CustomKeyGrid.CustomComponentView` 里：

```kotlin
// ✅ 对的
val widthDp = component.width * scale
val heightDp = component.height * scale
val fontSize = CustomLayout.textSize(...) * scale

// ❌ 漏了 scale 的三个
val shadowSpan = shadowSize ?: 0f                        // ← 修了
val outlineWidth = CustomLayout.outlineWidth(style)      // ← 修了
val textOutlineWidth = CustomLayout.textOutlineWidth(style)  // ← 修了
```

### 后果一：柔光/描边整体偏小

基础单位 2 被当成 2dp 用，而实际画布 scale ≈ 0.5 时应为 1dp ——
观感与按键样式对不上。

### 后果二：位图柔光"滑块拉大反而变小"

```kotlin
// BitmapSoftGlow
val glowW = textWidthDp + expand * 2f
```

- `textWidthDp` 随 `scale` 变大（正确）
- `expand`（未乘 scale）恒定 **不变**

⇒ 画布放大时，光晕外扩量相对文字盒**越来越小**。
用户看到的就是"滑块拉大，光晕反而缩小"。

**根因不是滑块逻辑，是数量级不同步。**

---

## 3. 已统一的量程

| 属性 | 键盘/手柄/触屏 | 自定义 Key（修前） | 自定义 Key（修后） |
|---|---|---|---|
| 柔和阴影尺寸 | `TextShadow.SIZE` 0.5..8 **dp** | `SHADOW_SIZE` 0.5..**45** 基础单位 | **0.5..8** |

⚠️ 自定义 Key 原来的上限 45 有个"合理"的历史理由：
注释写着"组件能到 1000，8 的阴影在它上面看不见"。

**但那是没乘 scale 时的补偿**：渲染层把基础单位当 dp 用，所以要给个夸张上限。
现在渲染层乘了 `scale`，基础单位在 scale≈1 时就等于 dp，上限应与按键样式一致。

---

## 4. ⚠️ 待确认项

### 描边宽度量程

| 属性 | 自定义 Key |
|---|---|
| 键帽描边 | `OUTLINE_WIDTH` 0.5..20 |
| 文字描边 | `TEXT_OUTLINE_WIDTH` 0.5..12 |

⚠️ 按键样式**没有**同类配置，所以不存在跨样式不一致。
但既然现在乘了 `scale`，在 scale 较大（放大画布）时 12/20 会显得很粗 ——
**这个量程是否需要下调，待用户实测后决定。**

### 其他可能的单位混淆点（已核查）

| 字段 | 结论 |
|---|---|
| `textOffsetX/Y` | 渲染时 `* scale` ✅ |
| `letterSpacing` / `lineSpacing` | 是**百分比**，不涉及单位 ✅ |
| `cornerRadiusPercent` | 百分比（相对短边）✅ |
| `fontSize` | `CustomLayout.textSize(...) * scale` ✅ |
| `shadowSize` / `outlineWidth` / `textOutlineWidth` | 本轮修复 ✅ |

---

## 5. 显示层无关

两个 UI 滑块都**引用常量**，改常量即全局生效：

```kotlin
// ConfigEditorScreen（键盘等）
valueRange = TextShadow.SIZE_MIN..TextShadow.SIZE_MAX

// ComponentProperties（自定义 Key）
range = CustomLayout.SHADOW_SIZE_MIN..CustomLayout.SHADOW_SIZE_MAX
```

⚠️ 所以"UI 上别漏"这一点**天然满足** —— 只要改的是常量，
不会出现"滑块范围没跟着改"。但如果哪天有人在 UI 里硬编码范围，就会漏。

---

## 6. 教训

1. **同名的视觉属性在不同模型里可能有不同单位。**
   看到 `shadowSize` 就以为是 dp，是这轮所有问题的起点。
2. **改了渲染层的量纲，配置层的历史量程要跟着回头看。**
   45 这个上限在"没乘 scale"时是补丁，乘了之后就是错值。
3. **"数值 A 随缩放变、数值 B 不变"必然导致相对关系漂移。**
   发现"滑块越大效果越小"这类反直觉现象时，先查两者是否同一量纲。
