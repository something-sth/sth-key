package com.something.sthkey.mcp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MCP 的 JSON-RPC 2.0 信封（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 为什么值得单测
 * ============================================================
 * MCP 客户端（Claude Desktop / Cursor 等）**对协议格式很挑**：
 * - 通知（无 id）回了响应，客户端会报错
 * - 错误码不对，客户端会当成"连接失败"而不重试
 * - 这些在真机上只能"连不上"，看不出是哪个字段错了
 *
 * 而 [McpProtocol.handle] 是纯函数 —— 输入字符串、输出字符串。
 */
class McpProtocolTest {

    /** 一个最小 dispatch：回显方法名 */
    private fun echo(method: String, params: JSONObject?): JSONObject? =
        if (method.startsWith("test/")) {
            JSONObject().apply { put("method", method) }
        } else {
            null
        }

    @Test
    fun `正常请求得到 success envelope`() {
        val resp = McpProtocol.handle("""{"jsonrpc":"2.0","id":1,"method":"test/hello"}""") { m, p -> echo(m, p) }
        assertNotNull(resp)
        val json = JSONObject(resp!!)
        assertEquals("2.0", json.getString("jsonrpc"))
        assertEquals(1, json.getInt("id"))
        assertEquals("test/hello", json.getJSONObject("result").getString("method"))
    }

    @Test
    fun `通知（没有 id）不返回响应`() {
        /*
         * ⚠️ JSON-RPC 2.0 的硬规矩：没有 id 就是通知，**不回任何东西**。
         * MCP 的 `notifications/initialized` 正是这种 —— 回一个帧会让客户端解析出错。
         */
        val resp = McpProtocol.handle(
            """{"jsonrpc":"2.0","method":"notifications/initialized"}""",
        ) { m, p -> echo(m, p) }
        assertNull("通知不该有响应", resp)
    }

    @Test
    fun `未知方法回 -32601`() {
        val resp = McpProtocol.handle("""{"jsonrpc":"2.0","id":2,"method":"test/nope"}""") { m, p ->
            echo(m, p).takeIf { m == "test/hello" }
        }
        val json = JSONObject(resp!!)
        assertEquals(-32601, json.getJSONObject("error").getInt("code"))
    }

    @Test
    fun `坏 JSON 回 -32700`() {
        val resp = McpProtocol.handle("{ 不是 json") { _, _ -> null }
        val json = JSONObject(resp!!)
        assertEquals(-32700, json.getJSONObject("error").getInt("code"))
        /* 没有 id 时错误响应里 id 应为 null */
        assertTrue(json.isNull("id"))
    }

    @Test
    fun `缺少 method 回 -32600`() {
        val resp = McpProtocol.handle("""{"jsonrpc":"2.0","id":3}""") { _, _ -> null }
        val json = JSONObject(resp!!)
        assertEquals(-32600, json.getJSONObject("error").getInt("code"))
    }

    @Test
    fun `dispatch 抛异常时不崩、回 -32603`() {
        val resp = McpProtocol.handle("""{"jsonrpc":"2.0","id":4,"method":"test/boom"}""") { _, _ ->
            error("不要慌")
        }
        val json = JSONObject(resp!!)
        assertEquals(-32603, json.getJSONObject("error").getInt("code"))
        assertTrue(json.getJSONObject("error").getString("message").contains("不要慌"))
    }

    @Test
    fun `initialize 响应带 protocolVersion 与 tools 能力`() {
        val result = McpProtocol.initializeResult()
        assertEquals(McpProtocol.PROTOCOL_VERSION, result.getString("protocolVersion"))
        assertTrue(result.getJSONObject("capabilities").has("tools"))
        assertEquals(McpProtocol.SERVER_NAME, result.getJSONObject("serverInfo").getString("name"))
    }

    @Test
    fun `tool 描述的 inputSchema 是合法对象`() {
        val tool = McpProtocol.tool("foo", "desc")
        assertEquals("foo", tool.getString("name"))
        val schema = tool.getJSONObject("inputSchema")
        assertEquals("object", schema.getString("type"))
        assertTrue(schema.has("properties"))
    }

    @Test
    fun `带参数 schema 的 properties 与 required`() {
        val schema = McpProtocol.schema(
            "id" to McpProtocol.stringProp("配置 id"),
            "n" to McpProtocol.intProp("数量"),
            required = listOf("id"),
        )
        assertEquals("string", schema.getJSONObject("properties").getJSONObject("id").getString("type"))
        assertEquals("integer", schema.getJSONObject("properties").getJSONObject("n").getString("type"))
        assertEquals("id", schema.getJSONArray("required").getString(0))
    }

    @Test
    fun `callResult 的 content 是 text 数组`() {
        val r = McpProtocol.callResult("hello")
        assertEquals("text", r.getJSONArray("content").getJSONObject(0).getString("type"))
        assertEquals("hello", r.getJSONArray("content").getJSONObject(0).getString("text"))
        assertEquals(false, r.getBoolean("isError"))
    }

    @Test
    fun `错误结果标记 isError`() {
        val r = McpProtocol.callResult("炸了", isError = true)
        assertTrue(r.getBoolean("isError"))
    }

    @Test
    fun `id 是字符串时也原样带回`() {
        val resp = McpProtocol.handle("""{"jsonrpc":"2.0","id":"abc-1","method":"test/x"}""") { m, p -> echo(m, p) }
        val json = JSONObject(resp!!)
        assertEquals("abc-1", json.getString("id"))
    }

    @Test
    fun `initialize 能带 instructions 指引`() {
        val result = McpProtocol.initializeResult(instructions = "请先看 /help")
        assertEquals("请先看 /help", result.getString("instructions"))
    }

    @Test
    fun `instructions 为空时不写这个字段`() {
        val result = McpProtocol.initializeResult(instructions = "")
        assertTrue("空指引不该写进去", !result.has("instructions"))
    }
}
