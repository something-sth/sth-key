sth key

sth key 是一个 Android 平台的按键显示工具，可以将键盘、鼠标等设备的实时输入状态显示在屏幕上的悬浮窗中，显示效果类似 Minecraft 中常见的 KeyStrokes 模组。

除了常规的按键显示，还支持手柄、触屏、Live2D 键盘猫，以及完全自定义的按键布局。你可以根据自己的喜好调整悬浮窗的外观，也可以同时使用多个不同的显示窗口。

输入采集支持 Root、Shizuku、ADB 和无障碍等方式。软件通过系统输入事件获取设备状态，不需要注入游戏进程，也不会修改游戏文件。

---

功能介绍

多种显示样式

目前内置了几种不同的显示方式：

样式| 介绍
键盘| 显示 W / A / S / D、鼠标按键、空格、Shift 等常用按键
手柄| 使用摇杆布局显示手柄输入状态
Live2D| 内置 BongoCat 键盘版和鼠标版，模型会随输入动作变化
自定义 Key| 自由摆放按键和文本组件，自己设计显示布局
触屏| 通过屏幕触摸显示摇杆操作状态

键盘样式支持修改颜色、透明度、圆角、描边、字体、文字大小和按下动画等外观设置。

自定义 Key 则提供了更大的自由度。你可以在画布上添加、移动、调整和删除组件，也可以复制组件、撤销和重做操作。

编辑器还支持图层管理，可以调整组件的前后顺序，也可以单独控制组件的显示与隐藏。

如果不想从头制作，也可以将现有的键盘布局直接转换为自定义 Key，原来的位置、颜色、字体等设置都会一并保留。

多重悬浮窗

不同配置可以分别开启悬浮窗，不同窗口之间的位置和偏移互不影响。

- 每个窗口都可以单独拖动和定位。
- 新窗口会默认错开，避免与已有窗口完全重叠。
- 可以关闭窗口的触摸响应，让它成为不拦截游戏操作的纯显示窗口。
- 支持将窗口拖出屏幕边界，也可以通过位置设置调整窗口位置。
- 屏幕旋转后，会根据新的屏幕方向重新计算窗口位置。

CPS 与实时数值

支持在按键或文本中显示 CPS、FPS 和时间等动态数值。

通过简单的占位符就能实现，不需要额外制作组件。

占位符| 显示内容
"(cps)"| 当前 CPS
"(cps2)"| CPS 为 0 时隐藏，为非 0 时显示空格和数值
"(fps)"| 当前帧率
"(HH)"| 小时
"(mm)"| 分钟
"(ss)"| 秒

自定义 Key 的文本组件还支持同时使用多个占位符，并为不同占位符绑定不同的按键。

更多用法见 "占位符说明" (docs/placeholders.md)。

图片字体

除了常规的 TTF、OTF、TTC 字体，还支持 Minecraft 风格的位图字体。

可以直接导入 "ascii.png" 字体图集，也可以选择整个材质包（ZIP / MCPACK），软件会自动查找其中的字体资源。

这种字体可以保留材质包原本的像素效果，包括渐变、描边和发光等常规字体难以实现的效果。

图片字体主要负责 ASCII 字符，中文等其他字符仍然由常规字体显示。两种字体可以同时使用，并且支持调整字体大小、垂直位置和单个按键的文字偏移。

更多说明见 "图片字体文档" (docs/bitmap-font.md)。

配置分享

可以将配置导出为 ".sthkey" 文件，方便备份或分享给其他人。

导出时可以将配置使用的自定义字体、Live2D 模型和其他媒体资源一起打包。导入时，如果缺少某些字体或模型，软件也会提示具体缺失内容，不会影响其他资源的导入。

除了在软件内导入，也可以直接从文件管理器或聊天软件打开 ".sthkey" 文件，将配置导入 sth key。

更多说明见 "配置包文档" (docs/config-package.md)。

MCP 服务

sth key 内置了本地 MCP 服务，可以让支持 MCP 的 AI 客户端连接软件，辅助创建和修改自定义 Key 配置。

可以在调试页面中开启服务，并设置端口和允许操作的范围。目前支持配置读写、键位查询与校验等操作。

服务默认只监听本机地址 "127.0.0.1"，不会直接向外部网络开放。

更多说明见 "MCP 文档" (docs/mcp.md)。

---

输入采集与权限

sth key 支持多种输入采集方式，可以根据设备环境选择合适的方式。

方式| 需要什么| 支持的输入
Root| 设备已获取 Root 权限| 键盘、鼠标、手柄、触屏
Shizuku| 安装并启动 Shizuku| 键盘、鼠标、手柄、触屏
ADB| 通过无线调试获取 Shell 权限| 键盘、鼠标、手柄、触屏
无障碍| 开启系统无障碍服务| 物理键盘按键

需要注意，无障碍模式只能读取物理键盘按键，无法像其他采集方式一样获取鼠标、手柄和触屏输入。这是 Android 系统本身的能力限制，并不是软件暂时没有实现。

如果需要完整的输入采集能力，建议使用 Root、Shizuku 或 ADB。

另外，sth key 的悬浮窗使用 Android 的 "TYPE_ACCESSIBILITY_OVERLAY" 窗口类型，因此悬浮窗本身需要无障碍服务支持。使用 Root、Shizuku 或 ADB 授权时，软件会自动完成相关授权，不需要再单独操作。

---

安装

设备需要运行 Android 9（API 28）或更高版本。

前往 "GitHub Releases" (https://github.com/something-sth/sth-key/releases) 下载最新 APK 并安装即可。

---

项目结构

主要代码位于：

app/src/main/java/com/something/sthkey/
├── capture/          输入采集与悬浮窗服务
├── data/config/      配置存储与编解码
├── domain/           配置模型与核心逻辑
├── mcp/              本地 MCP 服务
├── core/             应用基础设施
└── ui/               界面与各功能页面
    ├── overlay/      悬浮窗渲染
    ├── feature/      功能页面
    └── component/    通用界面组件

项目使用 Kotlin 和 Jetpack Compose 开发。

"docs/" 目录中还保存了各个功能模块的设计说明，涉及输入采集、自定义布局、图层、字体、配置包和 MCP 等内容。

如果想进一步了解实现方式，可以从以下文档开始：

文档| 介绍
"输入采集" (docs/input-capture.md)| 输入事件读取、解析与设备热插拔
"Shizuku" (docs/shizuku.md)| Shizuku 采集通道的实现
"自定义 Key" (docs/custom-key.md)| 自定义布局与组件坐标
"多重悬浮窗" (docs/multi-overlay.md)| 多窗口的位置与显示管理
"Live2D" (docs/live2d.md)| Live2D 样式与模型处理
"占位符" (docs/placeholders.md)| CPS、FPS 和时间占位符
"图片字体" (docs/bitmap-font.md)| Minecraft 位图字体的使用与处理
"配置包" (docs/config-package.md)| ".sthkey" 文件的导入与导出
"MCP" (docs/mcp.md)| 本地服务、工具与权限管理

---

参与开发

如果你对项目感兴趣，欢迎提交 Issue 反馈问题或提出建议，也欢迎提交 Pull Request 参与开发。

构建项目

需要 JDK 25 和 Android SDK（compileSdk 37）。

# 运行单元测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK
./gradlew :app:assembleDebug

# 构建 Release APK
./gradlew :app:assembleRelease

在项目根目录创建 "local.properties"，配置 Android SDK 路径：

sdk.dir=/path/to/Android/Sdk

Release APK 默认未签名，需要自行配置签名信息。

---

开源协议

本项目源代码采用 GNU General Public License v3.0（GPL-3.0-only） 许可，详见 "LICENSE" (LICENSE)。

- 可以自由使用、修改和分发本项目。
- 分发修改后的版本时，需要遵守 GPLv3 的开源要求。
- 2.8.5 及更早版本仍采用 MIT 许可，自 2.8.6 起的新代码采用 GPLv3 许可。

第三方资源

以下资源遵循各自的许可协议，不属于本项目 GPLv3 许可的覆盖范围：

资源| 许可
"Minecraft AE.ttf"| 归原作者所有
BongoCat Live2D 模型| MIT，版权归 ayangweb
Live2D Cubism Core| Live2D 专有软件许可协议
用户导入的第三方模型| 遵循各模型作者的许可

完整声明见 "NOTICE" (NOTICE)。

---

联系与交流

如果你在使用过程中遇到问题，或者想交流使用心得，欢迎加入交流群。

- QQ 群：908887474
- Bilibili：sth喵（UID：3493095026985757）

如果 sth key 对你有帮助，也欢迎在 GitHub 上点一个 Star。感谢支持！
