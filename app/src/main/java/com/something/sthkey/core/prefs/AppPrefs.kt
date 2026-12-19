package com.something.sthkey.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.something.sthkey.data.config.ExportMethod
import com.something.sthkey.data.fps.FpsMonitor
import com.something.sthkey.domain.capture.KeyMode
import com.something.sthkey.ui.EditMode
import com.something.sthkey.ui.EditorPanelSide


/**
 * 编辑器画布的**预设底色**。
 *
 * ============================================================
 * ⚠️ 为什么不做"自定义任意色值"
 * ============================================================
 * 用户的原话:
 *
 * > 我觉得可以**换个组件**来写，**不搞自定义色值画布**了，只搞那几个预设，
 * > 但是不是用 button 写，而是**分段按钮**，这样也**更方便存储**吧
 *
 * ⚠️ 他说的两个理由都成立:
 *
 * | 理由 | 说明 |
 * |---|---|
 * | 分段按钮 | 一眼看出有哪几档、当前选中哪一档；输入框那套（校验、错误提示、失焦提交）都不需要了 |
 * | 更方便存储 | 存 **id** 而不是色值 —— 以后微调某个预设的颜色，老用户选的还是那一项 |
 *
 * ⚠️ 而"任意色值"本来也没什么必要:这个设置的目的只有一个 ——
 * **让白色描边这类浅色内容看得清**。四档足够覆盖"浅 / 中 / 深"。
 *
 * ⚠️ 四档的**亮度是拉开**的（白 → 浅灰 → 深灰 → 黑），
 * 因为它的用途就是"换个对比度看内容"，中间档太接近就没意义。
 *
 * ⚠️ **必须是不透明色**:半透明底色会让网格线混上来，
 * 而"看描边粗细"需要一块干净的底。
 */
enum class CanvasColorPreset(
    /** 存进偏好的值。⚠️ **不要改**，改了等于把老用户的设置弄丢 */
    val id: String,
    /** 分段按钮上的字 */
    val label: String,
    val argb: Int,
) {
    WHITE("white", "白", 0xFFFFFFFF.toInt()),
    LIGHT_GRAY("light_gray", "浅灰", 0xFFE8E8E8.toInt()),
    DARK_GRAY("dark_gray", "深灰", 0xFF303030.toInt()),
    BLACK("black", "黑", 0xFF000000.toInt()),
    ;

    companion object {
        /** 默认 = 白（与"画布原本就是白的"一致，老用户看不出变化）。 */
        val DEFAULT = WHITE

        /**
         * 从偏好的**原始值**里认出是哪一个预设。
         *
         * ============================================================
         * ⚠️⚠️ 为什么要吃 `Any?` 而不是 `String?`
         * ============================================================
         * 上一版这个键上存的是 **ARGB 整数**，这一版存 **id 字符串** ——
         * 同一个键。升级上来的用户读到的就是那个 Int。
         *
         * ⚠️ 直接 `getString` 会抛 `ClassCastException`；只认字符串的话
         * 老用户会**突然被重置成白色**（正是用户抱怨过的那个现象）。
         *
         * 所以按**运行时类型**分流:
         *
         * | 存的是什么 | 处理 |
         * |---|---|
         * | `String`（当前格式） | 按 [id] 找；认不出来 → [DEFAULT] |
         * | `Int`（上一版的 ARGB） | 找**色值相同**的预设；找不到 → [DEFAULT] |
         * | 什么都没有 / 别的类型 | [DEFAULT] |
         *
         * ⚠️ 旧色值找不到同样色值的预设时**回退默认**、而不是"保留那个色值":
         * 那样界面上会出现"四档都没选中"的状态，比回退更让人困惑。
         */
        fun fromStored(raw: Any?): CanvasColorPreset = when (raw) {
            is String -> entries.firstOrNull { it.id == raw } ?: DEFAULT
            is Int -> entries.firstOrNull { it.argb == raw } ?: DEFAULT
            else -> DEFAULT
        }
    }
}

/**
 * 轻量设置存储（键值型，非配置数据）。
 *
 * 这里只放"应用级开关"，不放按键配置本身：
 * 配置数据以后是 zip 压缩包 + 目录式存储（见 domain/config 的说明），
 * 两者的生命周期不同，混在一起会导致迁移困难。
 */
class AppPrefs private constructor(context: Context) {

    /** 只用于"首次启动的默认值"判断（平板默认侧边栏），不持有 Activity */
    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /*
     * ============================================================
     * 采集模式
     *
     * 注意：这里保存的是用户**选择**的模式（可能为"自动"），
     * 与运行时**实际生效**的模式不是一回事——后者由采集层解析后回报。
     * ============================================================
     */

    var keyMode: KeyMode
        get() = KeyMode.fromId(prefs.getString(KEY_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_MODE, value.id).apply()
        }

    /*
     * ============================================================
     * SetupScreen
     * ============================================================
     */

    /**
     * 用户是否**真的把引导走完了**（权限齐全，点了「进入应用」）。
     *
     * ============================================================
     * ⚠️⚠️ 它**不表示**"用户点过「暂不授权」"
     * ============================================================
     * 用户的原话:
     *
     * > 我建议不要用户进入一次之后就一直放行，**跳过授权只是本次的跳过授权**，
     * > **下次进入应该仍然再次校验**
     *
     * ⚠️ 所以「跳过」**不写这个标记** —— 它只让用户**这一次**进主界面，
     * 下次启动仍然会走一遍校验（见 `SetupScreen` 里两个按钮的注释）。
     *
     * ⚠️ 只有一个地方写 `true`:`SetupScreen` 的「进入应用」按钮
     * （那个按钮只在 `allReady` 时可点）。
     */
    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SETUP_COMPLETED, value).apply()
        }

    /**
     * 已经确认过的"更新公告"版本号。
     *
     * 存的是当时的 `BuildConfig.VERSION_NAME`：与当前版本不一致
     * （或从未确认过）时才弹公告。因此换版本号即弹新公告，
     * 不需要额外的开关，也不会因为忘记改某个常量而漏弹。
     */
    var announcementVersion: String?
        get() = prefs.getString(KEY_ANNOUNCEMENT_VERSION, null)
        set(value) {
            prefs.edit().putString(KEY_ANNOUNCEMENT_VERSION, value).apply()
        }

    /*
     * ============================================================
     * 检查更新
     * ============================================================
     * 三个值都只在本机生效：
     * - 自动检查开关（默认开）
     * - 上次**成功**检查的时间（用来做 24h 冷却，避免每次启动都请求）
     * - 用户点了「以后再说」的版本名（同一个版本不再自动弹，手动检查仍会弹）
     */
    var updateAutoCheck: Boolean
        get() = prefs.getBoolean(KEY_UPDATE_AUTO_CHECK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_UPDATE_AUTO_CHECK, value).apply()
        }

    var updateLastCheckAt: Long
        get() = prefs.getLong(KEY_UPDATE_LAST_CHECK_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_UPDATE_LAST_CHECK_AT, value).apply()
        }

    var updateSkippedVersion: String?
        get() = prefs.getString(KEY_UPDATE_SKIPPED_VERSION, null)
        set(value) {
            prefs.edit().putString(KEY_UPDATE_SKIPPED_VERSION, value).apply()
        }

    /**
     * **调试用**：把检查更新的数据源换成一个自定义 URL（空 = 用默认的 jsDelivr/GitHub）。
     *
     * 为什么要这个：检查更新的正确性依赖"远端返回值"，而远端我们改不了。
     * 调试时把本机起的 HTTP 服务（模拟器里是 `http://10.0.2.2:端口/...`）填进来，
     * 就能稳定地构造"有新版本 / 没新版 / 坏 JSON / 超时 / 404"这些场景。
     * 只在 debug 包里通过 `run-as` 改 prefs 使用，正式包没有入口。
     */
    var updateManifestUrlOverride: String?
        get() = prefs.getString(KEY_UPDATE_MANIFEST_OVERRIDE, null)
        set(value) {
            prefs.edit().putString(KEY_UPDATE_MANIFEST_OVERRIDE, value).apply()
        }

    /*
     * ============================================================
     * MCP 服务（2026-12-19）
     * ============================================================
     * 端口 + 三个独立开关。
     *
     * ⚠️ 三个开关**默认全关**：AI 在用户明确同意前不该能改配置 / 操作悬浮窗。
     * ⚠️ 日志（get_logcat）**不在任何开关下** —— 详见 McpTools。
     */
    var mcpPort: Int
        get() = prefs.getInt(KEY_MCP_PORT, 18234)
        set(value) {
            prefs.edit().putInt(KEY_MCP_PORT, value).apply()
        }

    var mcpAllowConfig: Boolean
        get() = prefs.getBoolean(KEY_MCP_ALLOW_CONFIG, false)
        set(value) {
            prefs.edit().putBoolean(KEY_MCP_ALLOW_CONFIG, value).apply()
        }

    var mcpAllowOverlay: Boolean
        get() = prefs.getBoolean(KEY_MCP_ALLOW_OVERLAY, false)
        set(value) {
            prefs.edit().putBoolean(KEY_MCP_ALLOW_OVERLAY, value).apply()
        }

    var mcpAllowSettings: Boolean
        get() = prefs.getBoolean(KEY_MCP_ALLOW_SETTINGS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_MCP_ALLOW_SETTINGS, value).apply()
        }

    /*
     * ============================================================
     * 自定义 Key 编辑器：上次选中的组件（2026-12-19）
     * ============================================================
     * JSON 映射 `配置 id → 组件 id`。
     *
     * ⚠️ 放在这里（本机）而不是配置里 —— 与悬浮窗设置同一个道理：
     * 它是使用状态、不随配置导出。详见 `EditorSelection` 的说明。
     */
    var editorSelectedComponentsJson: String?
        get() = prefs.getString(KEY_EDITOR_SELECTED_COMPONENTS, null)
        set(value) {
            prefs.edit().putString(KEY_EDITOR_SELECTED_COMPONENTS, value).apply()
        }

    /*
     * 预测性返回（2026-12-19）。
     *
     * 控制 Android 14+ 的系统预测性返回（enableOnBackInvokedCallback）。
     * 默认开 —— 开箱即用的系统体验，用户可以关。
     *
     * 见 PredictiveBack 的说明（Android 14+ 才生效）。
     */
    var predictiveBackEnabled: Boolean
        get() = prefs.getBoolean(KEY_PREDICTIVE_BACK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PREDICTIVE_BACK, value).apply()
        }

    /*
     * 边缘右滑返回（miuix-nav 的 swipeDismiss，2026-12-19）。
     * 默认开 —— 与 SukiSU 的 enableSwipeDismiss 默认值一致。
     */
    var swipeDismissEnabled: Boolean
        get() = prefs.getBoolean(KEY_SWIPE_DISMISS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SWIPE_DISMISS, value).apply()
        }

    /*
     * ============================================================
     * 当前生效的配置
     *
     * 只存 id，不存配置内容本身：配置内容以后由 zip 包承载，
     * 两者分开存才能让"导入一份别人的配置"变成一个纯文件操作。
     * ============================================================
     */

    /*
     * ============================================================
     * 旧版本的"当前生效的配置"
     *
     * ⚠️ 这个字段**已被废弃，不要在新代码里读写**。
     *
     * "当前配置"这个概念已经从数据层删除了（多悬浮窗之后，每一份开着的配置
     * 都有自己的窗口，"当前"不再有意义）。这里保留唯一的原因是**迁移**：
     * 老用户那份"全局单份悬浮窗坐标"要归到当时正在用的配置上，
     * 而只有这个键记得当时是谁。迁移做完就会把它删掉（见 OverlayLayouts）。
     *
     * 也就是说它是个**只读一次的墓碑**，不是状态。
     * ============================================================
     */

    /** @deprecated 只在 [com.something.sthkey.domain.overlay.OverlayLayouts.migrateLegacy] 里读一次 */
    var activeConfigId: String?
        get() = prefs.getString(KEY_ACTIVE_CONFIG_ID, null)
        set(value) {
            prefs.edit().putString(KEY_ACTIVE_CONFIG_ID, value).apply()
        }

    /** 一次性迁移读完后把墓碑清掉 */
    fun clearLegacyActiveConfigId() {
        prefs.edit().remove(KEY_ACTIVE_CONFIG_ID).apply()
    }

    /**
     * 全部配置的 JSON 文本。
     *
     * 由 [com.something.sthkey.data.config.ConfigStore] 读写，格式见
     * [com.something.sthkey.data.config.JsonConfigCodec]。以后换 zip 存储时，
     * 这里会变成"配置目录路径"，但接口形状不变。
     */
    var configsJson: String?
        get() = prefs.getString(KEY_CONFIGS_JSON, null)
        set(value) {
            prefs.edit().putString(KEY_CONFIGS_JSON, value).apply()
        }

    /**
     * 全局字体库的 JSON 文本。
     *
     * 字体是**全局**的：导入一次，所有配置都能选，所以它不属于任何单个配置，
     * 放这里而不是塞进配置里。格式见
     * [com.something.sthkey.domain.font.FontRegistry]。
     */
    var importedFontsJson: String?
        get() = prefs.getString(KEY_IMPORTED_FONTS, null)
        set(value) {
            prefs.edit().putString(KEY_IMPORTED_FONTS, value).apply()
        }

    /**
     * 位图字体（图片字体）库的 JSON 文本。
     *
     * 与矢量字体**分开存**而不是塞进同一个列表：两者的字段结构完全不同
     * （一个只要文件名，另一个有网格、遮罩模式、ascent 等一套参数），
     * 混在一起就得在每个读写点判断"这条是哪种"，漏一处就是解析异常。
     *
     * 图集文件本身和矢量字体放在同一个 `filesDir/fonts/` 下，
     * 那样配置包导出能走同一套逻辑。
     */
    var bitmapFontsJson: String?
        get() = prefs.getString(KEY_BITMAP_FONTS, null)
        set(value) {
            prefs.edit().putString(KEY_BITMAP_FONTS, value).apply()
        }

    /**
     * 全局 Live2D 模型库的 JSON 文本。
     *
     * 和字体一样是**全局**的：导入一次，所有配置都能选。
     * 格式见 [com.something.sthkey.domain.live2d.Live2DModels]。
     * 模型文件本身在 `filesDir/live2d_models/<uuid>/`，这里只存元信息。
     */
    var importedLive2DModelsJson: String?
        get() = prefs.getString(KEY_IMPORTED_LIVE2D_MODELS, null)
        set(value) {
            prefs.edit().putString(KEY_IMPORTED_LIVE2D_MODELS, value).apply()
        }

    /*
     * ============================================================
     * 悬浮窗运行状态
     * ============================================================
     */

    /**
     * 是否已经做过"本次进程的悬浮窗状态同步"。
     *
     * 悬浮窗服务可能被系统杀掉、或用户从最近任务里划掉应用，
     * 这时持久化的"开关=开"就和实际情况不符了。
     * 首次读取开关时同步一次真实状态，避免显示一个假的"已开启"。
     */
    var overlayStateSynced: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_STATE_SYNCED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_OVERLAY_STATE_SYNCED, value).apply()
        }

    /*
     * ============================================================
     * 采集开关
     * ============================================================
     */

    /*
     * ============================================================
     * ⚠️ `captureEnabled` 已经**删掉**了
     * ============================================================
     * 它原来存的是"用户是否希望采集开着"，用来在进程重启后
     * 恢复上次的意图 —— 那套逻辑是为"采集跟着悬浮窗开关走"服务的。
     *
     * 现在采集是**应用级**的：`CaptureController.init` 无条件启动它，
     * 应用活着就一直监听，不跟着悬浮窗开关、也不跟着快捷方式走。
     * 于是"上次的意图"这个概念不存在了，这个字段也就没有读者了。
     *
     * ⚠️ 老用户设备上 `capture_enabled` 这个键还会留在 SharedPreferences
     * 里。**不用清理**：一个没人读的布尔值，几个字节，
     * 而"启动时扫一遍偏好删旧键"反而会在每次冷启动多一次磁盘操作。
     */

    /*
     * ============================================================
     * 悬浮窗开关
     * ============================================================
     */

    /**
     * 用户希望悬浮窗处于开启状态。
     *
     * 这是**旧版本的单一开关**，多悬浮窗之后由 [overlayEnabledIdsJson] 取代。
     * 保留读写是为了迁移（见 `OverlayLayouts.migrateLegacy`），迁移完就清空。
     */
    var overlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply()
        }

    /**
     * 当前开着悬浮窗的配置 id 列表（JSON 数组）。
     *
     * 与位置设置分开存：启动时要**单独**读它来决定是否恢复采集，
     * 不该顺带解析一堆位置数据。空数组 = 全关。
     */
    var overlayEnabledIdsJson: String?
        get() = prefs.getString(KEY_OVERLAY_ENABLED_IDS, null)
        set(value) {
            prefs.edit().putString(KEY_OVERLAY_ENABLED_IDS, value).apply()
        }

    /**
     * 每个悬浮窗的本机设置（JSON 对象：配置 id → 可触摸/坐标/偏移）。
     *
     * **刻意不放进配置对象**：这些值跟设备屏幕强相关，换台设备就不对了，
     * 所以它们不随配置导出 —— 放在这里天然满足。
     * 格式见 [com.something.sthkey.domain.overlay.OverlayLayouts]。
     */
    var overlayLayoutsJson: String?
        get() = prefs.getString(KEY_OVERLAY_LAYOUTS, null)
        set(value) {
            prefs.edit().putString(KEY_OVERLAY_LAYOUTS, value).apply()
        }

    /**
     * 上次**已知的屏幕尺寸**（宽度，像素）。
     *
     * 悬浮窗坐标是像素，屏幕尺寸一变（旋转 / 折叠 / 分屏 / 显示尺寸调整）
     * 那些坐标的含义就变了，必须按新旧尺寸重新锚定，见
     * [com.something.sthkey.capture.OverlayBounds.rescaleToScreen]。
     *
     * 之所以要**存下来**：变化可能发生在应用没运行的期间（用户横着屏幕用了一阵、
     * 或者改了显示尺寸），下次启动时进程内没有"上次"可比较 ——
     * 只有落盘的这一份能告诉我们是"同一块屏幕接着用"还是"屏幕变了"。
     *
     * 与坐标同属"本机屏幕相关"，所以也不随配置导出。
     */
    var overlayScreenWidth: Int
        get() = prefs.getInt(KEY_OVERLAY_SCREEN_WIDTH, 0)
        set(value) {
            prefs.edit().putInt(KEY_OVERLAY_SCREEN_WIDTH, value).apply()
        }

    /** 上次已知的屏幕高度（像素）；说明见 [overlayScreenWidth] */
    var overlayScreenHeight: Int
        get() = prefs.getInt(KEY_OVERLAY_SCREEN_HEIGHT, 0)
        set(value) {
            prefs.edit().putInt(KEY_OVERLAY_SCREEN_HEIGHT, value).apply()
        }

    /*
     * ============================================================
     * 悬浮窗位置
     *
     * 记住用户拖到的位置：每次启动都回到屏幕左上角会很难用，
     * 尤其按键显示通常要放在画面某个角落才不挡视线。
     * ============================================================
     */

    /** 悬浮窗左上角 X 坐标（像素；-1 表示尚未设置过） */
    var overlayX: Int
        get() = prefs.getInt(KEY_OVERLAY_X, DEFAULT_OVERLAY_POSITION)
        set(value) {
            prefs.edit().putInt(KEY_OVERLAY_X, value).apply()
        }

    /** 悬浮窗左上角 Y 坐标（像素；-1 表示尚未设置过） */
    var overlayY: Int
        get() = prefs.getInt(KEY_OVERLAY_Y, DEFAULT_OVERLAY_POSITION)
        set(value) {
            prefs.edit().putInt(KEY_OVERLAY_Y, value).apply()
        }

    /*
     * ============================================================
     * 调试页
     * ============================================================
     */

    /** 调试页日志过滤：最低级别名，null 表示不过滤 */
    var logMinLevel: String?
        get() = prefs.getString(KEY_LOG_MIN_LEVEL, null)
        set(value) {
            prefs.edit().putString(KEY_LOG_MIN_LEVEL, value).apply()
        }

    /** 调试页日志关键字过滤 */
    var logQuery: String
        get() = prefs.getString(KEY_LOG_QUERY, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_LOG_QUERY, value).apply()
        }

    /*
     * ============================================================
     * 配置编辑方式
     * ============================================================
     */

    /** 配置编辑页的生效方式：实时生效 / 保存生效 */
    var editMode: EditMode
        get() = EditMode.fromId(prefs.getString(KEY_EDIT_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_EDIT_MODE, value.id).apply()
        }

    /*
     * ============================================================
     * 自定义 Key 编辑器
     * ============================================================
     */

    /**
     * 属性面板停在哪一边（下 / 左 / 右 / 自动）。
     *
     * 保存的是用户**选的那个值**，包括"自动" ——
     * 不存"自动最终解析成了什么"，那样用户就看不出自己在用自动模式了。
     * 解析发生在界面层（见 [EditorPanelSide.resolved]）。
     */
    var editorPanelSide: EditorPanelSide
        get() = EditorPanelSide.fromId(prefs.getString(KEY_EDITOR_PANEL_SIDE, null))
        set(value) {
            prefs.edit().putString(KEY_EDITOR_PANEL_SIDE, value.id).apply()
        }

    /**
     * "自动"是否已经生效过一次。
     *
     * ============================================================
     * 为什么要这个标记
     * ============================================================
     * 需求是"自动只在**首次**打开自定义编辑界面时生效"。差别很实际：
     *
     * - 用户第一次进来，面板自动落到左边（平板）；
     * - 他手动切到下方 —— 这时如果还是"自动"，**下次打开又会跑回左边**，
     *   看起来就像设置没被记住；
     * - 所以一旦用户做过选择，[editorPanelSide] 就不再是 AUTO，
     *   这个标记只是用来把"还没选过"和"选过自动"区分开。
     */
    var editorPanelSideChosen: Boolean
        get() = prefs.getBoolean(KEY_EDITOR_PANEL_SIDE_CHOSEN, false)
        set(value) {
            prefs.edit().putBoolean(KEY_EDITOR_PANEL_SIDE_CHOSEN, value).apply()
        }

    /*
     * ============================================================
     * 编辑器画布上的两种边框
     * ============================================================
     * 都默认**开**：它们是"摆出来的东西在屏幕上占多大"的唯一提示，
     * 而"组件贴到窗口边界会被裁"这个坑恰恰要看得见边界才能避开。
     * 做成开关是因为画布上的框多了会挤，用户想清干净时能关掉。
     */

    /** 悬浮窗范围（内容包围盒那条实线框） */
    var editorShowWindowFrame: Boolean
        get() = prefs.getBoolean(KEY_EDITOR_SHOW_WINDOW_FRAME, true)
        set(value) {
            prefs.edit().putBoolean(KEY_EDITOR_SHOW_WINDOW_FRAME, value).apply()
        }

    /** 当前选中组件的边框 */
    var editorShowSelectedFrame: Boolean
        get() = prefs.getBoolean(KEY_EDITOR_SHOW_SELECTED_FRAME, true)
        set(value) {
            prefs.edit().putBoolean(KEY_EDITOR_SHOW_SELECTED_FRAME, value).apply()
        }

    /**
     * 编辑器**画布底色** —— 存的是**预设 id**，不是色值。
     *
     * ============================================================
     * ⚠️ 为什么需要它（用户的原话）
     * ============================================================
     *
     * > 我想加一个画布色值调节（**不随配置导出，只是本地选项**，
     * > 存储逻辑与刚刚提到的两个 switch 相同），因为现在画布是白色的，
     * > 如果我要**测试白色描边**，就看不出粗细，不过现在画布渲染逻辑
     * > 也得搞清楚因为我调我系统**深色模式画布也会变暗色**
     *
     * ⚠️ 两个诉求，一个字段同时解决:
     *
     * | 诉求 | 为什么这样能满足 |
     * |---|---|
     * | 测试白色描边时看得出粗细 | 底色可换成深色 |
     * | ⚠️ **不要跟随系统深色模式** | 取的是 [CanvasColorPreset.argb]，与 `MaterialTheme` 无关 |
     *
     * ⚠️ 在这之前画布是"没有自己的底色的"（[CustomKeyCanvas] 不画背景），
     * 白色是**预览区的 `surfaceContainerLowest` 透上来的** ——
     * 而那个颜色是主题色，所以深色模式下会一起变暗。
     *
     * ⚠️ 它**只影响编辑器画布**，不影响悬浮窗、也不影响配置预览 ——
     * 那两处看到的是真实效果，不该被编辑时的辅助色骗了。
     *
     * ⚠️ 与那两个边框开关一样**存在应用级偏好里**（不是这份配置的字段）:
     * "用什么颜色看画布"与正在编辑哪份配置无关，所以**导出时也不会带上它**。
     *
     * ============================================================
     * ⚠️⚠️ 为什么存 **id** 而不是存 ARGB（用户提的）
     * ============================================================
     * 用户的原话:
     *
     * > 我觉得可以换个组件来写，不搞自定义色值画布了，只搞那几个预设，
     * > 但是不是用 button 写，而是**分段按钮**，这样也**更方便存储**吧
     *
     * ⚠️ 他说得对。存 id 的好处很实在:
     *
     * | 存色值 | 存 id |
     * |---|---|
     * | 改预设的色值时，老用户的选择会**悄悄变成别的颜色**（或停在旧色值上，界面上没有哪个预设是选中的） | 改色值只是换个显示，**选中的还是那一项** |
     * | 想加一个预设，要保证新旧色值不撞 | 加一项就行 |
     *
     * ⚠️ **兼容旧数据**:上一版存的是 ARGB 整数，同一个键。所以读取时
     * 先按字符串找预设，找不到就试整数（见 [CanvasColorPreset.fromStored]）——
     * 不兼容的话老用户会突然看到"重置成白的"。
     */
    var editorCanvasColor: CanvasColorPreset
        /*
         * ⚠️ 读 `prefs.all` 而不是 `getString(..., 默认值)`:
         * 旧版本在**同一个键**上存的是 `Int`，而 `getString` 遇到 Int
         * 会抛 `ClassCastException`。取原始值交给 [CanvasColorPreset.fromStored]
         * 自己分辨类型，才不会崩。
         */
        get() = CanvasColorPreset.fromStored(prefs.all[KEY_EDITOR_CANVAS_COLOR])
        set(value) {
            prefs.edit().putString(KEY_EDITOR_CANVAS_COLOR, value.id).apply()
        }

    /*
     * ============================================================
     * 配置列表的排版
     * ============================================================
     * 用户反馈"配置太多时看着杂乱"，所以要能自己决定列表长什么样。
     *
     * ⚠️ 这些是**显示偏好**，不是某一份配置的一部分 ——
     * 所以存在应用偏好里，而不是 `KeyStrokesConfig` 里。
     * 放进配置的话，导出一份配置会把"你的列表长什么样"也带给别人。
     */

    /**
     * 是否在配置卡片上显示描述文字。
     *
     * 关掉之后卡片只有名称，列表更紧凑（描述常常是给别人看的，
     * 自己用久了根本不需要每次看到）。
     */
    var configListShowDescription: Boolean
        get() = prefs.getBoolean(KEY_CONFIG_LIST_SHOW_DESCRIPTION, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CONFIG_LIST_SHOW_DESCRIPTION, value).apply()
        }

    /**
     * 是否把导出 / 复制 / 删除收进一个「更多」菜单。
     *
     * 关掉（默认）= 三个按钮平铺在卡片上（一眼可见、少一次点击）；
     * 打开 = 只留一个竖排三点图标，卡片干净很多。
     *
     * ⚠️ **默认关**：这是"本来就有的三个按钮"，把常用操作藏进菜单
     * 一定要用户自己选，不能替他决定。
     */
    var configListCompactActions: Boolean
        get() = prefs.getBoolean(KEY_CONFIG_LIST_COMPACT_ACTIONS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CONFIG_LIST_COMPACT_ACTIONS, value).apply()
        }

    /**
     * 列表一行显示几个配置。
     *
     * 取值 [CONFIG_LIST_COLUMNS_MIN] .. [CONFIG_LIST_COLUMNS_MAX]。
     * 大屏（平板横屏）一行放多个能显著减少滚动；
     * 手机竖屏放 1 个最舒服 —— 所以 1 是默认值。
     */
    var configListColumns: Int
        get() = prefs.getInt(KEY_CONFIG_LIST_COLUMNS, CONFIG_LIST_COLUMNS_DEFAULT)
            .coerceIn(CONFIG_LIST_COLUMNS_MIN, CONFIG_LIST_COLUMNS_MAX)
        set(value) {
            prefs.edit()
                .putInt(
                    KEY_CONFIG_LIST_COLUMNS,
                    value.coerceIn(CONFIG_LIST_COLUMNS_MIN, CONFIG_LIST_COLUMNS_MAX),
                )
                .apply()
        }

    /*
     * ============================================================
     * 配置导出
     * ============================================================
     */

    /**
     * 默认导出方式；[ExportMethod.ASK] 表示"每次都弹窗问"。
     *
     * ⚠️ **默认必须是 ASK**：新装的用户第一次点导出当然应该看到那个窗口，
     * 而不是被一个他从没选过的默认方式替做决定。
     *
     * ⚠️ 曾经还有一个 `exportDirectory`（SAF 目录树，可自定义导出位置），
     * 已删除 —— 实测那套在多种设备上都会失败（"无法在所选目录里创建文件"），
     * 而用户实际只需要导到 Download。详见 `ConfigExporters` 的说明。
     */
    var exportMethod: ExportMethod
        get() = ExportMethod.fromId(prefs.getString(KEY_EXPORT_METHOD, null))
        set(value) {
            prefs.edit().putString(KEY_EXPORT_METHOD, value.name).apply()
        }

    /*
     * ============================================================
     * 提示与干涉
     * ============================================================
     */

    /**
     * 是否**不再提示**「同时开启多个悬浮窗」那个耗电提醒。
     *
     * ⚠️ 用户要求（2026-11-07）:高配设备开很多窗也没事，
     * 对话框里要有一个「不再提示」，勾了就别再打扰。
     */
    /*
     * 触摸区域编辑器**收起态小球**的位置（屏幕像素）。
     *
     * ⚠️ -1 表示"还没放过"，由服务端在第一次显示时给一个默认位置（右下偏上）。
     * ⚠️ 存像素而不是比例:小球是个"手感位置"，用户拖到哪就是哪，
     * 转屏后越界会被 clamp 回来，不需要按比例重算。
     */
    var touchPanelX: Int
        get() = prefs.getInt(KEY_TOUCH_PANEL_X, -1)
        set(value) {
            prefs.edit().putInt(KEY_TOUCH_PANEL_X, value).apply()
        }

    var touchPanelY: Int
        get() = prefs.getInt(KEY_TOUCH_PANEL_Y, -1)
        set(value) {
            prefs.edit().putInt(KEY_TOUCH_PANEL_Y, value).apply()
        }
    var manyWindowsHintDisabled: Boolean
        get() = prefs.getBoolean(KEY_MANY_WINDOWS_HINT_DISABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_MANY_WINDOWS_HINT_DISABLED, value).apply()
        }

    /*
     * ============================================================
     * FPS 显示
     * ============================================================
     */

    /**
     * FPS 读取通道。默认 [FpsMonitor.Mode.CHOREOGRAPHER]（不需要权限，估算上限）。
     *
     * ⚠️ 存 **id 字符串**而不是 ordinal:枚举加成员时 ordinal 会整体错位，
     * 用户的设置会莫名其妙变成别的档位（与 `appearanceColorMode` 同一个理由）。
     *
     * ⚠️ 手动档位是**调试用**的:自动判断出错时可以强制走一条，不必靠猜。
     */
    var fpsMode: FpsMonitor.Mode
        get() = FpsMonitor.Mode.fromId(prefs.getString(KEY_FPS_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_FPS_MODE, value.id).apply()
        }

    /**
     * 手柄按键的**兼容模式**（与 Axon 对齐的那套合并策略）。
     *
     * 默认 `AUTO`；出现"某个键串位/没反应"时可以切到 evdev 优先 / Android 优先 /
     * 宽松模式自救（入口：主页「监听中」卡片 → 采集通道页 → 手柄）。
     */
    var gamepadCompatibilityMode: com.something.sthkey.capture.gamepad.GamepadButtonResolver.CompatibilityMode
        get() = com.something.sthkey.capture.gamepad.GamepadButtonResolver.CompatibilityMode
            .fromId(prefs.getString(KEY_GAMEPAD_COMPAT_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_GAMEPAD_COMPAT_MODE, value.id).apply()
        }

    /*
     * ============================================================
     * 外观（Miuix 主题 + 底栏样式）
     * ============================================================
     * 用户的原话:
     *
     * > Q3 主题设置就放在设置页，跟 sukisu 相同排版
     *
     * ⚠️ 三个值都存**字符串 id**，不存 ordinal —— 枚举以后加成员时
     * ordinal 会整体错位，用户的设置会莫名其妙变成别的选项。
     */

    /** 明暗模式 id，见 `domain/ui/Appearance` 的 `AppearanceColorMode` */
    var appearanceColorMode: String
        get() = prefs.getString(KEY_APPEARANCE_COLOR_MODE, null).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_APPEARANCE_COLOR_MODE, value).apply()
        }

    /**
     * 取色种子（ARGB）。**0 表示没设过**（＝跟随壁纸或固定配色）。
     *
     * ⚠️ 存 Int 而不是字符串:颜色就是一个 32 位整数，
     * 转来转去只会多一处出错的机会。
     */
    var seedColor: Int
        get() = prefs.getInt(KEY_SEED_COLOR, 0)
        set(value) {
            prefs.edit().putInt(KEY_SEED_COLOR, value).apply()
        }

    /** 色彩风格 id，见 `domain/ui/AppearancePalette`。⚠️ 现在**总是**生效（跟随壁纸时也有种子） */
    var appearancePalette: String
        get() = prefs.getString(KEY_APPEARANCE_PALETTE, null).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_APPEARANCE_PALETTE, value).apply()
        }

    /** 色彩规格 id，见 `domain/ui/ColorSpecOption`（默认 2025，与 SukiSU 一致） */
    var appearanceColorSpec: String
        get() = prefs.getString(KEY_APPEARANCE_COLOR_SPEC, null).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_APPEARANCE_COLOR_SPEC, value).apply()
        }

    /**
     * 页面缩放百分比（70..130，默认 100）。
     *
     * ⚠️ 只影响**界面**（Compose 的 density），不影响悬浮窗大小 ——
     * 悬浮窗有自己的一套 `KeyLayout.uiScale`，两者是不同用途。
     */
    var uiScalePercent: Int
        get() = prefs.getInt(KEY_UI_SCALE_PERCENT, 100).coerceIn(70, 130)
        set(value) {
            prefs.edit().putInt(KEY_UI_SCALE_PERCENT, value.coerceIn(70, 130)).apply()
        }

    /**
     * 是否显示**解释性**的设置项副标题（「显示设置项说明」）。
     *
     * 默认 `true`：新用户看得到说明。老用户关掉后界面变紧凑。
     *
     * ⚠️ 只影响"解释功能"的副标题；状态、错误诊断、版本号、路径这类
     * **必需信息**不受影响（见 `SettingItem` 的 `essential` 参数）。
     */
    var showSettingSubtitles: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SETTING_SUBTITLES, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_SETTING_SUBTITLES, value).apply()
        }

    /**
     * Live2D 渲染帧率（30 / 60 / 90 / 120，默认 60）。
     *
     * ⚠️ 这只是"让 WebView 别按 60 节流"，**实际上限取决于屏幕刷新率**：
     * 60Hz 屏设 120 也只能跑到 60；120Hz 屏 + 高性能模式才可能真到 120。
     */
    var live2dFps: Int
        get() = prefs.getInt(KEY_LIVE2D_FPS, 60).coerceIn(30, 120)
        set(value) {
            prefs.edit().putInt(KEY_LIVE2D_FPS, value.coerceIn(30, 120)).apply()
        }

    /**
     * 侧边导航栏（平板 / 横屏）。默认**关**。
     *
     * ⚠️ 开启后底栏整条不显示（悬浮样式同时停用），见 `MainActivity` 的 `navigationRail`。
     */
    var appearanceNavigationRail: Boolean
        get() = if (prefs.contains(KEY_APPEARANCE_NAV_RAIL)) {
            prefs.getBoolean(KEY_APPEARANCE_NAV_RAIL, false)
        } else {
            /*
             * 首次启动的默认值：**平板默认侧边栏、手机默认悬浮底栏**。
             * 用 `smallestScreenWidthDp >= 600` 判定平板（与 Android 的资源限定符一致）。
             */
            appContext.resources.configuration.smallestScreenWidthDp >= 600
        }
        set(value) {
            prefs.edit().putBoolean(KEY_APPEARANCE_NAV_RAIL, value).apply()
        }

    /**
     * 侧边导航栏是否**展开**（宽栏：图标 + 文字）。
     *
     * ⚠️ 默认收起（只显示图标）—— 和 SukiSU 一样：平板上一开始占的宽度越小越好，
     * 想看文字点顶部的菜单按钮展开。
     */
    var appearanceNavRailExpanded: Boolean
        get() = prefs.getBoolean(KEY_APPEARANCE_NAV_RAIL_EXPANDED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_APPEARANCE_NAV_RAIL_EXPANDED, value).apply()
        }

    /**
     * 配置组合的 JSON（见 `data/config/GroupCodec`）。
     *
     * ⚠️ 存成**一个字符串**而不是拆成多个键:组合是"一组有序的成员"，
     * 拆开存会让"更新到一半进程被杀"变成可能的数据不一致。
     */
    var configGroupsJson: String?
        get() = prefs.getString(KEY_CONFIG_GROUPS, null)
        set(value) {
            prefs.edit().putString(KEY_CONFIG_GROUPS, value).apply()
        }

    /** 底栏样式 id，见 `domain/ui/BottomBarStyle` */
    var bottomBarStyle: String
        get() = prefs.getString(KEY_BOTTOM_BAR_STYLE, null).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BOTTOM_BAR_STYLE, value).apply()
        }

    /** 是否完成过无线调试配对（用于「启动」按钮判断走 TLS 还是 5555） */
    var adbPaired: Boolean
        get() = prefs.getBoolean(KEY_ADB_PAIRED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ADB_PAIRED, value).apply()
        }

    /** 是否成功连过一次 ADB（用于冷启动自动重连，避免从没用过也弹授权框） */
    var adbEverConnected: Boolean
        get() = prefs.getBoolean(KEY_ADB_EVER_CONNECTED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ADB_EVER_CONNECTED, value).apply()
        }

    companion object {
        /** 一行最少几个配置 */
        const val CONFIG_LIST_COLUMNS_MIN = 1

        /**
         * 一行几个的**默认值**。
         *
         * 用 2 而不是 [CONFIG_LIST_COLUMNS_MIN]：手机竖屏一行两个是
         * 最省滚动又不至于挤的排法，而"一行一个"在小屏上会让列表长得离谱。
         *
         * ⚠️ 这是**初值**，不是范围下限 —— 用户把它拖到 1 是完全正常的，
         * 所以读的时候只夹到 `MIN..MAX`，不能用这个值去覆盖用户的选择。
         */
        const val CONFIG_LIST_COLUMNS_DEFAULT = 2

        /**
         * 一行最多几个配置。
         *
         * 上限 6 是**可读性**的下限决定的：再密的话每个卡片窄到
         * 装不下一个 `LMB(cps2)` 这样的配置名，列表就没法看了。
         */
        const val CONFIG_LIST_COLUMNS_MAX = 6

        private const val PREFS_NAME = "sthkey_settings"
        private const val KEY_MODE = "key_mode"
        private const val KEY_SHIZUKU_BACKEND = "shizuku_backend"
        private const val KEY_ADB_PAIRED = "adb_paired"
        private const val KEY_ADB_EVER_CONNECTED = "adb_ever_connected"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_ANNOUNCEMENT_VERSION = "announcement_version"
        private const val KEY_UPDATE_AUTO_CHECK = "update_auto_check"
        private const val KEY_UPDATE_LAST_CHECK_AT = "update_last_check_at"
        private const val KEY_UPDATE_SKIPPED_VERSION = "update_skipped_version"
        private const val KEY_UPDATE_MANIFEST_OVERRIDE = "update_manifest_url_override"
        private const val KEY_ACTIVE_CONFIG_ID = "active_config_id"
        private const val KEY_CONFIGS_JSON = "configs_json"
        private const val KEY_IMPORTED_FONTS = "imported_fonts"
        private const val KEY_BITMAP_FONTS = "bitmap_fonts"
        private const val KEY_IMPORTED_LIVE2D_MODELS = "imported_live2d_models"
        private const val KEY_OVERLAY_STATE_SYNCED = "overlay_state_synced"
            private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
        private const val KEY_OVERLAY_ENABLED_IDS = "overlay_enabled_ids"
        private const val KEY_OVERLAY_LAYOUTS = "overlay_layouts"
        private const val KEY_OVERLAY_SCREEN_WIDTH = "overlay_screen_width"
        private const val KEY_OVERLAY_SCREEN_HEIGHT = "overlay_screen_height"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_LOG_MIN_LEVEL = "log_min_level"
        private const val KEY_LOG_QUERY = "log_query"
        private const val KEY_EDIT_MODE = "edit_mode"
        private const val KEY_EDITOR_PANEL_SIDE = "editor_panel_side"
        private const val KEY_EDITOR_PANEL_SIDE_CHOSEN = "editor_panel_side_chosen"
        private const val KEY_EDITOR_SHOW_WINDOW_FRAME = "editor_show_window_frame"
        private const val KEY_EDITOR_SHOW_SELECTED_FRAME = "editor_show_selected_frame"
        /** 编辑器画布底色（ARGB）—— 见 `editorCanvasColor` 的说明 */
        private const val KEY_EDITOR_CANVAS_COLOR = "editor_canvas_color"
        private const val KEY_CONFIG_LIST_SHOW_DESCRIPTION = "config_list_show_description"
        private const val KEY_CONFIG_LIST_COMPACT_ACTIONS = "config_list_compact_actions"
        private const val KEY_CONFIG_LIST_COLUMNS = "config_list_columns"
        private const val KEY_EXPORT_METHOD = "export_method"
    private const val KEY_FPS_MODE = "fps_mode"

    /** 「不再提示多个悬浮窗」的开关（见 [manyWindowsHintDisabled]） */
    private const val KEY_TOUCH_PANEL_X = "touch_panel_x"
    private const val KEY_TOUCH_PANEL_Y = "touch_panel_y"
    private const val KEY_MANY_WINDOWS_HINT_DISABLED = "many_windows_hint_disabled"

        /* 外观（Miuix 主题与底栏样式）—— 见 `appearance` 的说明 */
        private const val KEY_APPEARANCE_COLOR_MODE = "appearance_color_mode"
    private const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
    private const val KEY_CONFIG_GROUPS = "config_groups"
    private const val KEY_SEED_COLOR = "seed_color"
    private const val KEY_LIVE2D_FPS = "live2d_fps"
    private const val KEY_GAMEPAD_COMPAT_MODE = "gamepad_compat_mode"
    private const val KEY_UI_SCALE_PERCENT = "ui_scale_percent"
    private const val KEY_SHOW_SETTING_SUBTITLES = "show_setting_subtitles"
    private const val KEY_APPEARANCE_PALETTE = "appearance_palette"
    private const val KEY_APPEARANCE_COLOR_SPEC = "appearance_color_spec"
    private const val KEY_APPEARANCE_NAV_RAIL = "appearance_nav_rail"
    private const val KEY_APPEARANCE_NAV_RAIL_EXPANDED = "appearance_nav_rail_expanded"

    /* MCP 服务 */
    private const val KEY_MCP_PORT = "mcp_port"
    private const val KEY_MCP_ALLOW_CONFIG = "mcp_allow_config"
    private const val KEY_MCP_ALLOW_OVERLAY = "mcp_allow_overlay"
    private const val KEY_MCP_ALLOW_SETTINGS = "mcp_allow_settings"

    /* 自定义 Key 编辑器：上次选中的组件 */
    private const val KEY_EDITOR_SELECTED_COMPONENTS = "editor_selected_components"
    private const val KEY_PREDICTIVE_BACK = "predictive_back_enabled"
    private const val KEY_SWIPE_DISMISS = "swipe_dismiss_enabled"

        /**
         * 悬浮窗尚未被拖动过的位置标记。
         *
         * 用一个"无效值"而不是 0：0 是合法坐标（屏幕左上角），
         * 无法区分"用户拖到了左上角"和"还没设置过"。
         */
        private const val DEFAULT_OVERLAY_POSITION = -1

        @Volatile
        private var instance: AppPrefs? = null

        fun get(context: Context): AppPrefs =
            instance ?: synchronized(this) {
                instance ?: AppPrefs(context).also { instance = it }
            }
    }
}
