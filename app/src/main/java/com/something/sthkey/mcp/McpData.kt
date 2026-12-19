package com.something.sthkey.mcp

import android.content.Context
import com.something.sthkey.capture.OverlayService
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.log.LogLevel
import com.something.sthkey.data.config.ConfigStore
import com.something.sthkey.data.config.JsonConfigCodec
import com.something.sthkey.domain.keys.KeyCodes
import com.something.sthkey.domain.keys.KeyIds
import com.something.sthkey.domain.overlay.OverlayLayouts
import com.something.sthkey.domain.style.OverlayStyleRegistry
import com.something.sthkey.domain.style.StyleId
import org.json.JSONArray
import org.json.JSONObject

/**
 * **MCP 的数据层访问**（2026-12-19）。
 *
 * ============================================================
 * ⚠️ 这里**不碰 `MainViewModel`**，直接调 store
 * ============================================================
 * MCP 服务跑在**后台线程**，而 `MainViewModel` 是绑在 Activity 上的、
 * 带着 Compose 状态的。在后台线程调它有两个问题：
 * 1. 它可能还没初始化（Activity 还没建）；
 * 2. 它改完 `configVersion` 之类的 State 不会自动回到主线程。
 *
 * 所以这里走 `ConfigStore` / `OverlayLayouts` 这些**进程级单例** ——
 * 它们本来也是唯一的真源（ViewModel 只是它们的缓存视图）。
 *
 * ⚠️ 写操作后要**通知界面重读**（`ConfigVersion`）。
 * 但界面刷新是 ViewModel 的事；这里通过 [onDataChanged] 回调通知，
 * 由 server 注册的监听器转发（见 `McpServerState`）。**这是可选的** ——
 * 数据已经写进去了，界面下次重组会读到。不回调也不会坏。
 */
internal object McpData {

    /** 数据变化回调（由 `McpServerState` 在启动时注册，用来让界面刷新） */
    var onDataChanged: (() -> Unit)? = null

    /**
     * **工具参数校验失败**（2026-12-19）。
     *
     * ⚠️ 测试报告第 3 节：之前「失败：缺少 name」这种是用正常结果 + 文本返回的，
     * `isError` 是 `false` —— 客户端会当成**成功**。
     *
     * 所有"输入不合法 / 找不到对象 / 操作被拒"都改抛这个，
     * 由 [McpTools] 统一转成 `isError = true`。
     */
    class ToolFailure(message: String) : Exception(message)

    private fun store(context: Context): ConfigStore = ConfigStore.get(context)

    /**
     * 取一个**必填的字符串**参数。
     *
     * ⚠️ 测试报告第 1 节：`update_config {name: 123}` 会变成名字 "123" ——
     * `optString` 把 JSON 数字自动转成了字符串。这里严格要求是 string 类型。
     *
     * ⚠️ 空串也要拒绝（`create_config` 原本就拒，`update_config` 没拒 —— 两边不一致）。
     */
    private fun requireString(args: JSONObject, key: String): String {
        if (!args.has(key)) throw ToolFailure("缺少参数 $key")
        val raw = args.opt(key)
        if (raw !is String) {
            throw ToolFailure("参数 $key 必须是字符串，收到的是 ${raw?.javaClass?.simpleName ?: "null"}")
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw ToolFailure("参数 $key 不能为空")
        return trimmed
    }

    /**
     * 取一个**可选**字符串参数；没传返回 null。
     *
     * ⚠️ 用 `has()` 区分"没传"和"传了空串" ——
     * `optString` 对没传的返回空串，直接赋值会把原值抹掉。
     */
    private fun optionalString(args: JSONObject, key: String): String? {
        if (!args.has(key)) return null
        val raw = args.opt(key)
        if (raw !is String) {
            throw ToolFailure("参数 $key 必须是字符串，收到的是 ${raw?.javaClass?.simpleName ?: "null"}")
        }
        return raw
    }

    /**
     * 取一个**必填的布尔**参数。
     *
     * ⚠️ 测试报告第 2 节：`enabled: "true"`（字符串）被 `optBoolean` 当成 true。
     * 这里只认真正的 boolean —— 避免客户端传错类型却静默生效。
     */
    private fun requireBoolean(args: JSONObject, key: String): Boolean {
        if (!args.has(key)) throw ToolFailure("缺少参数 $key")
        val raw = args.opt(key)
        if (raw !is Boolean) {
            throw ToolFailure("参数 $key 必须是布尔值（true/false），收到的是 ${raw?.javaClass?.simpleName ?: "null"}")
        }
        return raw
    }

    fun configCount(context: Context): Int = store(context).all().size

    fun enabledConfigIds(context: Context): Set<String> = OverlayLayouts.enabledIds(context)

    /**
     * 日志文本。
     *
     * ⚠️ `minLevel` 认不出时**当作不过滤**（而不是报错）——
     * AI 可能传 "INFO" / "info" / "warn"，都容忍。
     */
    fun logcatText(limit: Int, query: String, minLevel: String): String {
        val level = when (minLevel.trim().lowercase()) {
            "debug", "d" -> LogLevel.DEBUG
            "info", "i" -> LogLevel.INFO
            "warn", "w", "warning" -> LogLevel.WARN
            "error", "e" -> LogLevel.ERROR
            else -> null
        }
        val records = AppLog.recent(
            limit = limit.coerceIn(1, 2000),
            minLevel = level,
            query = query,
        )
        if (records.isEmpty()) return "（没有日志）"
        return records.joinToString("\n") { it.toLine() }
    }

    fun configListText(context: Context): String {
        val configs = store(context).all()
        if (configs.isEmpty()) return "（没有配置）"
        return buildString {
            configs.forEach { config ->
                append("- ${config.name}")
                append("（id=${config.id}")
                append("，样式=${config.styleId}")
                if (config.description.isNotBlank()) append("，描述=${config.description}")
                append("）")
                appendLine()
            }
        }.trim()
    }

    fun configDetailText(context: Context, id: String): String {
        if (id.isBlank()) throw ToolFailure("缺少参数 id")
        val config = store(context).find(id) ?: throw ToolFailure("找不到 id=$id 的配置")
        return buildString {
            appendLine("名称：${config.name}")
            appendLine("id：${config.id}")
            appendLine("描述：${config.description.ifBlank { "（无）" }}")
            appendLine("样式：${config.styleId}")
            appendLine("内置：${if (config.builtIn) "是" else "否"}")
            /*
             * ⚠️ 测试报告第 2 条：custom_key 样式下还显示「键位映射：8 个」，
             * 那个数字是旧的 keystrokes 遗留、对自定义布局不适用 ——
             * 自定义 Key 的"键"是**组件**，不是键位映射。
             */
            if (config.styleId == StyleId.CUSTOM_KEY) {
                appendLine("组件数：${config.custom.components.size} 个")
            } else {
                appendLine("键位映射：${config.keyMappings.size} 个")
            }
        }.trim()
    }

    fun createConfig(context: Context, args: JSONObject): String {
        val name = requireString(args, "name")
        val description = optionalString(args, "description") ?: ""
        val requestedStyle = optionalString(args, "styleId")?.trim().orEmpty()
        val knownStyles = OverlayStyleRegistry.all().map { it.id }.toSet()

        /*
         * ⚠️ 测试报告第 4 节：不存在的 styleId 会静默回落。
         * 这里**明确拒绝**并列出可用样式 —— 静默回退会让调用方以为样式生效了。
         */
        val styleId = if (requestedStyle.isNotEmpty() && requestedStyle !in knownStyles) {
            throw ToolFailure(
                "styleId「$requestedStyle」不存在。可用：${knownStyles.sorted().joinToString("、")}",
            )
        } else {
            requestedStyle.ifEmpty { "standard" }
        }

        val created = store(context).create(name, description, styleId)
        onDataChanged?.invoke()
        return "已创建配置「${created.name}」（id=${created.id}，样式=${created.styleId}）"
    }

    fun updateConfig(context: Context, args: JSONObject): String {
        val id = requireString(args, "id").let { it.trim() }
        val newName = optionalString(args, "name")
        val newDescription = optionalString(args, "description")

        /*
         * ⚠️ 测试报告第 1 节：只传 id 时返回成功但啥也没改。
         * 明确要求至少给一个可改字段。
         */
        if (newName == null && newDescription == null) {
            throw ToolFailure("没有可修改的字段：至少传 name 或 description 之一（或改用 set_config_json）")
        }
        if (newName != null && newName.trim().isEmpty()) {
            throw ToolFailure("参数 name 不能为空")
        }

        val updated = store(context).updateById(id) { config ->
            config.copy(
                name = newName?.trim() ?: config.name,
                description = newDescription ?: config.description,
            )
        } ?: throw ToolFailure("找不到 id=$id 的配置")
        if (id in OverlayLayouts.enabledIds(context)) {
            OverlayService.refresh(context)
        }
        onDataChanged?.invoke()
        return "已更新配置「${updated.name}」（id=$id）"
    }

    fun deleteConfig(context: Context, args: JSONObject): String {
        val id = requireString(args, "id").trim()
        val target = store(context).find(id) ?: throw ToolFailure("找不到 id=$id 的配置")
        if (target.builtIn) throw ToolFailure("内置配置不可删（${target.name}）")
        val ok = store(context).delete(id)
        if (!ok) throw ToolFailure("删除失败（id=$id）")
        /*
         * ⚠️ 删配置后要**清掉它的悬浮窗开关**，否则会留下孤儿记录 ——
         * 与 `MainViewModel.deleteConfig` 里那段 `pruneMissing` 是同一个道理。
         */
        val existing = store(context).all().map { it.id }.toSet()
        OverlayLayouts.pruneMissing(context, existing)
        onDataChanged?.invoke()
        return "已删除配置（id=$id）"
    }

    fun overlayListText(context: Context): String {
        val enabled = OverlayLayouts.enabledIds(context)
        val configs = store(context).all()
        if (configs.isEmpty()) return "（没有配置）"
        return buildString {
            configs.forEach { config ->
                val on = config.id in enabled
                appendLine("- ${config.name}（id=${config.id}）：${if (on) "开启" else "关闭"}")
            }
        }.trim()
    }

    fun setOverlayEnabled(context: Context, args: JSONObject): String {
        val id = requireString(args, "id").trim()
        val enabled = requireBoolean(args, "enabled")
        if (store(context).find(id) == null) throw ToolFailure("找不到 id=$id 的配置")
        val current = OverlayLayouts.enabledIds(context)
        val next = if (enabled) current + id else current - id
        OverlayLayouts.setEnabledIds(context, next)

        /*
         * ⚠️⚠️ **开悬浮窗时：服务没在跑就把它启动起来；在跑就 refresh**
         * （2026-12-19 第二次测试报告 + 用户实测）。
         * ============================================================
         * 之前只调 `refresh` —— 而 `refresh` 在服务**未运行**时直接返回
         * （`if (!isRunning()) return`），于是：
         *
         * > "后端开启悬浮窗需要先手动在软件启动一个任意悬浮窗，
         * >  才能在后端操作悬浮窗，否则后端直接开启悬浮窗，服务无法启动"
         *
         * 用户说得完全准确。`refresh` 的语义是"**已经跑着**的服务，
         * 重读开关集合重建窗口"，它不负责从零启动服务。
         *
         * 所以这里分开：
         * - 要**开启**且服务没跑 → `OverlayService.start()`（从零启动）
         * - 其它情况（关闭、或服务已在跑） → `OverlayService.refresh()`
         *
         * ⚠️ 关闭时**不乱 start**：没有窗口要开，起服务反而会无关地拉起一个
         * 前台服务。
         */
        if (enabled && !OverlayService.isRunning()) {
            OverlayService.start(context)
        } else {
            /*
             * ⚠️ 关闭时若服务还在跑（其它窗口还开着），`refresh` 让它重读
             * 开关集合、拆掉这一个窗口。若服务已经不在跑，`refresh` 里会
             * 自己判断后返回，无副作用。
             */
            OverlayService.refresh(context)
        }

        onDataChanged?.invoke()

        /*
         * ⚠️ **回读实际状态**再报告（测试报告第 121 条）：
         * 持久化写成功了不代表窗口真的起来了（可能没授悬浮窗权限、
         * 或服务不在跑）。趁早把差别告诉调用方，而不是只说"成功"。
         */
        val nowEnabled = OverlayLayouts.enabledIds(context)
        val persisted = id in nowEnabled
        val serviceRunning = OverlayService.isRunning()
        return buildString {
            append("已${if (enabled) "开启" else "关闭"}配置 id=$id 的悬浮窗。")
            append("持久化状态=${if (persisted) "开" else "关"}；")
            append("悬浮窗服务=${if (serviceRunning) "运行中" else "未运行"}")
            /*
             * ⚠️ `startForegroundService` 是**异步**的 —— 这里读到的
             * `isRunning()` 可能还是启动前的值。所以只说"已请求启动"，
             * 不把"未运行"当失败报（不然每次都会看到一句误导的提示）。
             */
            if (enabled && !serviceRunning) {
                append("（已请求启动悬浮窗服务；若长时间不出现，请检查悬浮窗权限）")
            }
        }
    }


    /* ============================================================
     * 配置内容 JSON 双向读写（2026-12-19，用户要求）
     * ============================================================
     * ⚠️⚠️ **写回必须是对同一份配置的原地修改，绝不能变成"新配置"**
     * ============================================================
     * 用户原话：
     * > "getconfig 提取的配置文件，回读时要对应好配置，不能作为新配置导入"
     *
     * 所以：
     * - `get_config_json` 返回的 JSON 里**带着 id**；
     * - `set_config_json` **以 id 为准**，`store.updateById(id) { decoded }` 原地替换，
     *   不碰列表长度、不新建条目；
     * - 如果 JSON 里的 id 与传参 id 不一致 → 直接拒绝（防"改 A 变成改 B"）。
     */

    /* ============================================================
     * 键位 ID 清单（2026-12-19）
     * ============================================================
     * ⚠️ 为什么必须给 AI 一份清单
     * ============================================================
     * 键位绑定存的是**明文 ID**（`KEY_A` / `GAMEPAD_A` / `JOYSTICK_LEFT_UP`），
     * 这是为了跨平台（Windows 端做自己的 ID→VK 表）。
     *
     * 但 AI **猜不出**命名的约定 —— 测试报告里 27 个键名全猜错：
     * - 它写 `KEY_ESCAPE`，实际是 `KEY_ESC`
     * - 它写 `KEY_DPAD_UP`，实际是 `KEY_UP`
     * - 它写 `KEY_NUMPAD_0`，实际是 `KEY_KP_0`
     *
     * 而且错的名字**会被静默跳过**（只打 logcat 警告），
     * 于是 AI 以为写成功了、用户以为键生效了 —— 但其实那个键不会亮。
     *
     * 所以这里提供 `get_key_ids`：一次把所有合法 ID 连**分类 + 显示名**列出来。
     */

    /**
     * 全部合法键位 ID（分组 + 显示名）。
     *
     * ⚠️ 分组按 ID 前缀推（`KEY_` / `GAMEPAD_` / `MOUSE_` / `JOYSTICK_`）——
     * `KeyIds` 的表是按代码顺序（字母→数字→功能键……）的自然阅读序排的，
     * 直接列出会让 AI 看不出规律。
     */
    fun keyIdsText(): String {
        val groups = linkedMapOf<String, MutableList<String>>()
        for (id in KeyIds.canonicalIds().sorted()) {
            val code = KeyIds.decode(id)
            val label = code?.let { runCatching { KeyCodes.displayName(it) }.getOrNull() }
            val prefix = when {
                id.startsWith("GAMEPAD_") -> "手柄键"
                id.startsWith("JOYSTICK_") -> "摇杆方向"
                id.startsWith("MOUSE_") -> "鼠标键"
                else -> "键盘键"
            }
            val line = if (label.isNullOrBlank() || label == id) id else "$id（$label）"
            groups.getOrPut(prefix) { mutableListOf() } += line
        }
        return buildString {
            appendLine("sth key 键位 ID 清单（全部合法值，直接写进 inputKeyCodes / keyMappings）")
            appendLine("⚠️ 不在此列的 ID 会被跳过（该键不会触发）")
            groups.forEach { (prefix, ids) ->
                appendLine()
                appendLine("$prefix（${ids.size} 个）：")
                appendLine(ids.joinToString("、"))
            }
        }.trim()
    }

    /**
     * 检查一段 JSON 里有没有**不认识的键位 ID**。
     *
     * ⚠️ 测试报告建议：`set_config_json` 遇到未知 key ID 要**报错**，
     * 而不是跳过 + logcat 警告（那样 AI 以为写成功）。
     *
     * 遍历 `keyMappings`（各样式）与 `custom.components[*].inputKeyCodes`，
     * 返回所有不认识的 ID（带位置）。
     */
    /**
     * 给一个写错的键位 ID 猜"最像的合法 ID"（编辑距离）。
     *
     * ⚠️ **只用于报错提示**，不做自动替换（2026-12-19）。
     * 自动换会带来"同一个键两种写法"的契约问题（ID 一旦发布不能改，
     * 而别名会让 Windows 端也要处理一遍）。
     *
     * 但报错里给一句"你是不是要 KEY_ESC？"能让 AI 一次改对，
     * 不必再"猜 → 被拒 → 再猜"来回好几轮（测试报告里试了 27 个）。
     */
    private fun suggestKeyIds(unknown: String): List<String> {
        val normalized = unknown.trim().uppercase()
        val ids = KeyIds.canonicalIds()

        /*
         * ⚠️⚠️ **先做"后缀匹配"，再用编辑距离**（2026-12-19 修）。
         * ============================================================
         * 纯编辑距离会把 `KEY_DPAD_UP` 猜成 `KEY_PAGE_UP`（距离 4），
         * 而正确答案 `KEY_UP` 距离 7 —— **猜错了**。
         *
         * 但人一眼就知道 "DPAD_UP 就是 UP"。所以按**共同的结尾部分**匹配：
         * `KEY_DPAD_UP` 的尾巴 `_UP` 对应 `KEY_UP` 的尾巴 `_UP`。
         * 同理 `KEY_NUMPAD_0` → `KEY_KP_0` 尾巴都是 `_0`。
         *
         * 取"后缀最长且**整个短 ID 都是后缀**"的那个 ——
         * 也就是最接近"裸名"的合法 ID。
         */
        fun suffixScore(id: String): Int {
            val a = normalized
            val b = id
            var n = 0
            while (n < a.length && n < b.length &&
                a[a.length - 1 - n] == b[b.length - 1 - n]
            ) n++
            return n
        }

        /*
         * ⚠️ 后缀至少 2 个字符（`_UP` / `_0` / `ESC` 这种才有区分度）。
         * 取**后缀最长**的第一个；后缀一样长时取**更短的 ID**
         * （`KEY_UP` 比 `KEY_PAGE_UP` 更可能是用户的意图）。
         *
         * ⚠️ 之前写了个 `score * 4 >= id.length * 3` 的过滤条件，
         * 结果对 `KEY_UP`（长 6、后缀 3）算出 12 >= 18 → 全被滤掉，
         * 连带所有候选都空 → 退回编辑距离 → 猜成 `KEY_PAGE_UP`。
         */
        /*
         * ⚠️ **返回候选列表，不只给一个**（2026-12-19）。
         * ============================================================
         * 后缀匹配有个坑：`KEY_DPAD_UP` 同时匹配到 `GAMEPAD_DPAD_UP`
         * （共享 `DPAD_UP`，得分更高）和 `KEY_UP`（共享 `_UP`，得分低）——
         * 只给最高分那个会猜成 `GAMEPAD_DPAD_UP`，而用户想写的是 `KEY_UP`。
         *
         * 所以取**前 3 个**候选，让 AI 自己判断该用哪个。
         */
        val suffixMatches = ids
            .map { it to suffixScore(it) }
            .filter { (_, score) -> score >= 2 }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { it.first.length },
            )
            .take(3)
            .map { it.first }
        if (suffixMatches.isNotEmpty()) return suffixMatches

        /* 后缀匹配不中 → 退回编辑距离（模糊纠错） */
        var best: String? = null
        var bestDist = Int.MAX_VALUE
        for (id in ids) {
            val d = editDistance(normalized, id)
            if (d < bestDist) {
                bestDist = d
                best = id
            }
        }
        val limit = if (normalized.length <= 8) 2 else 3
        return if (best != null && bestDist <= limit) listOf(best) else emptyList()
    }

    /** Levenshtein 编辑距离（纯函数，短字符串够用） */
    private fun editDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var cur = IntArray(n + 1)
        for (i in 1..m) {
            cur[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(
                    cur[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost,
                )
            }
            val t = prev
            prev = cur
            cur = t
        }
        return prev[n]
    }

    private fun findUnknownKeyIds(json: JSONObject): List<String> {
        val unknown = mutableListOf<String>()

        fun checkStringList(list: JSONArray?, where: String) {
            if (list == null) return
            for (i in 0 until list.length()) {
                val raw = list.optString(i)
                if (raw.isBlank()) continue
                if (KeyIds.decode(raw) == null) unknown += "$where[$i]=$raw"
            }
        }

        /* 普通样式的 keyMappings: {"slot": ["KEY_A", ...]} */
        val mappings = json.optJSONObject("keyMappings")
        if (mappings != null) {
            mappings.keys().forEach { slot ->
                val arr = mappings.optJSONArray(slot)
                checkStringList(arr, "keyMappings.$slot")
                /* 有些槽位存的是对象 { "keys": [...] }，先跳过 —— 见下面 custom */
            }
        }

        /* 自定义 Key 的组件：inputKeyCodes 是**嵌套数组**（每个方向一组键） */
        val comps = json.optJSONObject("custom")?.optJSONArray("components")
        if (comps != null) {
            for (i in 0 until comps.length()) {
                val item = comps.optJSONObject(i) ?: continue
                val where = "custom.components[$i]（${item.optString("id")}）"
                val nested = item.optJSONArray("inputKeyCodes")
                if (nested != null) {
                    for (g in 0 until nested.length()) {
                        val inner = nested.optJSONArray(g)
                        if (inner != null) {
                            checkStringList(inner, "$where.inputKeyCodes[$g]")
                        } else {
                            /* 也可能是单层数组（老格式） */
                            val single = nested.optString(g)
                            if (single.isNotBlank() && KeyIds.decode(single) == null) {
                                unknown += "$where.inputKeyCodes[$g]=$single"
                            }
                        }
                    }
                }
                /* cpsKeyCodes 也存键位 */
                checkStringList(item.optJSONArray("cpsKeyCodes"), "$where.cpsKeyCodes")
            }
        }

        return unknown
    }

    /**
     * 导出某份配置为「可编辑的 JSON 文本」。
     *
     * ⚠️ 用 `encodeForStorage`（含 id/name/description/builtIn），**不是**
     * `encode`（那是 `params.json` 的形状，会把 name/description 摘掉）。
     * 用户要的是"能读回来、能写回去"的完整对象。
     */
    fun configJsonText(context: Context, id: String): String {
        if (id.isBlank()) throw ToolFailure("缺少参数 id")
        val config = store(context).find(id) ?: throw ToolFailure("找不到 id=$id 的配置")
        return JsonConfigCodec.encodeForStorage(config).toString(2)
    }

    /**
     * 用一段 JSON 原地替换某份配置的内容。
     *
     * @param id 目标配置 id（**必须**）
     * @param jsonText 完整的配置 JSON（由 [configJsonText] 得到、被修改后传回）
     *
     * ⚠️ 处理顺序：解析 → 校验 id → 整体 decode（验证字段）→ 原地写回。
     * **任何一步失败都不改数据** —— 不能留下"改了一半"的配置。
     */
    fun setConfigJson(context: Context, id: String, jsonText: String): String {
        if (id.isBlank()) throw ToolFailure("缺少参数 id")
        if (jsonText.isBlank()) throw ToolFailure("缺少参数 json")

        val existing = store(context).find(id) ?: throw ToolFailure("找不到 id=$id 的配置")
        if (existing.builtIn) throw ToolFailure("内置配置不可修改（${existing.name}）")

        val parsed = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            throw ToolFailure("json 不是合法的 JSON 对象：${e.message}")
        }

        /*
         * ⚠️⚠️ **必须校验"这是一份完整的配置 JSON"，不能只靠 decode**
         * ============================================================
         * 测试报告问题 1：`set_config_json {json: "{}"}` 返回**成功**，
         * 而 `JsonConfigCodec.decode(JSONObject("{}"))` 会拿**默认值**
         * 填满所有字段 —— 于是整份配置被重置成 Default（名称、样式、组件全变）。
         *
         * → decode 之前加一道**结构校验**：缺关键字段就拒绝，别让默认值顶上。
         *
         * 必填：
         * - `id`：必须**存在且与目标一致**（之前允许"json 里没 id"，
         *   那正是"可能对不上配置"的入口 —— 现在强制要求）
         * - `styleId`：没有它 decode 会回落到默认样式（同样等于重置）
         *
         * ⚠️ 其它字段（colors/outline/scalePercent…）**故意不强制** ——
         * 它们有合理默认值，AI 只改几个字段时省略是允许的。
         * 但 `custom`（自定义 Key 的组件列表）**有它自己的结构要求**，
         * 在下面按样式单独校验。
         */
        if (!parsed.has("id")) {
            throw ToolFailure(
                "json 里缺少 id 字段 —— 请把 get_config_json 导出的完整 JSON 改完再传回来" +
                    "（只改局部字段是不允许的，那会被误当成新配置）",
            )
        }
        val jsonId = parsed.optString("id", "")
        if (jsonId != id) {
            throw ToolFailure("json 里的 id（$jsonId）与目标 id（$id）不一致；请传同一份配置的 JSON")
        }
        if (!parsed.has("styleId") || parsed.optString("styleId").isBlank()) {
            throw ToolFailure("json 里缺少 styleId 字段（否则会回落成默认样式）")
        }

        /*
         * ⚠️ 自定义 Key 的 `custom.components` 是数组 ——
         * 传了它就做一次基本形状校验：
         * - 必须是数组
         * - 每个元素必须是对象（有 id 与 type）
         *
         * 测试报告问题 4：组件缺 `style` 字段时服务端行为不一致 ——
         * 这个我们交给 decode 的组件工厂处理（它有默认值），
         * 这里只挡"结构完全不对"的情况，避免 decode 抛得莫名其妙。
         */
        val custom = parsed.optJSONObject("custom")
        if (custom != null && custom.has("components")) {
            val comps = custom.optJSONArray("components")
                ?: throw ToolFailure("custom.components 必须是数组")
            for (i in 0 until comps.length()) {
                val item = comps.optJSONObject(i)
                    ?: throw ToolFailure("custom.components[$i] 不是对象")
                if (item.optString("id").isBlank()) {
                    throw ToolFailure("custom.components[$i] 缺少 id")
                }
                if (item.optString("type").isBlank()) {
                    throw ToolFailure("custom.components[$i] 缺少 type（${item.optString("id")}）")
                }
            }
        }

        /*
         * ⚠️⚠️ **键位 ID 必须认识**（2026-12-19 测试报告）。
         * ============================================================
         * 之前 `decode` 遇到不认识的 ID 是**跳过 + logcat 警告** ——
         * AI 以为写成功了、用户以为键生效了，但那个键**永远不会亮**。
         *
         * 所以在这里挡一道：把不认识的 ID 全部列出来（带位置），直接拒绝。
         * 提示里给一句"用 get_key_ids 看全部合法 ID"。
         */
        val unknownKeyIds = findUnknownKeyIds(parsed)
        if (unknownKeyIds.isNotEmpty()) {
            /*
             * ⚠️ 给**位置 + 最接近的合法 ID**（"你是不是要 KEY_ESC？"）——
             * 测试报告里 AI 靠反复试探才把 27 个键名改对，有建议能一次改对。
             */
            val details = unknownKeyIds.take(10).joinToString("；") { entry ->
                val wrong = entry.substringAfterLast('=')
                val guesses = suggestKeyIds(wrong)
                if (guesses.isNotEmpty()) {
                    "$entry（是不是要 ${guesses.joinToString(" / ")}？）"
                } else {
                    entry
                }
            }
            throw ToolFailure(
                "有 ${unknownKeyIds.size} 个不认识的键位 ID（这些键不会触发）：" +
                    details +
                    (if (unknownKeyIds.size > 10) " …" else "") +
                    "。请调用 get_key_ids 查看全部合法 ID。",
            )
        }

        /*
         * ⚠️ 用 `decode` 校验**每个字段**：它是唯一知道所有合法取值范围的地方。
         * 解不开就说明 JSON 里有非法值 —— 不能写进存储（写进去后界面会读出怪值）。
         */
        val decoded = try {
            JsonConfigCodec.decode(parsed)
        } catch (e: Exception) {
            throw ToolFailure("json 解不开（字段非法？）：${e.message ?: e.javaClass.simpleName}")
        }

        /*
         * ⚠️ **原地替换**，保持 id 与列表位置不变：
         * - `updateById` 只改这一条；
         * - 不新建条目（"不能作为新配置导入"）。
         */
        /*
         * ⚠️ transform 收到的是**旧配置**、要返回**新配置**。
         * 这里直接返回 `decoded`（parse 出来的那份）—— 但**把 id 强制对齐到目标**，
         * 确保不会改错条目（用户最关心的就是"不能变新配置"）。
         */
        val written = store(context).updateById(id) {
            decoded.copy(id = id)
        } ?: throw ToolFailure("找不到 id=$id 的配置")

        /*
         * ⚠️ 如果这份配置的**悬浮窗正开着**，要让它刷新 ——
         * 否则窗口里还是旧内容（"改了配置但屏幕没变"，用户会以为没生效）。
         *
         * ⚠️ 只在该配置开着时才 refresh：不然编辑一份没开的配置
         * 会让屏幕上其它窗口闪一下（与 `MainViewModel.refreshOverlayIfEnabled`
         * 同一个理由）。
         */
        if (id in OverlayLayouts.enabledIds(context)) {
            OverlayService.refresh(context)
        }

        onDataChanged?.invoke()
        return "已写入配置「${written.name}」的内容（id=$id，样式=${written.styleId}）"
    }
}
