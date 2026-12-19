package com.something.sthkey.mcp

import android.content.Context
import com.something.sthkey.core.log.AppLog
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * **MCP 的本地 HTTP 服务**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 为什么手写 HTTP 解析，不用 Ktor / NanoHTTPD
 * ============================================================
 * 用户的选择："先手写，遇到问题、阻碍再加外部依赖"。
 *
 * 我们只需要的 HTTP 子集：
 * - `POST /mcp`（JSON-RPC 请求 → 响应）
 * - `GET /logcat`（纯文本日志）
 * - `GET /`（给浏览器/curl 看的状态页）
 *
 * 这些都是**一次性请求-响应**，不需要分块传输、不需要持久连接、
 * 不需要并发的能力 —— 所以最少的一段解析就能干。
 *
 * ⚠️ **只绑 127.0.0.1**。绑 0.0.0.0 的话，局域网里任何设备都能调它。
 * 这是安全底线，不要为了"手机连电脑方便"改。
 *
 * ⚠️ **不用 SSE**（`text/event-stream`）：
 * MCP 的 Streamable HTTP 允许服务端直接回 JSON 而不是开流
 * （只有当要做服务端主动推消息时才需要 SSE）。我们是纯请求-响应，
 * 回普通 `application/json` 就够。
 */
class McpHttpServer(
    private val context: Context,
    private val port: Int,
) {
    /** 正在运行则非 null */
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var running = false

    /** 绑定时是否成功（失败原因见 [lastError]） */
    val isRunning: Boolean get() = running

    @Volatile
    var lastError: String? = null
        private set

    /**
     * 启动。
     *
     * @return true 表示监听成功
     */
    fun start(): Boolean {
        if (running) return true
        return try {
            val ss = ServerSocket(port, 16, InetAddress.getByName(LOOPBACK))
            serverSocket = ss
            running = true
            lastError = null
            thread(name = "McpHttpServer", isDaemon = true) { acceptLoop(ss) }
            true
        } catch (e: Throwable) {
            /*
             * ⚠️ 最常见的失败是**端口被占用**（BindException）。
             * 记下来给调试页显示 —— 用户改了端口之后可能不知道有没有成功。
             */
            lastError = e.message ?: e.javaClass.simpleName
            running = false
            false
        }
    }

    /** 停止 */
    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running) {
            val socket = try {
                ss.accept()
            } catch (_: Throwable) {
                /* socket 被 close 掉（stop）时会抛异常，退出循环即可 */
                break
            }
            /* 每个连接一个线程：MCP 客户端可能并发请求，别互相堵 */
            thread(name = "McpConn", isDaemon = true) {
                runCatching { handleConnection(socket) }
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        socket.use { conn ->
            conn.soTimeout = READ_TIMEOUT_MS
            val input = conn.getInputStream()
            val out = BufferedOutputStream(conn.getOutputStream())

            /* ---- 读请求行与头 ----
             *
             * ⚠️⚠️ **不能用 `BufferedReader` 读（然后拿同一个 reader 读 body）**
             * ============================================================
             * 这就是"大 JSON 断连"的根因（2026-12-19 第二次测试报告）。
             *
             * `BufferedReader` 会**预读**一大块（8KB）进它自己的缓冲区 ——
             * header 读完后，**body 的前几百字节已经在它肚子里了**。
             * 之后再用 `reader.read(CharArray)` 去读，拿到的是"字符"
             * （中文 UTF-8 一个字符 2~3 字节），而 `contentLength` 是**字节数** ——
             * 于是读到的内容**短了一块**、JSON 截断 → 解析失败 → 连接被关。
             *
             * 内容小的时候（英文为主）字符数与字节数接近，勉强能过；
             * 内容一多（几十 KB 的中文）差距被放大 → 必崩。
             *
             * 正确做法：**按字节读**，严格读满 `contentLength` 个字节再解码。
             */
            val headerLines = mutableListOf<String>()
            var contentLength = 0
            var readBadChars = false

            /*
             * 逐字节读到底（header 行必须逐字节读，不能用带缓冲的 reader）。
             * 请求头只有几百字节，循环开销可以忽略。
             */
            var lineBuilder = StringBuilder()
            while (true) {
                val b = input.read()
                if (b < 0) break
                if (b == '\n'.code) {
                    val line = lineBuilder.toString().trimEnd('\r')
                    lineBuilder = StringBuilder()
                    if (line.isEmpty()) break          /* 空行 = 头结束 */
                    headerLines += line
                } else {
                    lineBuilder.append(b.toChar())
                }
            }

            val requestLine = headerLines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                writeJson(out, 400, """{"error":"bad request line"}""")
                return
            }
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore('?').ifBlank { "/" }

            headerLines.drop(1).forEach { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) return@forEach
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                when (name) {
                    "content-length" -> contentLength = value.toIntOrNull() ?: 0
                }
            }

            /*
             * ⚠️ **请求体大小上限**（安全 + 给明确错误）:
             * 超限时回 413，而不是让连接莫名其妙断掉（测试报告第 56 条建议）。
             */
            if (contentLength > MAX_BODY_BYTES) {
                AppLog.w(TAG, "请求体过大：$contentLength 字节（上限 $MAX_BODY_BYTES）")
                writeJson(out, 413, """{"error":"request body too large"}""")
                return
            }

            /* ---- 读体：**按字节**读满 contentLength ---- */
            val body = if (contentLength > 0) {
                val bytes = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(bytes, read, contentLength - read)
                    if (n < 0) break
                    read += n
                }
                if (read < contentLength) {
                    /*
                     * 没读满就没了 —— 客户端断开或超时。
                     * ⚠️ 这里**记日志**（测试报告第 55 条：断连时没有任何日志）。
                     */
                    AppLog.w(TAG, "请求体未读满：期望 $contentLength 字节，实读 $read 字节")
                }
                String(bytes, 0, read, Charsets.UTF_8)
            } else {
                ""
            }

            /* ---- 路由 ---- */
            when {
                path == "/mcp" && method == "POST" -> {
                    /*
                     * 交给协议层。dispatch 由 [McpTools] 提供。
                     *
                     * ⚠️ 返回 null = 通知，**不要写任何响应体** ——
                     * 但仍然要回一个 202（MCP Streamable HTTP 对通知的约定是
                     * "不要求响应"，回 202 是最稳的）。
                     */
                    val response = McpProtocol.handle(body) { name, params ->
                        McpTools.dispatch(context, name, params)
                    }
                    if (response == null) {
                        writeText(out, 202, "Accepted", "text/plain", "")
                    } else {
                        writeJson(out, 200, response)
                    }
                }

                path == "/mcp" && method == "GET" -> {
                    /*
                     * 客户端可能发 GET 试探（Streamable HTTP 允许 GET 开 SSE 流）。
                     * 我们的设计是**纯请求-响应**、不主动推 —— 按约定回 405
                     * （"不支持 SSE 流"），客户端会退回 POST 模式。
                     *
                     * ⚠️ 不要在这里假装开了流：开了却不发任何东西，
                     * 客户端会一直等，看起来像卡住。
                     */
                    writeJson(out, 405, """{"error":"SSE stream not supported"}""")
                }

                path == "/logcat" -> {
                    /*
                     * ⚠️ **始终开放**（用户要求："查看调试日志的功能始终开启"）。
                     * 它不受任何权限开关限制 —— 因为只读、且是排错的关键。
                     */
                    val text = McpTools.logcatText(context)
                    writeText(out, 200, "OK", "text/plain; charset=utf-8", text)
                }

                path == "/help" -> {
                    /*
                     * 给**人**看的完整说明（AI 的指南在 initialize 的 instructions 里）。
                     * 浏览器打开这个地址就能看懂怎么接入。
                     */
                    writeText(out, 200, "OK", "text/plain; charset=utf-8", McpHelp.helpPage(context))
                }

                path == "/" -> {
                    /* 状态页：浏览器/curl 打开能看出服务活着、有哪些工具 */
                    writeText(out, 200, "OK", "text/plain; charset=utf-8", McpTools.statusPage(context))
                }

                else -> {
                    writeJson(out, 404, """{"error":"not found"}""")
                }
            }
        }
    }

    /** 写一个 JSON 响应 */
    private fun writeJson(out: BufferedOutputStream, code: Int, json: String) {
        writeText(out, code, reasonFor(code), "application/json; charset=utf-8", json)
    }

    /**
     * 写一个文本响应。
     *
     * ⚠️ `Content-Length` 必须按 **UTF-8 字节数**算，不是字符数 ——
     * 中文日志的字符数小于字节数，写字符数会让客户端等剩余字节卡住。
     */
    private fun writeText(out: BufferedOutputStream, code: Int, reason: String, contentType: String, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            /* ⚠️ 不keep-alive：每个请求一连接就关，省去连接复用状态 */
            append("Connection: close\r\n")
            append("\r\n")
        }
        out.write(header.toByteArray(Charsets.US_ASCII))
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    private fun reasonFor(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        else -> "OK"
    }

    companion object {
        private const val LOOPBACK = "127.0.0.1"

        /**
         * 读连接超时。
         *
         * ⚠️ 从 10 秒提到 30 秒：大 JSON（10 万字节）在低端机上
         * 读 + 解析可能超过 10 秒，之前的 10 秒会直接断连
         * （测试报告里的 `RemoteDisconnected`）。
         */
        private const val READ_TIMEOUT_MS = 30_000

        /**
         * 请求体大小上限（字节）。
         *
         * ⚠️ 配置 JSON 最大见过约 103KB（98 键布局），这里取 **2MB** ——
         * 留足余量（将来组件更多），又挡住恶意的大包。
         */
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024

        private const val TAG = "McpHttp"
    }
}
