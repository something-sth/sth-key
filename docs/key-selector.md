# 统一按键选择器（2026-11-29）

> 一句话：**全项目只剩一个按键选择对话框**——采集与手动选择二合一，
> 分区列表 + 「存为单键 / 存为组合键」两个保存按钮。

## 1. 为什么重做

之前有 5 个选择器，调用方接得七零八落（用户原话）：

> 旧的手动选择对话框删干净，别残留，也要让新的手动选择对话框接到每个地方。
>
> 有些地方是旧对话框（单选），有些地方是新对话框（多选），不统一啊，没接完。

旧清单（**已全部删除**）：

| 旧文件/组件 | 问题 |
|---|---|
| `KeyCaptureDialog` | 只有采集；"手动选择"要跳到另一个对话框 |
| `KeyComboPickerDialog` | 单选一个组合，搜索/分类是另一套 |
| `KeyGroupPickerDialog` | 先选大类，再选键，两步 |
| `KeyPickerDialog` | 单选列表，和大类对话框绑定 |
| `StickDirectionPickerDialog` | 九宫格选摇杆方向，只在特定路径出现 |
| `MultiKeyPickerDialog` | 多选列表，但又把采集/大类/列表串成子流程 |

现在统一为 **`ui/component/KeySelectorDialog.kt`**。

## 2. 界面结构

```
┌──────────────────────────────────────┐
│ 标题                                  │
│ 说明文字（可选）                       │
│ ┌──────────────────────────────────┐ │
│ │ 采集区：点一下再按键/扳机/推摇杆      │ │
│ └──────────────────────────────────┘ │
│ [全部] [键盘] [手柄] [摇杆]            │ ← 分页
│ 搜索：名字或键码                         │
│ ☑ A            code=30                │
│ ☐ B            code=48                │
│ …（多选列表，勾选）                     │
│ 已选 2 个：A、B              清空       │
│              取消  存为单键  存为组合键 │
└──────────────────────────────────────┘
```

### 2.1 分页（修用户反馈的"切了跟没切一样"）

- 分页：**全部 / 键盘 / 手柄 / 摇杆**；
- **切分页时清空搜索并回到列表顶部**（`LaunchedEffect(tab)`），
  每个分区的位置互相独立；
- 「摇杆」分区只在允许摇杆方向的调用方出现（按键组件监听键、文本 CPS 键）。

### 2.2 摇杆分区（八方向，列表式）

- 左摇杆 8 项 + 右摇杆 8 项 = **16 项**，顺时针排列：
  上 / 右上 / 右 / 右下 / 下 / 左下 / 左 / 左上；
- 显示名用 `KeyCodes.displayName`（例如「左摇杆 ↗」）；
- 选中即绑定对应 `STICK_*` 内部码（`JOYSTICK_LEFT_UP_RIGHT` 等）；
- **不用九宫格**（用户明确说"用列表的方式就行了，不用刻意学习旧对话框九宫格"）。

### 2.3 两个保存按钮

| 按钮 | 何时可点 | 语义 |
|---|---|---|
| **存为单键** | **始终可点**（包括空选择 = 清空绑定） | 选中的每个码都作为**独立单键**（"或"语义） |
| **存为组合键** | 仅当调用方支持组合**且选中 ≥2 个** | 整组作为一个**组合键**（"同时按下"语义） |

⚠️ 对**不支持组合**的调用方（CPS 统计键、摇杆组件四向键、表情快捷键），
"存为组合键"按钮**不显示**（而不是显示一个永远点不动的死按钮）。

## 3. 调用方接线

| 位置 | 允许组合 | 允许摇杆 | 保存到哪里 |
|---|---|---|---|
| 按键组件「监听的键」（`KeyBindingSetDialog`） | ✅ | ✅ | 单键→`inputKeyCodes`；组合→`inputCombos` |
| 键位映射槽「绑定按键」（`KeyMappingEditor`） | ✅ | ❌ | 单键→`inputKeyCodes`；组合→`inputCombos` |
| 文本组件「CPS 统计的键」 | ❌ | ✅ | `cpsKeyCodesPerPlaceholder` |
| 摇杆组件「四向键位」 | ❌ | ❌ | `inputKeyCodes` 对应那一组 |
| 配置编辑「表情快捷键」 | ❌ | ❌ | `expressionBindings.keys` |

⚠️ 摇杆方向是**单键语义**：即使选了"存为组合键"，方向码也会被拆回单键列表
（组合里放多个方向 = "同时推两个方向"，永远不成立）。

⚠️ **老配置自动迁移**：2.8.6 前后旧界面可能把方向码存进了 `inputCombos`。
`CustomLayoutCodec.decode` 读按键组件时会把方向码从组合里拆回 `inputKeyCodes`，
只含方向码的组合整组丢弃 —— 用户不用重新绑也能恢复生效。

## 4. 八方向现在怎么生效

```
手柄摇杆（ABS_X/Y、ABS_RX/RY）
  → 原生 helper 每帧上报 4 个轴
  → CaptureController.refreshStickDirections()
      StickDirectionCodes.activeCodes(lx, ly, rx, ry)   ← 八段式，斜向独立
  → CaptureSession.stickDirections（Flow）
  → 悬浮窗 pressedCodes = pressedKeys + stickDirectionCodes
      ├─ 按键组件：命中绑定的 JOYSTICK_* 码 → 亮
      └─ CPS：命中 → 计数 +1
```

排查"推了没反应"：

1. 监听是否在跑、原生 helper 是否就绪（日志 `手柄已连接`）；
2. 推摇杆时看日志/悬浮窗摇杆是否动（动 = 轴通了）；
3. 绑定的方向码与推的方向是否一致（斜向是独立码，不是两个正向）；
4. 只有 **root / Shizuku / ADB** 通道有原生 helper；纯无障碍通道没有摇杆轴。

## 5. 相关文件

| 文件 | 说明 |
|---|---|
| `ui/component/KeySelectorDialog.kt` | 唯一选择器（采集 + 列表 + 两按钮） |
| `ui/component/KeyBindingSetDialog.kt` | 按键组件监听键的"列表 + 添加"管理 |
| `ui/component/KeyMappingEditor.kt` | 键位映射槽的"列表 + 添加"管理 |
| `ui/feature/custom/CustomLayoutEditorScreen.kt` | CPS 键 / 摇杆四向键入口 |
| `ui/feature/config/ConfigEditorScreen.kt` | 表情快捷键入口 |

## 6. 测试

- 单测：`KeyPickerGroupTest`、`StickDirectionCodes` 相关、`KeyIdsTest` 仍覆盖分类与编码；
- 真机回归：
  1. 每个入口都能打开同一个对话框；
  2. 切分页列表回到顶部；
  3. 摇杆分区 16 项、能绑八方向；
  4. 多选后「存为组合键」才亮，「存为单键」始终可点；
  5. 绑定结果在监听时真的触发（按键亮 / CPS 加）。
