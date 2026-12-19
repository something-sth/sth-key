package com.something.sthkey.mcp

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * **MCP 服务器的进程级状态与生命周期**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 为什么是单例对象，而不是跟着某个 Composable
 * ============================================================
 * HTTP 服务要**一直活着**（只要应用进程在），不能跟着调试页的组合走 ——
 * 用户切到别的页面、甚至把应用切到后台，AI 还得能调。
 *
 * 所以服务挂在**进程单例**上，由 `SthKeyApplication` 在启动时
 * （或调试页打开开关时）启动。
 *
 * ============================================================
 * ⚠️ 端口改了要**重启监听**
 * ============================================================
 * 用户改端口 → stop 旧的 → start 新的。
 * 不重启的话新端口不会生效（旧 socket 还占着）。
 */
object McpServerState {

    /** 当前是否在监听（给调试页显示） */
    var running by mutableStateOf(false)
        private set

    /** 最后一次绑定失败的原因（给调试页显示） */
    var lastError by mutableStateOf<String?>(null)
        private set

    private var server: McpHttpServer? = null

    /**
     * 只记录进程 context（不启动服务）。
     *
     * ⚠️ **必须最先调用**：`McpSettings` 读端口/开关时要用它。
     * 调试页可能在任何时刻打开，不能保证 `ensureStarted` 已经跑过。
     */
    fun initContext(context: Context) {
        McpSettings.appContext = context.applicationContext
    }

    /**
     * 启动（或确保在运行）。
     *
     * ⚠️ 这个函数**幂等**：已经在跑就不重复启动。
     */
    fun ensureStarted(context: Context) {
        McpSettings.appContext = context.applicationContext
        if (server != null) return
        val port = McpSettings.port
        val s = McpHttpServer(context.applicationContext, port)
        val ok = s.start()
        server = if (ok) s else null
        running = ok
        lastError = if (ok) null else s.lastError
    }

    /** 停止 */
    fun stop() {
        server?.stop()
        server = null
        running = false
        lastError = null
    }

    /**
     * 端口变了：重启监听。
     *
     * ⚠️ 先停再启 —— 不停的话旧端口一直占着，新端口起不来。
     */
    fun restart(context: Context) {
        stop()
        ensureStarted(context)
    }

    /** 设置端口的统一入口（调试页用） */
    fun setPort(context: Context, port: Int) {
        McpSettings.port = port          // 内部会夹到合法范围
        restart(context)
    }
}
