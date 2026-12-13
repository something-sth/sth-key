# 文字柔光（光晕）渲染：统一实现

> 2026-12-13。本文记录"位图字体柔光始终呈白色"这条历史 bug 的最终解法，
> 以及**为什么必须只有一份实现**。

---

## 1. 问题历史

用户报了几个月：「位图字体 + 柔光模式，光晕始终呈白色，不跟随阴影色」。

根因链条：

```
阴影层 = 离屏图层
  ├─ 第一遍：画阴影色剪影
  ├─ 第二遍：DstOut 抠掉文字轮廓  ← 洞的 RGB 残留的是抠洞层的颜色
  └─ 第三遍：Modifier.blur 模糊整层
             ↑ 按预乘 alpha 采样，把洞的 RGB 混进光晕
```

`DstOut` 的注释一直写着「颜色只为不透明度，不参与显示」——
**对 `DstOut` 本身成立，但对紧随其后的 `Modifier.blur` 不成立**。

矢量字体没这个问题：它的阴影靠 `TextStyle.Shadow`，Skia 在内部就按正确颜色模糊了。

---

## 2. 试过但失败的方案

| 尝试 | 结果 |
|---|---|
| 抠洞层改 `Color.Black` | 光晕**变黑**，深色背景上等于完全消失 |
| 抠洞层改 `shadowColor` | 洞的 RGB 对了，但与矢量字体那条路行为不一致 |
| 位图禁用 `realBlur`，走内部 8 层副本 | 颜色对了，与外层叠加 → 一堆硬阴影 |
| 径向渐变 `Brush.radialGradient` | **还是圆的** —— 从中心点衰减，放进圆角矩形只是"切掉四个角" |

---

## 3. 当前方案：实心圆角矩形 + 真模糊（2026-12-13 定稿）

### 做法

```
画一个 shadowColor 的实心圆角矩形（尺寸 = 文字盒）
      ↓
Modifier.blur((BLUR_BASE + span × BLUR_PER_SPAN) × density)
      ↓
边缘连续柔化 → 光晕
```

这一层里**只有一种颜色**、**没有 `DstOut`**，
所以模糊采样读到的 RGB 从头到尾都对（老路的污染问题不存在）。

### ⚠️ `Brush.radialGradient` 为什么不行（关键发现）

源码文档（`ui-graphics` 的 `Brush.kt`）：

> `radius` — Defaults to positive infinity to indicate **the largest radius
> that can fit within the bounds of the drawing area**

"最大半径"= **短边的一半**。所以：

- 出来的一定是**正圆**，不是"按宽高比拉伸的椭圆"；
- 长边方向两侧**根本覆盖不到**；
- 短边方向到边界刚好衰减完 —— 观感就是**一个棱角分明的圆**。

想要椭圆必须显式做 `scale` 变换，那会让圆角矩形又变回椭圆。
**结论：这个 API 不适合做矩形光晕。**

### 模糊半径映射

```
blurPx = (BLUR_BASE + span × BLUR_PER_SPAN) × density
       = (3.0 + span × 1.0) × density
```

| span | 模糊半径 |
|---|---|
| 0.5（最小） | 3.5 dp |
| 8（最大） | 11 dp |

- `BLUR_BASE = 3f`：**滑块最小时也保证明显柔化**，否则边缘是硬边
  （用户："拉到最低看起来就像棱角分明的圆"）；
- `BLUR_PER_SPAN = 1f`：滑块每加 1，模糊再加 1dp。

⚠️ 全程**单调递增**，不会再出现"越大越不明显"。

### API 30 及以下的兜底

`Modifier.blur` 底层是 `RenderEffect`，**API 31 才有**。30 及以下会被静默忽略
⇒ 直接画实心矩形就是**硬边色块**。

所以 `canUseRealBlur == false` 时改走 [FALLBACK_LAYERS]（6）层
**递减 alpha 的圆角矩形**近似柔化。

### 尺寸

```kotlin
val blurDp = BLUR_BASE + span * BLUR_PER_SPAN
val glowW = textWidthDp + blurDp * 2f    // 文字盒 + 一圈模糊溢出量
val glowH = textHeightDp + blurDp * 2f
```

⚠️ 用**文字盒**而不是整个组件。文字很短、键帽很大时，
组件尺寸会把整个键帽糊上一圈色。

### ❌ 走过的弯路汇总

| 方案 | 结果 |
|---|---|
| 老路：`DstOut` + `realBlur` | 光晕跟着**抠洞色**走（白色） |
| 抠洞层改黑 | 光晕变黑，深色背景上等于消失 |
| 抠洞层改阴影色 | 与矢量路径行为不一致 |
| `Brush.radialGradient` | **还是正圆**（见上，API 语义所致） |
| 多层同心实心圆角矩形 | **像一块背景**，边缘明显 |
| 径向渐变 + `coreStop` 分档 | 非单调，滑块拉大反而变淡 |

---

## 4. 其他相关修复（同一轮）

### 矢量字体柔光：两个分支都要传 `style`

`KeyGrid.KeyLabelText` 有两处 `OutlinedVectorText` 调用：

| 分支 | 曾经 |
|---|---|
| **单行**（绝大多数按键） | ❌ **漏传 `style`** ⇒ 柔光完全没效果 |
| 多行 | ✅ 已传 |

只修了多行分支，所以"其他样式的矢量柔光仍然失效"。
自定义 Key 走的是 `OutlinedComponentLine`（另一个函数，一直传了）。

### 单位与量程

见 [config-units.md](./config-units.md)：
`shadowSize` / `outlineWidth` / `textOutlineWidth` 都漏乘 `scale`，
且自定义 Key 的柔光量程（0.5..45）与按键样式（0.5..8）不一致。

**"滑块拉大反而变小"就是这两件事叠加**：
`expand`（未乘 scale，恒定）÷ `textWidthDp`（随 scale 变大）→ 相对越来越小。


---

## 4. ⚠️⚠️ 为什么必须是一份实现（这次重构的重点）

### 历史：两条路径各写了一遍

| 路径 | 负责的样式 |
|---|---|
| `CustomKeyGrid.kt` | 自定义 Key |
| `KeyGrid.kt`（`OverlayKey`） | **键盘、手柄（标准）、触屏** |

两份代码的注释都写着「与另一边保持一致」，**但实际早就分叉了**。

用户实测暴露的：

- 修了 `CustomKeyGrid` → 自定义 Key 有变化，但**还是圆的**
- `KeyGrid` 一处没动 → **键盘样式矢量柔光无效、位图柔光白色**

### 现在：收进 `BitmapSoftGlow.kt`

```
ui/overlay/BitmapSoftGlow.kt   ← 唯一实现
    ↑                    ↑
CustomKeyGrid        KeyGrid.OverlayKey
（自定义 Key）     （键盘 / 手柄 / 触屏）
```

两条路径都只做一件事：判断"要不要走位图柔光"，然后调它。

```kotlin
val bitmapSoftGlow = !isHard &&
    bitmapFontId.isNotBlank() &&
    shadowSpan > 0f

if (bitmapSoftGlow) {
    BitmapSoftGlow(...)
} else {
    /* 原来的 DstOut + realBlur 路径（矢量字体） */
}
```

⚠️ 注意两条路径的 `bitmapFontId` 来源不同：
- `CustomKeyGrid`：组件的 `style.bitmapFontId`
- `KeyGrid`：配置级的 `config.bitmapFontId`

### 诊断日志

两条路径各有一条（配置来源不同，没法共用）：

| 路径 | 函数 | 标签 |
|---|---|---|
| `CustomKeyGrid` | `logBitmapShadowColor()` | 含文字色、阴影色、路径 |
| `KeyGrid` | `logKeyGridBitmapColor()` | 含阴影色、路径 |

都只在**真的用位图字体**时输出，节流 3 秒。`路径=` 记录实际走的分支。

---

## 5. 各样式当前的行为

| 样式 | 渲染器 | 矢量 + 柔光 | 位图 + 柔光 | 硬阴影 |
|---|---|---|---|---|
| 键盘 | `KeyGrid` | `realBlur` | 圆角矩形光晕 | 偏移副本 |
| 手柄（标准） | `KeyGrid` | `realBlur` | 圆角矩形光晕 | 偏移副本 |
| 触屏 | `KeyGrid` | `realBlur` | 圆角矩形光晕 | 偏移副本 |
| 自定义 Key | `CustomKeyGrid` | `realBlur` | 圆角矩形光晕 | 偏移副本 |

⚠️ 矢量字体**保持 `realBlur` 不变** —— 它的 `TextStyle.Shadow` 由 Skia
按正确颜色画，没有抠洞污染问题，而且光晕能贴合字形轮廓，比矩形更准。

---

## 6. 相关代码位置

| 内容 | 文件 |
|---|---|
| 光晕唯一实现 | `ui/overlay/BitmapSoftGlow.kt` |
| 真模糊（矢量字体用） | `ui/overlay/RealBlur.kt` |
| 自定义 Key 调用点 | `ui/overlay/CustomKeyGrid.kt`（搜 `bitmapSoftGlow`） |
| 键帽调用点 | `ui/overlay/KeyGrid.kt`（搜 `bitmapSoftGlow`） |

---

## 7. 教训

1. **"注释写着保持一致"不等于真的保持一致。** 两份实现分头维护，
   迟早分叉；分叉的表现是"两个样式看起来不一样"，而没人说得清哪个对。
2. **改一处之前先确认有几处。** 我改了 `CustomKeyGrid` 就以为改完了，
   而键盘/手柄/触屏全在 `KeyGrid` 里。
3. **`DstOut` 之后的任何一步都可能读到那个"不参与显示"的颜色。**
   问"这个参数在这里有什么用"之外，还要问"它的值会不会被后面的步骤捡走"。
