# 手柄输入与 Axon 对齐（2026-11-29）

> 目标：把**监听**这一侧的手柄按键处理做成 Axon-Input 那样——统一语义位 + 双通道合并 + 厂商表，
> 不再靠"原始 evdev 码恰好等于绑定码"这一条脆弱的路径。

---

## 1. 为什么抄 Axon

我们的 `native/gamepadmonitor.cpp` 与 Axon **同源**，所以"能看到什么输入"两边一样。
真正拉开差距的是 Kotlin 侧：

| 项 | Axon | 我们（对齐前） |
|---|---|---|
| 按键来源 | Android `KeyEvent`（keyCode + **scanCode**）**和** 原生掩码，两路合并 | 只有原始 evdev 码 + 原生掩码 |
| 厂商别名 | scanCode 优先 + **原生最近变化快照**交叉校验 | 只做过一个"顺序键位"临时补丁 |
| 兼容模式 | 4 种可切换 | 无 |
| 通用 `BUTTON_1..16` 手柄 | 有映射 | 无 |
| C/Z 备用键、legacy 288..295 | 有映射 | 无 |
| 背键 M1-M4 | 支持且可绑定 | 有映射但**不在可选表**（绑不到） |

结论：**对齐 = 移植它的语义解析/合并层**，不是改 cpp。

---

## 2. Axon 的三层管线（对照源码）

| 层 | Axon 位置 | 职责 |
|---|---|---|
| 来源 | `AxonInputAccessibilityService.onKeyEvent()` ~1126 | Android 手柄 `KeyEvent`（keyCode + scanCode） |
| 来源 | `GamepadInputMonitor.java` | 原生 helper：摇杆/扳机模拟量 + 按键位 + Flydigi hidraw |
| 语义 | `GamepadButtons.java` | `fromAndroidKeyCode` / `fromScanCode` / `resolveAndroidEventBit` |
| 语义 | `AxonInputAccessibilityService.resolveGamepadAndroidBit()` ~2181 | 用原生 raw 快照校正厂商别名（如 LB→BUTTON_X） |
| 合并 | `mergeGamepadButtons()` | 4 种兼容模式：Android 语义覆盖 / evdev 优先 / 宽松 / 扳机双路 |
| 消费 | `applyGamepadState()` ~3771、`dispatchGamepadBindingTransitions()` ~3904 | 统一掩码 → 显示 / 绑定 / CPS |

---

## 3. 我们落地后的数据流

```
Android 手柄 KeyEvent（无障碍服务，常开）
        │  GamepadButtonResolver.resolveAndroidEvent(keyCode, scanCode)
        ▼
   语义位（GamepadBit）──┐
                         ├─ GamepadButtonResolver.merge(AUTO)
原生 helper 掩码 ────────┘        ▲
  （顺序键位设备先 LegacyHidGamepad.remapRawMask 换位）  │
                                                        ▼
                        GamepadBit.toAppCode(bit) → 我们的 evdev 码
                                                        │
                          setGamepadButton（幂等）→ CaptureController → 悬浮窗 / CPS / 键位映射
```

同时：

- **getevent 里手柄设备的原始 `EV_KEY` 一律丢弃**——按键统一由语义通道负责，
  否则顺序键位设备的 0x134(LB) 会被当成 X 再触发一次；
- **键盘/鼠标**仍走原来的 `getevent` 路径，完全不变；
- **纯无障碍通道**也能用手柄按键了（语义通道只依赖无障碍服务，本来就在跑）。

---

## 4. 代码地图

### 新增

| 文件 | 内容 |
|---|---|
| `capture/gamepad/GamepadBit.kt` | 语义位常量（与 Axon 的 `BTN_*` 逐位一致）+ 位→evdev 码 |
| `capture/gamepad/GamepadButtonResolver.kt` | keyCode/scanCode 映射、解析优先级、4 种兼容模式、合并、LB→X 别名抑制 |
| `test/.../capture/gamepad/GamepadButtonResolverTest.kt` | 25 条用例（映射/优先级/合并/别名/背键） |

### 修改

| 文件 | 改动 |
|---|---|
| `capture/accessibility/SthKeyAccessibilityService.kt` | 新增**常驻** `GamepadKeyListener` 订阅（与现有"无障碍采集流"互不干扰） |
| `capture/gamepad/GamepadNativeMonitor.kt` | 按键回调由"逐键"改为**整份掩码**（交给合并层） |
| `capture/CaptureController.kt` | 语义合并通道：raw mask + Android KeyEvent → merge → evdev 码；丢弃手柄原始 EV_KEY；启动注册/停止注销 |
| `capture/shizuku/LegacyHidGamepad.kt` | 新增 `remapRawMask()`：把"顺序键位"原生掩码换回标准位 |
| `ui/component/KeySelectorDialog.kt` | 统一按键选择器（采集 + 手动列表），手柄按键走语义解析（与监听侧同一套），不再用 KEYCODE_BUTTON_* 直译；含「摇杆」八方向分区与「存为单键/存为组合键」两个保存按钮 |
| `domain/keys/KeyCodes.kt` / `KeyIds.kt` | 补 `BTN_C/BTN_Z/BTN_TRIGGER_HAPPY1..4` 常量、M1-M4 进可选表与跨平台 ID |

---

## 5. 厂商规则表（逐条抄自 Axon）

### 5.1 Android keyCode → 语义位

| keyCode | 语义位 | 备注 |
|---|---|---|
| `BUTTON_A/B/X/Y` (96/97/99/100) | SOUTH/EAST/WEST/NORTH | 规范布局 |
| `BUTTON_L1/R1/L2/R2` (102..105) | L1/R1/L2/R2 | |
| `BUTTON_THUMBL/THUMBR` (106/107) | L3/R3 | |
| `BUTTON_SELECT/START/MODE` (109/108/110) | SELECT/START/MODE | |
| `DPAD_*` (19..22) | DPAD_* | |
| **`BUTTON_1..16` (188..203)** | `1..4`→ABXY、`5/6`→LB/RB、`7/8`→LT/RT、`11/12`→L3/R3、`13..16`→M1..M4 | "只报通用按钮的蓝牙手柄" |

### 5.2 evdev 扫描码 → 语义位

| 扫描码 | 语义位 | 备注 |
|---|---|---|
| 288..295 | 旧式 joystick：A/B/X/Y/LB/RB/LT/RT | `BTN_TRIGGER/THUMB/THUMB2/TOP/TOP2/PINKIE/BASE/BASE2` |
| 304/305 | SOUTH/EAST | |
| **306 / 308** | **WEST** | `BTN_C` / `BTN_WEST`，X 的两个码 |
| 307 | NORTH | |
| **309** | **EAST** | `BTN_Z`，B 的备用码 |
| 310/311 | L1/R1 | |
| 312/313 | L2/R2 | |
| 314..318 | SELECT/START/MODE/L3/R3 | |
| 0x220..0x223 | DPAD_* | |
| 296..299、704..707 | BACK_1..4 | `BTN_BASE3..6` / `TRIGGER_HAPPY1..4` |
| **708..711** | BACK_1..4 | Vader 5 Pro 的 `TRIGGER_HAPPY5..8` |

### 5.3 解析优先级（`resolveAndroidEvent`）

1. **规范扫描码**（304..318 / 0x220.. / HAPPY 段）> keyCode —— 专治"LB 被报成 BUTTON_X"；
2. 面键 A/B/X/Y 信 keyCode —— 老式 288..295 的布局不稳定；
3. 非面键的扫描码结果 > keyCode；
4. 最后退回 keyCode 映射。

### 5.4 别名校正（`CaptureController.onGamepadKeyEvent`）

来源：Axon 的 `resolveGamepadAndroidBit()`。

- `legacyThumb2AsL1` profile 下，scan 290（BTN_THUMB2）→ **L1**；
- 解析出 `WEST`（X）时：若**原生说 L1 按着、且没有物理 X 位** → 改成 **L1**；
- 否则看"原生最近 220ms 的边沿"：只有 L1 变化、X 没变化、且原生 L1 状态与这次事件一致 → 改成 L1。

### 5.5 合并（`merge`）

| 模式 | 规则 |
|---|---|
| `AUTO`（默认） | Android 已识别（knownMask）的位覆盖原生；扳机两路合并；ABXY 冲突抑制；LB→假 X 别名抑制 |
| `EVDEV` | 只信原生掩码 |
| `ANDROID` | 只信 Android 语义（原生补缺） |
| `LOOSE` | 两路都保留（单路缺键的设备） |

**入口**：主页「监听中」卡片 → 「采集通道」页 → **手柄** 分段的兼容模式选择
（`AppPrefs.gamepadCompatibilityMode`，默认 `auto`；切换后立即重算并写日志
`手柄兼容模式 → …`）。出问题时的推荐顺序：先 `自动`，再试 `底层优先` / `Android 优先`，
`宽松` 只用于确认"是不是某一路缺键"。

---

## 6. 顺序键位设备（飞智蓝牙这类）

判定：能力表同时具备 `0x130..0x139` 十个连续码、含 `0x132/0x135`、且没有 `0x13a` 之后的功能键（`LegacyHidGamepad.remapFor`）。

原生掩码换位（`LegacyHidGamepad.remapRawMask`，**一次性基于原始掩码算**，不能逐条搬）：

| 原生位 | 实际物理键 | 换成 |
|---|---|---|
| C(bit2) | X | WEST(bit4) |
| WEST(bit4) | LB | L1(bit6) |
| Z(bit5) | RB | R1(bit7) |
| TL(bit6) | Back | SELECT(bit10) |
| TR(bit7) | Start | START(bit11) |
| TL2(bit8) | Guide | MODE(bit12) |
| TR2(bit9) | L3 | L3(bit13) |

换位后与 Android 语义（LB→BUTTON_L1 等）合并，两边最终都是标准位。

⚠️ **Android KeyEvent 侧也要换**：顺序键位设备的 Android 语义同样是错的
（物理 LB 的扫描码 0x134 会被 Android 解析成 X、物理 Back 的 0x136 会被解析成 L1）。
`CaptureController.onGamepadKeyEvent()` 在 `legacyRawMaskLayout` 下会先
`LegacyHidGamepad.remapCode(scanCode)`，再走解析；否则会出现"按 LB 同时亮 LB 和 X"。

---

## 7. 测试

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*GamepadButtonResolver*" --tests "*LegacyHidGamepad*"
```

覆盖：keyCode 映射（含通用 BUTTON_1..16）、scanCode 映射（legacy/C/Z/HAPPY/Vader）、
解析优先级（LB 别名、面键 keyCode 优先、非面键 scan 优先）、4 种合并模式、
假 X 抑制、扳机双路、ABXY 冲突、extraButtons、位→evdev 码、原生掩码换位。

全量单测：`.\gradlew.bat :app:testDebugUnitTest`（当前 894 条全绿）。

---

## 8. 排查（日志关键字）

| 关键字 | 含义 |
|---|---|
| `手柄语义通道已注册` | 常驻语义通道注册成功 |
| `手柄语义合并 mask=0x… → LB RB …` | 每次合并结果（DEBUG 级，导出日志可见） |
| `手柄键位兼容：… 通用 HID 顺序键位` | 命中顺序键位指纹，原生掩码会先换位 |
| `手柄按键 mask=0x… → …` | 原生 helper 上报的原始掩码 |
| `按键 value=… code=… device=…` | 进入采集流的每个按键（含键码/设备） |

诊断顺序：

1. 原生 `mask` 里有没有这一位？（没有 → native/设备问题）
2. `语义合并 mask` 里有没有？（没有 → 合并/别名逻辑）
3. `按键 value=` 里有没有？（没有 → `GamepadBit.toAppCode` 漏映射）

---

## 9. 已知限制 / 后续

| 项 | 说明 |
|---|---|
| ~~兼容模式 UI~~ | ✅ 已做：主页监听卡片 → 采集通道页 →「手柄」分段选择（默认自动） |
| Vader USB 背键通道 | Axon 有 `onVader5UsbProfile/onVader5UsbBackButtons`，我们暂未接（hidraw 背键仍走原生 helper） |
| 扳机轴 → 按键 | 监听侧仍由"扳机模拟轴过阈值折伪键"提供（与数字键 L2/R2 在合并层汇合）；这一路只依赖原生 helper |
| 采集对话框（无权限） | 扳机/摇杆方向靠对话框窗口的 `MotionEvent` 直采（不依赖采集、不需要权限）；**真机是否收到事件待验证**，若收不到需改为全屏 Activity 或可聚焦 View 方案 |
| 手柄原始 EV_KEY | 现在被语义通道完全接管；如果某设备只有 `getevent` 能读、且无障碍服务没开，手柄按键会没有输入（悬浮窗本身要求无障碍，所以实际不会出现） |

---

## 10. 发版注意

- 本次改动**随 v2.8.9 发布**（`versionCode = 289`、`versionName = "2.8.9"`）；
- 与 Axon 对齐的是"语义层"，不涉及 cpp/`.so`；
- 回归重点：标准 Xbox 手柄、飞智蓝牙顺序键位、通用 BUTTON_1..16 手柄、无障碍通道、
  键盘/鼠标采集不受影响。
