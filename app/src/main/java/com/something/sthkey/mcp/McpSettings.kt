package com.something.sthkey.mcp

import android.content.Context
import com.something.sthkey.core.prefs.AppPrefs

/**
 * **MCP 的端口与权限开关**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 为什么单独一个对象，不直接把字段塞进 [AppPrefs]
 * ============================================================
 * `AppPrefs` 已经很长了，而且 MCP 是**独立的一组**设置：
 * 端口 + 三个开关。放一起时看不出它们是一组的。
 *
 * ⚠️ 但要**复用 `AppPrefs` 的存储**（同一个 SharedPreferences）——
 * 另开一个 SP 文件会让"清除数据"要清两处，反正是同一份东西。
 *
 * ⚠️ [appContext] 由 `McpServerState` 在启动时赋值：**工具执行在后台线程**，
 * 那里没有 Activity 可以拿 Context。
 */
object McpSettings {

    /** 进程级 context；由 `McpServerState.ensureStarted` 赋值 */
    @Volatile
    var appContext: Context? = null

    private fun prefs(): AppPrefs = AppPrefs.get(context())

    private fun context(): Context =
        appContext ?: error("McpSettings 未初始化：先调用 McpServerState.ensureStarted")

    /** 给 MCP 工具用：拿到进程级 Context（未初始化时抛错） */
    fun contextOrThrow(): Context = context()

    /**
     * 监听端口。
     *
     * ⚠️ 默认 **18234**（随意挑的、不容易和常见服务冲突）。
     * ⚠️ 范围限制 1024..65535：1024 以下需要 root 才能绑定。
     */
    var port: Int
        get() = prefs().mcpPort
        set(value) {
            prefs().mcpPort = value.coerceIn(PORT_MIN, PORT_MAX)
        }

    /**
     * 是否允许 AI 操作配置（列/看/新建/改/删）。
     *
     * ⚠️ **默认关**：AI 不该在用户没同意前就能删配置。
     */
    var allowConfig: Boolean
        get() = prefs().mcpAllowConfig
        set(value) {
            prefs().mcpAllowConfig = value
        }

    /** 是否允许 AI 操作悬浮窗（开/关） */
    var allowOverlay: Boolean
        get() = prefs().mcpAllowOverlay
        set(value) {
            prefs().mcpAllowOverlay = value
        }

    /** 是否允许 AI 修改软件设置 */
    var allowSettings: Boolean
        get() = prefs().mcpAllowSettings
        set(value) {
            prefs().mcpAllowSettings = value
        }

    /** 权限检查（给 [McpTools] 用） */
    fun isAllowed(permission: McpTools.Permission): Boolean = when (permission) {
        McpTools.Permission.CONFIG -> allowConfig
        McpTools.Permission.OVERLAY -> allowOverlay
        McpTools.Permission.SETTINGS -> allowSettings
    }

    const val PORT_MIN = 1024
    const val PORT_MAX = 65535
    const val DEFAULT_PORT = 18234
}
