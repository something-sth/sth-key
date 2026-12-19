package com.something.sthkey.mcp

import org.json.JSONObject

/**
 * **MCP 协议的 JSON-RPC 2.0 信封**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这里只做「信封」，不做任何业务
 * ============================================================
 * 这是一个**纯函数模块**：输入一个 JSON 对象，输出一个 JSON 对象。
 * 不碰 Context、不碰网络、不碰线程 —— 所以它能被单测钉住。
 *
 * ============================================================
 * MCP 用到的 JSON-RPC 方法（2025-03 协议）
 * ============================================================
 * | 方法 | 方向 | 说明 |
 * |---|---|---|
 * | `initialize` | 客户端 → 服务端 | 握手，回 capabilities |
 * | `notifications/initialized` | 客户端 → 服务端 | 通知（**无 id**，不用回） |
 * | `tools/list` | 客户端 → 服务端 | 列出可用工具 |
 * | `tools/call` | 客户端 → 服务端 | 调用某个工具 |
 * | `ping` | 客户端 → 服务端 | 探活 |
 *
 * ⚠️ **通知没有 `id`**：JSON-RPC 的规矩是「没有 id 就是通知，不回响应」。
 * 回了一个没 id 的响应会让客户端解析出错。
 *
 * ⚠️ 错误码按 JSON-RPC 2.0 标准：
 * - `-32700` 解析错误（JSON 都解析不了）
 * - `-32600` 请求无效（不是合法的 JSON-RPC）
 * - `-32601` 方法不存在
 * - `-32602` 参数无效
 * - `-32603` 内部错误
 */
object McpProtocol {

    /** 协议版本：写死在 `initialize` 的响应里 */
    const val PROTOCOL_VERSION = "2025-03-26"

    /**
     * 服务端自称的名字。
     *
     * ⚠️ 这个字符串会被 AI 看到，用来区分是哪个 MCP 服务。
     */
    const val SERVER_NAME = "sthkey"

    const val SERVER_VERSION = "1.0.0"

    /* JSON-RPC 错误码 */
    const val PARSE_ERROR = -32700
    const val INVALID_REQUEST = -32600
    const val METHOD_NOT_FOUND = -32601
    const val INVALID_PARAMS = -32602
    const val INTERNAL_ERROR = -32603

    /**
     * 处理一条 JSON-RPC 消息。
     *
     * @param raw 客户端发来的 JSON 文本（一个对象，或客户端可能批量发数组）
     * @param dispatch 实际的方法实现；返回 null 表示"这个方法不存在"
     * @return 响应 JSON 文本；**返回 null 表示不需要回**（例如通知）
     */
    fun handle(raw: String, dispatch: (method: String, params: JSONObject?) -> JSONObject?): String? {
        val request = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return errorEnvelope(null, PARSE_ERROR, "invalid JSON")
        }

        val id = request.opt("id")
        val method = request.optString("method", "")

        /* 没有 method：不是合法的 JSON-RPC 请求 */
        if (method.isBlank()) {
            return errorEnvelope(id, INVALID_REQUEST, "missing method")
        }

        /*
         * ⚠️ **通知（没有 id）不回响应** —— JSON-RPC 2.0 的硬规矩。
         * MCP 客户端发 `notifications/initialized` 之后期待的是"没有任何回复"，
         * 回一个空对象会被当成错误帧。
         */
        if (!request.has("id")) {
            /* 仍然要执行（通知可能有副作用），只是不回复 */
            runCatching { dispatch(method, request.optJSONObject("params")) }
            return null
        }

        val params = request.optJSONObject("params")
        val result = try {
            dispatch(method, params)
        } catch (e: Throwable) {
            return errorEnvelope(id, INTERNAL_ERROR, e.message ?: e.javaClass.simpleName)
        }

        if (result == null) {
            return errorEnvelope(id, METHOD_NOT_FOUND, "unknown method: $method")
        }
        return successEnvelope(id, result)
    }

    /** 成功响应：`{"jsonrpc":"2.0","id":...,"result":{...}}` */
    fun successEnvelope(id: Any?, result: JSONObject): String =
        JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id ?: JSONObject.NULL)
            put("result", result)
        }.toString()

    /** 错误响应：`{"jsonrpc":"2.0","id":...,"error":{"code":...,"message":"..."}}` */
    fun errorEnvelope(id: Any?, code: Int, message: String): String =
        JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id ?: JSONObject.NULL)
            put(
                "error",
                JSONObject().apply {
                    put("code", code)
                    put("message", message)
                },
            )
        }.toString()

    /**
     * `initialize` 的响应体。
     *
     * ⚠️ `capabilities` 里只声明 `tools` —— 声明了用不上的能力
     * （resources / prompts）会让客户端发来我们不会处理的方法。
     */
    fun initializeResult(
        /**
         * 给客户端的**使用指引**（MCP 协议的 `instructions` 字段）。
         *
         * ⚠️ 会拼进 AI 的上下文，**必须短**。内容由 [McpHelp.instructions] 生成。
         */
        instructions: String = "",
    ): JSONObject = JSONObject().apply {
        put("protocolVersion", PROTOCOL_VERSION)
        put(
            "capabilities",
            JSONObject().apply {
                put("tools", JSONObject())
            },
        )
        put(
            "serverInfo",
            JSONObject().apply {
                put("name", SERVER_NAME)
                put("version", SERVER_VERSION)
            },
        )
        if (instructions.isNotBlank()) put("instructions", instructions)
    }

    /**
     * 构造一个 tool 的描述。
     *
     * ⚠️ `inputSchema` 必须是**合法的 JSON Schema**，客户端会按它校验参数。
     * 空参数也要写 `{"type":"object","properties":{}}` —— 少了 `type` 有些客户端会报错。
     */
    fun tool(
        name: String,
        description: String,
        inputSchema: JSONObject = JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject())
        },
    ): JSONObject = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("inputSchema", inputSchema)
    }

    /** 构造 `tools/call` 的成功结果：`{"content":[{"type":"text","text":"..."}],"isError":false}` */
    fun callResult(text: String, isError: Boolean = false): JSONObject = JSONObject().apply {
        put(
            "content",
            org.json.JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", text)
                    },
                )
            },
        )
        put("isError", isError)
    }

    /** 构造一个"参数对象" schema（手写 properties 比反射简单可靠） */
    fun schema(vararg properties: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject =
        JSONObject().apply {
            put("type", "object")
            put(
                "properties",
                JSONObject().apply { properties.forEach { (k, v) -> put(k, v) } },
            )
            if (required.isNotEmpty()) {
                put("required", org.json.JSONArray(required))
            }
        }

    /** 一个字符串字段的 schema */
    fun stringProp(description: String, required: Boolean = false): JSONObject =
        JSONObject().apply {
            put("type", "string")
            put("description", description)
        }

    /** 一个整数字段 */
    fun intProp(description: String): JSONObject = JSONObject().apply {
        put("type", "integer")
        put("description", description)
    }

    /** 一个布尔字段 */
    fun boolProp(description: String): JSONObject = JSONObject().apply {
        put("type", "boolean")
        put("description", description)
    }
}
