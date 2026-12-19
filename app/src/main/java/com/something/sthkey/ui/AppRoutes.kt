package com.something.sthkey.ui

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * **miuix-nav 的强类型路由**（2026-12-19 引入）。
 *
 * ============================================================
 * ⚠️ 从 `SubRoutes`（字符串路由）改过来
 * ============================================================
 * miuix-nav 的 `NavDisplay` 用 **`@Serializable` 的 `NavKey`** 当路由 ——
 * 不再有 `"config_editor/{configId}"` 这种字符串模板，参数是 data class 的字段。
 *
 * | 旧（navigation-compose） | 新（miuix-nav） |
 * |---|---|
 * | `const val CONFIG_EDITOR = "config_editor"` | `data class ConfigEditor(val configId: String)` |
 * | `SubRoutes.configEditor(id)` | `Route.ConfigEditor(id)` |
 * | `composable("config_editor/{configId}") { entry -> entry.arguments... }` | `entry<Route.ConfigEditor> { it.configId }` |
 * | `navController.navigate(route)` | `backStack.add(Route.X)` |
 * | `navController.popBackStack()` | `backStack.removeLastOrNull()` |
 *
 * ⚠️ **必须 `@Serializable`**（硬性要求，不是可选的）：
 * `rememberNavBackStack` 用 kotlinx.serialization 保存/恢复返回栈；
 * 路由类型没标注解时，**首次组合就抛 `SerializationException`**。
 *
 * ⚠️ 用 **`data object` / `data class`** 而不是 `object` / 普通 `class`：
 * 可保存状态槽位以路由的 `toString()` 为键（见官方文档"条目状态与 contentKey"）——
 * 保留默认 `toString()` 的类能通过运行时检查，但**进程死亡后会解析出新字符串**，
 * 那个条目的 `rememberSaveable` 状态会被静默重置。
 *
 * ⚠️ **一级页面（主页/配置/设置）依然是 `HorizontalPager` 的三页**，
 * 不是路由 —— 它们共用 [Main]。见 `TopDestination` 的说明。
 */
@Serializable
sealed interface Route : NavKey {

    /**
     * **一级页面宿主**（里面是一个 `HorizontalPager` 三页）。
     *
     * ⚠️ 它要和二级页面**共存于同一个返回栈**：这样从「设置 → 调试」再返回时，
     * pager 停在原来那一页（`PagerState` 走 `rememberSaveable`）。
     */
    @Serializable
    data object Main : Route

    @Serializable
    data object Debug : Route

    @Serializable
    data object About : Route

    @Serializable
    data object Theme : Route

    @Serializable
    data object CaptureMode : Route

    /**
     * 说明文档（「疑难杂症」栏里点进来）；以前是 `doc/{docId}`。
     */
    @Serializable
    data class Doc(val docId: String) : Route

    /** 配置编辑页；以前是 `config_editor/{configId}` */
    @Serializable
    data class ConfigEditor(val configId: String) : Route

    /** 自定义 Key 图形化编辑器；以前是 `custom_editor/{configId}` */
    @Serializable
    data class CustomEditor(val configId: String) : Route

    /** 配置组合详情页；以前是 `group_detail/{groupId}` */
    @Serializable
    data class GroupDetail(val groupId: String) : Route
}
