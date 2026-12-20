# sth key

Android 平台的按键与鼠标实时显示悬浮窗。支持同时显示多个窗口，外观完全可自定义，
内置 Live2D 键盘猫与多种按键布局，并支持 CPS 等实时数值显示。

输入采集通过 **root / Shizuku / ADB / 无障碍** 等通道读取系统输入事件，**不注入游戏进程、不修改游戏文件**。

> 应用显示名为 **sth key**；包名为 `com.something.sthkey`。

---

## 功能

### 多重悬浮窗

每份配置有独立的显示开关，可同时显示多个按键窗口，各自拖动、各自定位，位置与偏移互不影响。

- 新窗口默认错开，避免完全覆盖已有窗口
- 关闭「可触摸」后为纯贴图：不拦截点击，可安全覆盖在游戏画面上
- **「可移出屏幕外」**（默认关）：开启后窗口不受屏幕边界限制，可拖出屏幕外，
  位置滑块亦可调整至屏幕外；关闭后窗口会被限制在屏幕内
- 屏幕旋转后，窗口按相对位置重新换算（位置、偏移一并换算）

### 外观样式

| 样式 | 说明 |
|---|---|
| **键盘** | 内置 W / A / S / D / 鼠标键 / 空格 / Shift 等按键布局，每个键可单独开关 |
| **手柄** | 键盘样式的布局，WASD 区域换成左摇杆，键位映射默认绑定手柄键 |
| **LIVE 2D** | 内置「BongoCat 键盘版 / 鼠标版」，模型随按键与鼠标动作变化 |
| **自定义 Key** | 在画布上自由摆放「按键」与「文本」组件，所见即所得 |
| **触屏** | 与手柄样式共用布局，但摇杆读数来自屏幕触摸 |

**键盘样式**可调：颜色（按下 / 未按下）、透明度、圆角、描边、文字阴影、字体、文字缩放、
整体缩放、按下动画（无 / 颜色渐变 / 扩散收缩）。

**自定义 Key** 的每个组件都可单独调整大小、位置、颜色、透明度、描边、圆角、文字阴影、
字体、文字缩放与偏移；支持添加、复制、删除组件，以及撤回 / 重做（一次拖动记为一步）。
**图层**功能支持拖动调整前后顺序，以及逐组件的显示 / 隐藏。
此外，键盘样式可**一键转换为自定义 Key**，位置、颜色、透明度、字体与按下动画一并沿用。

### CPS 与占位符

在显示文字中写入占位符即可显示实时数值：

| 占位符 | 行为 |
|---|---|
| `(cps)` | 始终显示数字 |
| `(cps2)` | 为 0 时占位符**不显示任何字符**；不为 0 时显示「**空格 + 数值**」。例如 `LMB(cps2)`：平时显示 `LMB`，点击后显示 `LMB 5` |
| `(fps)` | 显示当前帧率 |
| `(HH)` `(mm)` `(ss)` | 显示时分秒（24 小时制） |

自定义 Key 的单个文本组件可包含多个 CPS 占位符，每个占位符可单独绑定统计的键。
编辑器会以颜色标出占位符与对应键位设置的匹配关系。

详见 [docs/placeholders.md](docs/placeholders.md)。

### 图片字体

除 `.ttf / .otf / .ttc` 常规字体外，还支持 **Minecraft 风格的位图字体**（`ascii.png` 图集）：

- 可直接选择图片，也可选择整个材质包（`.zip` / `.mcpack`），自动从中定位图集
- 可显示常规矢量字体无法呈现的效果：材质包中自带渐变、描边、发光的像素字形
- 与常规字体为「**常规字体必选 + 图片字体可选**」的关系：
  图片字体仅含 ASCII 字形，中文仍由常规字体渲染
- 可调整尺寸、垂直位置，以及每个键各自的文字偏移

详见 [docs/bitmap-font.md](docs/bitmap-font.md)。

### 配置包

配置可导出为 `.sthkey` 包用于分享，可连同自定义字体（含图片字体及其规格）、
Live2D 模型及媒体资源一起打包。导入时会明确列出缺失的字体或模型，其余内容不受影响。

**也支持外部导入**：在文件管理器中打开 `.sthkey` 文件，或从聊天软件分享给本应用，
确认后即可导入，无需进入配置页手动查找路径。

配置列表的排版可在设置中调整：是否显示描述、是否将导出 / 复制 / 删除收进「更多」菜单、
每行显示数量。

详见 [docs/config-package.md](docs/config-package.md)。

### 桌面快捷方式

在主页点击右上角按钮即可创建桌面图标：**点击后启动悬浮窗并重启监听，全程不打开应用界面**。
可为图标指定要启动的配置，图标本身也可自定义（每份配置一张，或自行上传）。
另提供「一键关闭所有悬浮窗」的快捷方式。

详见 [docs/shortcut.md](docs/shortcut.md)。

### MCP 服务（本地 AI 接入）

应用内提供本地 **MCP（Model Context Protocol）** 服务，供本地 AI 客户端连接，
辅助创建与修改自定义 Key 配置。

- 调试页 →「MCP 服务」：可指定端口（默认 `18234`），并分别开关
  **「允许操作配置」**、**「允许操作悬浮窗」**、**「允许修改软件设置」**
- 服务仅监听 `127.0.0.1`，不对外暴露；端点包括 `/mcp`（JSON-RPC 2.0）、`/help`、`/logcat`
- 提供配置读写、键位 ID 查询（`get_key_ids`）、键位校验等工具
- 写入配置时会校验键位 ID；无法识别的 ID 会被拒绝并给出建议

详见 [docs/mcp.md](docs/mcp.md)。

### 界面与交互

- **页面转场**：淡黑遮罩 + 滑动 + 视差，并跟随设备屏幕圆角裁剪
- **预测性返回**（Android 14+）：返回时可预览上一页，可在主题设置中开关（切换后需重启生效）
- **边缘右滑返回**：从屏幕左边缘向右滑可关闭当前页，可在主题设置中开关
- **主页状态卡片**：监听中为实心主色卡片；未监听、启动中、监听失败为浅色卡片 + 虚线边框
- 支持动态取色 / 跟随壁纸（Android 12+），配色与动画风格与 Material 3 保持一致
- 关于页列有**支持的人**（按加入时间排列，顺序不代表排名）

---

## 环境要求

- **Android 9（API 28）及以上**
- 需要其一采集通道（见下表）
- 需要外接键盘 / 鼠标 / 手柄才会产生可显示的输入事件

本项目**不注入游戏进程、不修改游戏文件**，但因依赖系统级权限，
**不会上架任何应用商店**，仅通过本仓库分发。

### 采集通道

| 通道 | 前置条件 | 能读取 |
|---|---|---|
| **Root** | 设备已 root | 全部（键盘 / 鼠标 / 手柄 / 触屏）|
| **[Shizuku](https://shizuku.rikka.app/)** | 安装并运行 Shizuku | 全部（键盘 / 鼠标 / 手柄 / 触屏）|
| **ADB** | 通过 ADB 授权的无线调试 | 全部（键盘 / 鼠标 / 手柄 / 触屏）|
| **无障碍** | 开启无障碍服务 | ⚠️ **仅物理键盘按键** |
| **手柄** | —（仅用于手柄输入）| 只有手柄的轴与扳机 |
| **触屏** | —（仅用于触屏输入）| 只有触摸 |

⚠️ 无障碍通道**只能读取物理键盘按键** —— 这是系统的能力边界，不是实现缺口。
若需要读取鼠标 / 手柄 / 触屏，请使用 Root、Shizuku 或 ADB 通道。

⚠️ 悬浮窗本身**始终依赖无障碍服务**（`TYPE_ACCESSIBILITY_OVERLAY` 需要它创建窗口）——
这一点与采集通道的选择无关，开悬浮窗前必须在系统设置里启用本应用的无障碍服务。

---

## 安装

从 [Releases](https://github.com/something-sth/sth-key/releases) 下载 APK 安装，首次启动会进入权限引导页。

---

## 使用提示

- **建议先接好键盘 / 手柄再开启悬浮窗**：输入设备在启动采集时扫描一次。
  插拔设备后，可在主页「工作状态」卡片点击进入**采集通道**页，点右上角「重启监听」重新识别
- 使用 Shizuku 时请保持 Shizuku 在运行，否则采集中断
- 遇到问题请先到「设置 → 调试」查看运行日志与诊断面板，
  其中「CPS 自诊断」与「按键布局尺寸」面板可解答大部分"为什么没有显示"的问题
- 同时开启过多窗口会显著增加耗电（每个 Live2D 窗口都会持续渲染），超过 3 个时会提示一次

---

## 项目结构

```
app/src/main/java/com/something/sthkey/
├── capture/          采集层：Shizuku / root / 无障碍通道、输入事件解析、悬浮窗服务
│   └── shizuku/      Shizuku 直连后端（不依赖 UserService）
├── data/config/      配置存取与编解码（JSON、.sthkey 配置包）
├── domain/           纯逻辑：配置模型、按键布局、样式解析、自定义布局
├── mcp/              MCP 本地服务（HTTP + JSON-RPC、工具、权限与会话状态）
├── core/             应用级基础设施（日志、偏好、系统能力）
└── ui/               界面：主页 / 配置 / 设置 / 调试 / 关于
    ├── overlay/      悬浮窗渲染（Compose）
    ├── feature/      各功能页面
    └── component/    共用控件
```

`docs/` 下是各子系统的**设计依据**（为什么这么做、契约是什么、哪里不能改）。
改动对应子系统前建议先阅读：

| 文档 | 内容 |
|---|---|
| [docs/input-capture.md](docs/input-capture.md) | 输入读取层：`getevent` 命令与解析、热插拔、设备拔出时的按键释放 |
| [docs/shizuku.md](docs/shizuku.md) | Shizuku 通道选型、直连后端、启动策略与踩过的坑 |
| [docs/custom-key.md](docs/custom-key.md) | 自定义 Key 的布局模型与坐标系 |
| [docs/custom-key-canvas-geometry.md](docs/custom-key-canvas-geometry.md) | 编辑器画布的坐标系、尺寸与缩放 / 平移约定 |
| [docs/custom-key-layer-panel.md](docs/custom-key-layer-panel.md) | 图层面板：排序语义、拖拽与显示 / 隐藏 |
| [docs/key-id-format.md](docs/key-id-format.md) | 键位 ID 的跨平台明文格式（`KEY_*` / `GAMEPAD_*` / `JOYSTICK_*`） |
| [docs/placeholders.md](docs/placeholders.md) | CPS / 帧率 / 时间占位符的写法与组合规则 |
| [docs/multi-overlay.md](docs/multi-overlay.md) | 多重悬浮窗、位置与边界 |
| [docs/live2d.md](docs/live2d.md) | Live2D 样式契约与模型处理 |
| [docs/bitmap-font.md](docs/bitmap-font.md) | 图片字体（Minecraft 位图字体）：格式规范、截取算法、缩放与阴影 |
| [docs/config-package.md](docs/config-package.md) | 配置包（`.sthkey`）：包结构、导出 / 导入、外部分享导入 |
| [docs/shortcut.md](docs/shortcut.md) | 桌面快捷方式：不进前台的启动路径、动作契约、图标生成 |
| [docs/mcp.md](docs/mcp.md) | MCP 本地服务：协议、工具、权限模型、配置读写约束 |
| [docs/miuix-nav-plan.md](docs/miuix-nav-plan.md) | 导航与转场：miuix-nav 接入、手势与预测性返回 |
| [docs/config-units.md](docs/config-units.md) | 配置单位与量程约定 |

---

## 构建

需要 **JDK 25**（Android Studio 自带 JBR 即可）与 Android SDK（`compileSdk 37`）。

```bash
# 单元测试
./gradlew :app:testDebugUnitTest

# Debug 包
./gradlew :app:assembleDebug

# Release 包（未签名，需要自行配置签名）
./gradlew :app:assembleRelease
```

在项目根目录创建 `local.properties` 指向 SDK：

```properties
sdk.dir=/path/to/Android/Sdk
```

> `local.properties` 已在 `.gitignore` 中，请勿提交。

代码中的注释以中文为主，侧重说明**为什么这样做**（包括踩过的坑），而非复述代码。
改动前建议先阅读对应位置的注释。

---

## 开源协议

本项目源代码采用 **GNU General Public License v3.0（GPL-3.0-only）** 许可，
全文见 [LICENSE](LICENSE)。

- 你可以自由使用、修改、分发本项目；
- 分发修改后的版本时，**必须同样以 GPLv3 开放源代码**，不得闭源分发或闭源售卖；
- 2.8.4 及更早版本仍按 MIT 许可发布（MIT 不可撤销）；自 2.8.6 起的新代码按 GPLv3 授权。

### 第三方资源

以下资源**不受本项目 GPLv3 覆盖**，各自遵循其原始许可：

| 资源 | 许可 |
|---|---|
| 内置字体 `Minecraft AE.ttf` | 归原作者所有 |
| Live2D 模型（BongoCat 键盘版 / 鼠标版） | MIT，版权归 ayangweb（见 `app/src/main/assets/bongocat/BONGOCAT_LICENSE.txt`） |
| Live2D Cubism Core 运行时 | 适用 Live2D 专有软件许可协议，**不受 GPL 覆盖，也不得按 GPL 再许可** |
| 用户导入的第三方模型包（Mver 等） | 由模型作者决定，与本项目许可无关 |

第三方组件的完整声明见 [NOTICE](NOTICE)。

> 本项目免费开源，**请勿进行未经授权的收费售卖**。

---

## 交流

QQ 群：**908887474**
