package com.something.sthkey.mcp

import android.content.Context
import com.something.sthkey.core.log.AppLog
import org.json.JSONArray
import org.json.JSONObject

/**
 * **MCP 工具**（2026-12-19）：把软件能力暴露给本地 AI。
 *
 * ============================================================
 * ⚠️⚠️ 权限分级（用户要求）
 * ============================================================
 * 调试页的开关控制 AI 能做什么：
 *
 * | 开关 | 控制的工具 |
 * |---|---|
 * | 允许新建、修改、删除配置 | `list_configs` / `get_config` / `create_config` / `update_config` / `delete_config` |
 * | 允许操作悬浮窗 | `list_overlays` / `set_overlay_enabled` |
 * | 允许修改软件设置 | （预留；当前无对应工具） |
 * | **无开关（始终开放）** | `get_logcat` / `get_status` |
 *
 * ⚠️ 只读的配置工具（`list_configs` / `get_config`）**与配置写入放在同一组**：
 * 它们给的是同一份数据，用户的心智是「开这个开关，AI 才能碰配置」。
 *
 * ⚠️ `get_logcat` **不受任何开关限制**（用户明确要求）：
 * 排错的关键，而且只读。
 *
 * ⚠️ 被禁用时返回 `isError = true` 且**说清哪个开关没开** ——
 * 否则 AI 会以为工具不存在而反复重试。
 */
object McpTools {

    /** 权限分类 */
    enum class Permission(val title: String) {
        CONFIG("允许新建、修改、删除配置"),
        OVERLAY("允许操作悬浮窗"),
        SETTINGS("允许修改软件设置"),
    }

    /**
     * 分发一个 MCP 方法。
     *
     * @return 响应体的 `result` 对象；**null = 方法不存在**（协议层会回 -32601）
     */
    fun dispatch(context: Context, method: String, params: JSONObject?): JSONObject? {
        return when (method) {
            "initialize" -> McpProtocol.initializeResult(
                instructions = McpHelp.instructions(
                    port = McpSettings.port,
                    allowConfig = McpSettings.allowConfig,
                    allowOverlay = McpSettings.allowOverlay,
                ),
            )
            "ping" -> JSONObject()
            "tools/list" -> JSONObject().apply { put("tools", toolDefinitions()) }
            "tools/call" -> callTool(context, params)
            else -> null
        }
    }

    private fun callTool(context: Context, params: JSONObject?): JSONObject {
        val name = params?.optString("name", "") ?: ""
        val args = params?.optJSONObject("arguments") ?: JSONObject()

        /*
         * ⚠️⚠️ **每次工具调用都记一条 INFO 日志**（测试报告第 95 条）。
         * ============================================================
         * 之前 `/logcat` 里只能看到 ConfigStore 的增删记录，
         * 看不出是"谁"（MCP / 界面）触发的，也看不到调用结果。
         * 排错时最想知道的就是"客户端到底发了什么"。
         */
        val result = try {
            when (name) {
                "get_status" -> McpProtocol.callResult(statusText())
                "get_logcat" -> McpProtocol.callResult(logcatText(context, args))
                /*
                 * ⚠️ `get_key_ids` **不需要「允许操作配置」开关**：
                 * 它只是一份常量清单（只读、无副作用）。
                 * 没有它 AI 只能瞎猜键名 —— 测试报告里 27 个键名全猜错。
                 */
                "get_key_ids" -> McpProtocol.callResult(McpData.keyIdsText())
                "list_configs" -> guard(Permission.CONFIG) { McpProtocol.callResult(configListText(context)) }
                "get_config" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(configDetailText(context, args.optString("id", "")))
                }
                "get_config_json" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(McpData.configJsonText(context, args.optString("id", "")))
                }
                "set_config_json" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(
                        McpData.setConfigJson(
                            context = context,
                            id = args.optString("id", ""),
                            jsonText = args.optString("json", ""),
                        ),
                    )
                }
                "create_config" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(createConfig(context, args))
                }
                "update_config" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(updateConfig(context, args))
                }
                "delete_config" -> guard(Permission.CONFIG) {
                    McpProtocol.callResult(deleteConfig(context, args))
                }
                "list_overlays" -> guard(Permission.OVERLAY) { McpProtocol.callResult(overlayListText(context)) }
                "set_overlay_enabled" -> guard(Permission.OVERLAY) {
                    McpProtocol.callResult(setOverlayEnabled(context, args))
                }
                else -> McpProtocol.callResult("未知工具：$name", isError = true)
            }
        } catch (e: McpData.ToolFailure) {
            /*
             * ⚠️ **参数/业务错误统一 isError = true**（测试报告第 3 节）。
             * 之前「失败：缺少 name」是用正常结果 + 文本返回的，isError=false ——
             * 客户端会当成调用成功。
             */
            McpProtocol.callResult(e.message ?: "参数错误", isError = true)
        } catch (e: Throwable) {
            McpProtocol.callResult("工具执行失败：${e.message ?: e.javaClass.simpleName}", isError = true)
        }

        AppLog.i(
            "Mcp",
            "tools/call $name → ${if (result.optBoolean("isError")) "失败" else "成功"}" +
                "（${result.getJSONArray("content").optJSONObject(0)?.optString("text")?.take(120) ?: ""}）",
        )
        return result
    }

    /**
     * 权限守卫。
     *
     * ⚠️ 名字不能用 `require`（Kotlin 标准库的 inline 函数，会冲突）。
     */
    private inline fun guard(permission: Permission, block: () -> JSONObject): JSONObject {
        if (!McpSettings.isAllowed(permission)) {
            return McpProtocol.callResult(
                "被拒绝：「${permission.title}」未开启。请到 sth key 的「调试 → MCP」打开。",
                isError = true,
            )
        }
        return block()
    }

    private fun context(): Context = McpSettings.contextOrThrow()

    /* ---------------- 工具定义 ---------------- */

    private fun toolDefinitions(): JSONArray = JSONArray().apply {
        put(
            McpProtocol.tool(
                name = "get_status",
                description = "查看 sth key 的运行状态（配置数量、悬浮窗开关数、MCP 端口）。始终可用，不需要任何开关。",
            ),
        )
        put(
            McpProtocol.tool(
                name = "get_logcat",
                description = "读取 sth key 的调试日志。始终可用（不需要任何开关），排错优先用它。",
                inputSchema = McpProtocol.schema(
                    "limit" to McpProtocol.intProp("最多返回多少条，默认 200"),
                    "query" to McpProtocol.stringProp("关键词过滤（大小写不敏感），可选"),
                    "minLevel" to McpProtocol.stringProp("最低级别：debug / info / warn / error，可选"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "get_key_ids",
                description = "列出全部合法的键位 ID（键盘 / 鼠标 / 手柄 / 摇杆方向），写成「ID（显示名）」。" +
                    "写配置里的 inputKeyCodes / keyMappings 时必须用这里的值。始终可用。",
            ),
        )
        put(
            McpProtocol.tool(
                name = "list_configs",
                description = "列出所有配置（id、名称、描述、样式）。需要「允许操作配置」开关。",
            ),
        )
        put(
            McpProtocol.tool(
                name = "get_config",
                description = "查看一份配置的详情（先用 list_configs 拿 id）。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("配置 id"),
                    required = listOf("id"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "create_config",
                description = "新建一份配置。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "name" to McpProtocol.stringProp("配置名称"),
                    "description" to McpProtocol.stringProp("配置描述，可选"),
                    "styleId" to McpProtocol.stringProp("样式 id，可选，默认 standard"),
                    required = listOf("name"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "get_config_json",
                description = "把一份配置的**完整内容**以 JSON 导出（可直接修改后交给 set_config_json 写回）。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("配置 id"),
                    required = listOf("id"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "set_config_json",
                description = "用 get_config_json 得到的 JSON **原地替换**某份配置的内容（同一份配置，不会新建）。" +
                    "json 会被整体校验（含键位 ID 合法性），非法则不写入。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("目标配置 id（必须与 json 里的 id 一致）"),
                    "json" to McpProtocol.stringProp("完整配置 JSON（来自 get_config_json，可修改）"),
                    required = listOf("id", "json"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "update_config",
                description = "修改一份配置的名称或描述。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("配置 id"),
                    "name" to McpProtocol.stringProp("新名称，可选"),
                    "description" to McpProtocol.stringProp("新描述，可选"),
                    required = listOf("id"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "delete_config",
                description = "删除一份配置（不可撤销，先用 list_configs 确认 id）。需要「允许操作配置」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("配置 id"),
                    required = listOf("id"),
                ),
            ),
        )
        put(
            McpProtocol.tool(
                name = "list_overlays",
                description = "列出所有悬浮窗（配置 id、是否开启）。需要「允许操作悬浮窗」开关。",
            ),
        )
        put(
            McpProtocol.tool(
                name = "set_overlay_enabled",
                description = "开启或关闭某份配置的悬浮窗。需要「允许操作悬浮窗」开关。",
                inputSchema = McpProtocol.schema(
                    "id" to McpProtocol.stringProp("配置 id"),
                    "enabled" to McpProtocol.boolProp("true 开启 / false 关闭"),
                    required = listOf("id", "enabled"),
                ),
            ),
        )
    }

    /* ---------------- 各工具实现 ---------------- */

    private fun statusText(): String = buildString {
        val ctx = context()
        appendLine("sth key 运行状态")
        appendLine("配置数量：${McpData.configCount(ctx)}")
        appendLine("悬浮窗：${McpData.enabledConfigIds(ctx).size} 个开启")
        appendLine("MCP 端口：${McpSettings.port}")
    }.trim()

    fun logcatText(context: Context, args: JSONObject = JSONObject()): String = McpData.logcatText(
        limit = args.optInt("limit", 200),
        query = args.optString("query", ""),
        minLevel = args.optString("minLevel", ""),
    )

    private fun configListText(context: Context): String = McpData.configListText(context)

    private fun configDetailText(context: Context, id: String): String = McpData.configDetailText(context, id)

    private fun createConfig(context: Context, args: JSONObject): String = McpData.createConfig(context, args)

    private fun updateConfig(context: Context, args: JSONObject): String = McpData.updateConfig(context, args)

    private fun deleteConfig(context: Context, args: JSONObject): String = McpData.deleteConfig(context, args)

    private fun overlayListText(context: Context): String = McpData.overlayListText(context)

    private fun setOverlayEnabled(context: Context, args: JSONObject): String = McpData.setOverlayEnabled(context, args)

    /** 状态页（`GET /`）用的文本 */
    fun statusPage(context: Context): String = buildString {
        appendLine("sth key MCP 服务")
        appendLine("端口：${McpSettings.port}")
        appendLine("端点：POST /mcp（JSON-RPC 2.0）、GET /logcat")
        appendLine("工具：${toolDefinitions().let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }.joinToString(", ")
        }}")
        appendLine()
        appendLine(statusText())
    }.trim()
}
