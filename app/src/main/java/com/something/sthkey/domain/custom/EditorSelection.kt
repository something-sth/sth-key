package com.something.sthkey.domain.custom

import android.content.Context
import com.something.sthkey.core.prefs.AppPrefs
import org.json.JSONObject

/**
 * **自定义 Key 编辑器的「上次选中的组件」**（2026-12-19）。
 *
 * ============================================================
 * 为什么放在 [AppPrefs] 里，而不是配置里
 * ============================================================
 * 和悬浮窗设置（`OverlayLayouts`）是一个道理：
 * **这是"本机的使用状态"，不是配置内容** ——
 *
 * | 理由 | 说明 |
 * |---|---|
 * | 不随配置导出 | 换设备/导出包时不该带着"我上次点了哪个组件" |
 * | 组件 id 是本机的 | 换设备导入后组件 id 可能复用/重排，旧记录对不上 |
 * | 纯 UI 状态 | 它不影响渲染，只决定编辑器打开时"选中框"在哪 |
 *
 * 所以放在 [AppPrefs] → 配置包只打包配置对象，压根读不到这些字段，
 * 不需要在导出逻辑里写排除（与 `OverlayLayouts` 同一个做法）。
 *
 * ============================================================
 * 映射：**配置 id → 组件 id**
 * ============================================================
 * 用户说"每个自定义 key 配置都记录" —— 所以按 `configId` 分开存，
 * 一份配置选中 A、另一份选中 B 互不影响。
 *
 * ⚠️ 配置删除后要清记录（[forget]）—— 否则越攒越多。
 * 与 `OverlayLayouts.forget` / `pruneMissing` 同样处理。
 *
 * ⚠️ **选中的组件可能已经不存在了**（被删掉、被恢复默认）——
 * 读取方必须自己兜底（见 `CustomLayoutEditorScreen` 里的 `remember` 初值）。
 */
object EditorSelection {

    private const val TAG = "EditorSelection"

    /** 取得某份配置上次选中的组件 id；没有记录返回 null */
    fun get(context: Context, configId: String): String? = read(context)[configId]

    /** 记录：某份配置选中了哪个组件（传 null = 清掉这条） */
    fun set(context: Context, configId: String, componentId: String?) {
        val map = read(context).toMutableMap()
        if (componentId.isNullOrBlank()) {
            if (map.remove(configId) == null) return
        } else {
            map[configId] = componentId
        }
        write(context, map)
    }

    /** 配置被删除后清掉它的记录 */
    fun forget(context: Context, configId: String) {
        set(context, configId, null)
    }

    /** 清掉**已不存在**的配置的记录（避免本地越攒越多） */
    fun pruneMissing(context: Context, existingConfigIds: Set<String>) {
        val map = read(context)
        val kept = map.filterKeys { it in existingConfigIds }
        if (kept.size != map.size) write(context, kept)
    }

    /* ---------------- 存取（与 OverlayLayouts 同一套做法） ---------------- */

    private fun read(context: Context): Map<String, String> {
        val raw = AppPrefs.get(context).editorSelectedComponentsJson ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    val value = json.optString(key)
                    if (value.isNotBlank()) put(key, value)
                }
            }
        } catch (_: Exception) {
            /* ⚠️ 坏 JSON 不抛 —— 当作没有记录（最差是"回到默认选中第一个组件"） */
            emptyMap()
        }
    }

    private fun write(context: Context, map: Map<String, String>) {
        val json = JSONObject().apply {
            map.forEach { (k, v) -> put(k, v) }
        }
        AppPrefs.get(context).editorSelectedComponentsJson = json.toString()
    }
}
