package com.something.sthkey.mcp

import android.content.Context

/**
 * **给 AI 与人的使用说明**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 为什么必须有它
 * ============================================================
 * AI 第一次连上时只能看到 `tools/list` 的**名字与一句话描述**，
 * 而下面这些是它**猜不到**的：
 *
 * | 信息 | 不说的后果 |
 * |---|---|
 * | 端点 `POST /mcp` | 可能拿 `GET /` 去当 JSON-RPC 端点 |
 * | 三个开关**默认关** | 反复重试被拒的工具，以为是工具挂了 |
 * | `get_logcat` **始终可用** | 以为查日志也要开开关 |
 * | 工具的典型调用顺序 | 乱调参数、拿不到 id 就删配置 |
 *
 * ============================================================
 * 三处落地（用户选的是"三种都做"）
 * ============================================================
 * | 位置 | 面向 | 内容 |
 * |---|---|---|
 * | `GET /help` | **人**（浏览器/curl） | 完整指南、端点、开关、示例 |
 * | `initialize` 的 `instructions` | **AI 客户端** | 最关键的那几句 |
 * | `tools/list` 的描述 | AI | 每个工具的前置条件 |
 */
object McpHelp {

    /**
     * `initialize` 响应里的 `instructions`（MCP 协议的字段）。
     *
     * ⚠️ **必须短**：客户端会把它拼进 system prompt，
     * 写成一整页会挤占上下文。只放"不知道就会做错"的那几点。
     */
    fun instructions(port: Int, allowConfig: Boolean, allowOverlay: Boolean): String = buildString {
        appendLine("sth key MCP 服务（本地 127.0.0.1:$port）。")
        appendLine("始终可用：get_status（运行状态）、get_logcat（调试日志）。")
        append("需要用户开启开关才能用：")
        val parts = mutableListOf<String>()
        if (!allowConfig) parts += "「允许操作配置」"
        if (!allowOverlay) parts += "「允许操作悬浮窗」"
        if (parts.isEmpty()) {
            appendLine("全部已开启。")
        } else {
            appendLine("${parts.joinToString("、")}（当前未开启；被拒时报错会写明）。")
        }
        append("典型流程：先 list_configs 拿 id；改动前 get_config 看一眼；")
        append("排错优先 get_logcat。完整说明见 GET /help。")
    }

    /** `GET /help` 的正文（纯文本，给人和 curl 看） */
    fun helpPage(context: Context): String = buildString {
        val port = McpSettings.port
        appendLine("sth key MCP 使用说明")
        appendLine("====================")
        appendLine()
        appendLine("本服务只监听 127.0.0.1，只有本机进程（含本机 AI 客户端）能访问。")
        appendLine()
        appendLine("端点")
        appendLine("----")
        appendLine("POST http://127.0.0.1:$port/mcp    JSON-RPC 2.0（MCP Streamable HTTP）")
        appendLine("GET  http://127.0.0.1:$port/logcat 纯文本调试日志（始终可用）")
        appendLine("GET  http://127.0.0.1:$port/       服务状态页")
        appendLine("GET  http://127.0.0.1:$port/help   本说明")
        appendLine()
        appendLine("接入步骤")
        appendLine("--------")
        appendLine("1. 在 sth key 的「调试 → MCP 服务」设置端口（默认 18234）。")
        appendLine("2. 按需开启权限开关（默认全关）：")
        appendLine("   - 允许操作配置     ：list_configs / get_config / create_config /")
        appendLine("                        update_config / delete_config")
        appendLine("   - 允许操作悬浮窗   ：list_overlays / set_overlay_enabled")
        appendLine("3. 在 AI 客户端里把 MCP 地址填为 http://127.0.0.1:$port/mcp")
        appendLine()
        appendLine("当前状态")
        appendLine("--------")
        appendLine("端口：$port")
        appendLine("运行：${if (McpServerState.running) "正常" else "未运行"}")
        appendLine("允许操作配置：${if (McpSettings.allowConfig) "开" else "关"}")
        appendLine("允许操作悬浮窗：${if (McpSettings.allowOverlay) "开" else "关"}")
        appendLine()
        appendLine("工具一览")
        appendLine("--------")
        appendLine("get_status          查看运行状态                始终可用")
        appendLine("get_logcat          读调试日志（limit/query/级别）始终可用")
        appendLine("get_key_ids         列出全部合法键位 ID        始终可用")
        appendLine("list_configs        列出所有配置                需「允许操作配置」")
        appendLine("get_config          查看一份配置（id）          需「允许操作配置」")
        appendLine("create_config       新建配置（name/styleId…）    需「允许操作配置」")
        appendLine("update_config       改名称/描述（id）            需「允许操作配置」")
        appendLine("delete_config       删除配置（id）               需「允许操作配置」")
        appendLine("list_overlays       列出悬浮窗与开关状态        需「允许操作悬浮窗」")
        appendLine("set_overlay_enabled 开关某配置的悬浮窗（id）    需「允许操作悬浮窗」")
        appendLine()
        appendLine("典型调用（curl）")
        appendLine("---------------")
        appendLine("握手：")
        appendLine("""  curl -s http://127.0.0.1:$port/mcp -H 'Content-Type: application/json' """)
        appendLine("""    -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}'""")
        appendLine("列工具：")
        appendLine("""  curl -s http://127.0.0.1:$port/mcp -H 'Content-Type: application/json' """)
        appendLine("""    -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'""")
        appendLine("调用工具：")
        appendLine("""  curl -s http://127.0.0.1:$port/mcp -H 'Content-Type: application/json' """)
        appendLine("""    -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_status","arguments":{}}}'""")
        appendLine()
        appendLine("常见问题")
        appendLine("--------")
        appendLine("- 返回「被拒绝：「xxx」未开启」：到 sth key → 调试 → MCP 服务 打开对应开关。")
        appendLine("- 连接被拒绝：端口不对，或 MCP 服务未运行（看调试页里的状态行）。")
        appendLine("- 端口被占用：换一个端口，点「应用并重启」。")
    }.trim()
}
