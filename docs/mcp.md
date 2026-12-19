# MCP 本地服务（已实现）

> 2026-12-19 实现完成。本文记录 MCP 服务的协议层、工具集、权限模型，以及五轮测试踩出来的坑。
> 相关文件在 `app/src/main/java/com/something/sthkey/mcp/`。

---

## 1. 它是什么

一个**只监听 `127.0.0.1`** 的 HTTP 服务，跑在应用进程里（`SthKeyApplication.onCreate` 启动）。
本机 AI 客户端通过 MCP 协议连上，就能创建、删除、编辑配置，读调试日志，开关悬浮窗。

| 端点 | 方法 | 用途 |
|---|---|---|
| `/mcp` | POST | JSON-RPC 2.0（MCP Streamable HTTP） |
| `/logcat` | GET | 纯文本调试日志（**始终可用**，不受开关限制） |
| `/help` | GET | 给**人**看的完整使用说明 |
| `/` | GET | 服务状态页（端口、工具列表、配置数） |

`GET /mcp` 返回 **405** —— 我们不做 SSE 流（MCP 的 Streamable HTTP 允许服务端直接回 JSON）。

---

## 2. 为什么手写 HTTP 解析、不加依赖

用户的选择："先手写，遇到问题、阻碍再加外部依赖"。

我们只需要 HTTP 的一个很小的子集：POST 一个 JSON、回一个 JSON。不需要分块传输、持久连接、并发推送。
所以 `ServerSocket` + 逐字节读头 + `contentLength` 读体就够（约 200 行）。最终也没出现要加依赖的情况。

---

## 3. 权限模型

调试页「MCP 服务」里有三个门控开关，**默认全关**：

| 开关 | 控制 |
|---|---|
| **允许操作配置** | `list_configs` / `get_config` / `get_config_json` / `set_config_json` / `create_config` / `update_config` / `delete_config` |
| **允许操作悬浮窗** | `list_overlays` / `set_overlay_enabled` |
| 允许修改软件设置 | （预留，当前无工具） |

**始终可用**（无开关）：`get_status` / `get_logcat` / `get_key_ids`。

被拒绝时返回 `isError = true`，并**写明是哪个开关没开** —— 否则 AI 会以为工具不存在而反复重试。

---

## 4. 工具一览

| 工具 | 权限 | 说明 |
|---|---|---|
| `get_status` | 无 | 配置数量、悬浮窗开关数、MCP 端口 |
| `get_logcat` | 无 | 日志（`limit` / `query` / `minLevel`） |
| `get_key_ids` | 无 | 全部合法键位 ID（含分类与显示名） |
| `list_configs` | 配置 | 列出配置（id / 名称 / 描述 / 样式） |
| `get_config` | 配置 | 详情（custom_key 显示组件数而非键位映射数） |
| `get_config_json` | 配置 | 完整配置 JSON（可直接改） |
| `set_config_json` | 配置 | 用 JSON **原地替换**某份配置的内容 |
| `create_config` | 配置 | 新建（styleId 非法直接拒绝，不静默回落） |
| `update_config` | 配置 | 改名称/描述（至少传一个） |
| `delete_config` | 配置 | 删除（内置配置拒绝） |
| `list_overlays` | 悬浮窗 | 列出各配置的开关状态 |
| `set_overlay_enabled` | 悬浮窗 | 开/关，并回读实际状态 |

---

## 5. ⚠️ 配置内容读写：必须是「同一份配置」

用户明确担心的事：

> "getconfig 提取的配置文件，回读时要对应好配置，不能作为新配置导入"

所以 `get_config_json` / `set_config_json` 有三重保护：

| 保护 | 做法 |
|---|---|
| ① id 必须一致 | json 里的 `id` 与传参 `id` 不同 → 拒绝；json 里**没 id** 也拒绝 |
| ② 写入前整体校验 | `JsonConfigCodec.decode(parsed)` —— 解不开就不写 |
| ③ **原地替换** | `store.updateById(id) { decoded.copy(id = id) }` —— 不新增、不动列表位置 |

### ⚠️ 结构校验（`{}` 不能重置配置）

`JsonConfigCodec.decode(JSONObject("{}"))` 会**用默认值填满所有字段** —— 所以不能只靠 decode 判断合法性。
`set_config_json` 在 decode **之前**检查：

- `id` 存在且与目标一致
- `styleId` 存在且非空（缺了会回落到默认样式 = 等于重置）
- `custom.components` 是数组，每项有 `id` 与 `type`

其余字段（colors / scalePercent / …）**故意不强制**：它们有合理默认值，只改几个字段是允许的。

---

## 6. ⚠️ 键位 ID：只认清单，不做别名

键位绑定存**明文 ID**（`KEY_A` / `GAMEPAD_A` / `JOYSTICK_LEFT_UP`），这是为跨平台：
Windows 端做自己的 `ID → VK` 表读同一份配置。**不要退回 evdev 数字**。

问题出在**表没给 AI 看**：AI 只能猜，27 个键名全猜错（`KEY_ESCAPE`→实际 `KEY_ESC`、
`KEY_DPAD_UP`→`KEY_UP`、`KEY_NUMPAD_0`→`KEY_KP_0`），而且错名被静默跳过。

修法：

1. **`get_key_ids`** 列出全部 143 个合法 ID（按前缀分组：键盘 103 / 手柄 21 / 摇杆 16 / 鼠标 5）
2. **`set_config_json` 遇到未知 ID 直接报错**（不再跳过 + logcat 警告），带字段位置
3. 报错里附「最接近的候选」（后缀匹配最多 3 个 + 编辑距离兜底）

**为什么不做宽容别名**：

- 别名表与配置格式耦合（ID 一旦发布不能改），会让"同一个键两种写法"
- 像 `KEY_FORWARD_DEL → KEY_DELETE` 这种只共享**前缀**的，字符串相似度也猜不出来 ——
  本质是维护一张 27 条的手工表，不可持续
- 有了 `get_key_ids` 之后，AI 应该先查清单再写

---

## 7. 五轮测试踩出来的坑（按严重程度）

### ① 悬浮窗开关只写持久化 → 屏幕上没反应

`set_overlay_enabled` 只调了 `OverlayLayouts.setEnabledIds()`，**没通知 `OverlayService`**。
服务端 `syncWindows()` 是按 `enabledIds` 同步窗口的，但**得有人把它叫起来读**。

**修**：`OverlayService.refresh(context)`。
**并且**：服务没在跑时 `refresh` 会直接返回（`if (!isRunning()) return`）——
用户实测"必须先手动开一个悬浮窗，后端才能操作"。所以**开启时服务没跑要调 `OverlayService.start()`**。

⚠️ 与「删掉最后一个开着的配置，窗口不消失」是**同一个根因的镜像**：数据写对了，没人叫醒服务。

### ② 大 JSON（>~90KB）断连

`BufferedReader` **会预读** —— header 读完后 body 的前几百字节已经在它肚子里。
之后用 `reader.read(CharArray)` 读的是**字符**，而 `contentLength` 是**字节数**（中文 UTF-8 一个字符 2~3 字节）。
内容一多差距被放大 → JSON 截断 → 解析失败 → 连接被关（`RemoteDisconnected`，无响应无日志）。

**修**：改用**字节流**读：逐字节读 header，再严格读满 `contentLength` 字节。
同时：超时 10s → 30s、请求体上限 2MB（超了回 413）、读不满时记日志。

### ③ `{}` 重置配置

见第 5 节。

### ④ 参数校验太松

| 问题 | 修法 |
|---|---|
| `name: 123` 被接受（optString 自动转字符串） | `requireString` 校验类型 + trim + 非空 |
| `enabled: "true"`（字符串）被当成 true | `requireBoolean` 只认真 boolean |
| 错误信息 `isError` 不统一 | 所有失败抛 `ToolFailure` → 统一 `isError = true` |
| `styleId` 不存在时静默回落 | 明确拒绝并列出可用 styleId |
| 只传 id 的 `update_config` 返回成功 | 要求至少给一个可改字段 |

### ⑤ 其它

- `ping` 返回 `{}`（JSON-RPC 规范建议）
- 每次 `tools/call` 记 INFO 日志（之前 `/logcat` 看不到 MCP 操作）
- `get_config` 对 custom_key 显示「组件数」而非「键位映射数」

---

## 8. 关于「AI 怎么知道怎么用」

三处落地：

| 位置 | 面向 | 内容 |
|---|---|---|
| `GET /help` | **人**（浏览器/curl） | 完整指南、端点、开关、curl 示例 |
| `initialize` 的 `instructions` | **AI 客户端** | 最关键的那几句（要短，会拼进上下文） |
| `tools/list` 的描述 | AI | 每个工具的前置条件（如"需要「允许操作配置」开关"） |

---

## 9. 测试

| 文件 | 覆盖 |
|---|---|
| `McpProtocolTest` | JSON-RPC 信封：成功/通知不回/未知方法/坏 JSON/异常/initialize/instructions |
| `ConfigJsonRoundTripTest` | 配置 JSON 往返：id 不变、只改一个字段其它不变、空 JSON 被拒、200 组件往返 |
| `KeyIdsExposureTest` | 正确 ID 在表里、AI 猜错的名字认不出、候选提示 |

---

## 10. 待办 / 未做

- **导出 / 导入配置**工具（用户说"能做到最好，做不到也没事"）—— 没做
- **改软件设置**的工具（`Permission.SETTINGS` 开关已留，但还没有对应工具）
- **宽容键位别名** —— 有意不做（见第 6 节）
- SSE 流支持 —— 不做（纯请求-响应够用）

---

## 11. 相关文件

| 文件 | 职责 |
|---|---|
| `mcp/McpProtocol.kt` | JSON-RPC 2.0 信封（纯函数，可测） |
| `mcp/McpHttpServer.kt` | ServerSocket + 最小 HTTP 解析 |
| `mcp/McpTools.kt` | 工具清单 + 分发 + 权限守卫 |
| `mcp/McpData.kt` | 数据层访问（走 store，不碰 ViewModel） |
| `mcp/McpSettings.kt` | 端口 + 三个开关 |
| `mcp/McpServerState.kt` | 服务生命周期（启动/重启/停止） |
| `mcp/McpHelp.kt` | `/help` 与 `instructions` |
| `core/prefs/AppPrefs.kt` | `mcpPort` / `mcpAllowConfig` / `mcpAllowOverlay` / `mcpAllowSettings` |
| `SthKeyApplication.kt` | 启动时 `McpServerState.initContext + ensureStarted` |
| `ui/feature/debug/DebugScreen.kt` | 调试页「MCP 服务」区（端口输入 + 开关 + 状态） |
