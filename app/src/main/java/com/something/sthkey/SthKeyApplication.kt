package com.something.sthkey

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import com.something.sthkey.capture.CaptureController
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.log.CrashLogger
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.core.system.PredictiveBack
import com.something.sthkey.data.config.ConfigStore
import com.something.sthkey.data.live2d.Live2DModelImporter
import com.something.sthkey.domain.font.bitmap.BitmapFontStore
import com.something.sthkey.domain.font.FontRegistry
import com.something.sthkey.domain.live2d.Live2DModels
import com.something.sthkey.domain.media.CustomMediaStore
import com.something.sthkey.domain.overlay.OverlayLayouts


/**
 * 应用入口。
 *
 * ============================================================
 * 关于"第二个进程"（历史记录，现在已经没有这件事了）
 * ============================================================
 * 早先用 Shizuku 的 UserService 时，Shizuku 会用 `app_process` 在另一个进程里
 * 再加载一次**同一个 Application 类**（进程名形如 `com.something.sthkey:input`）。
 * 那时必须在这里把非主进程挡掉：否则它会在那个进程里再去探测 root、起 `su`、
 * 恢复采集，结果多半崩掉，而 Shizuku 侧永远等不到 `onServiceConnected` ——
 * 用户看到的现象是"绑定 UserService 超时"。
 *
 * ⚠️ UserService 通道已经删掉了（改为直连：只发一条 Binder 事务让对方起 `sh`，
 * 不再加载我们的类），所以那段进程判断成了永远不会命中的死代码，已移除。
 *
 * 保留这段说明是因为：**如果将来又要"在另一个进程里按类名加载我们自己的类"，
 * 这个坑会原样回来** —— 而且它当时的表象（绑定超时）与真正的原因
 * （子进程里重复初始化）隔得很远，很难定位。
 */
class SthKeyApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        /*
         * ADB 无线调试配对走 TLS 1.3，libadb 需要平台 Conscrypt 的
         * `exportKeyingMaterial`（hidden API）。Android 9+ 不加豁免会抛
         * `NoSuchMethodException: Conscrypt.exportKeyingMaterial`。
         */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L")
            }
            /* 诊断：确认 libadb 需要的 hidden API 真的可见（Android 16 上尤其要看） */
            val visible = runCatching {
                Class.forName("com.android.org.conscrypt.Conscrypt").getMethod(
                    "exportKeyingMaterial",
                    javax.net.ssl.SSLSocket::class.java,
                    String::class.java,
                    ByteArray::class.java,
                    Int::class.java,
                )
            }.isSuccess
            android.util.Log.i("App", "hidden API exportKeyingMaterial=$visible")
        }
    }

    override fun onCreate() {
        super.onCreate()

        CrashLogger.install(this)

        /*
         * ⚠️ **预测性返回**（2026-12-19，照 SukiSU 的 `KernelSUApplication`）。
         *
         * ⚠️ 必须在 `onCreate` 里**尽早**做 —— 系统读的是 ApplicationInfo 上的
         * 标记，太晚改不会生效。
         *
         * ⚠️ 隐藏 API 调用失败**不影响启动**（PredictiveBack.apply 内部
         * runCatching）—— 最差退回系统的非预测性返回。
         *
         * ⚠️ 清单里也要有 `android:enableOnBackInvokedCallback="true"` ——
         * 静态属性是**前提**，运行时开关只是"在已启用的前提下"控制
         * （没有它，这个隐藏方法调用也不会让预测性返回生效）。
         */
        PredictiveBack.apply(applicationInfo, AppPrefs.get(this).predictiveBackEnabled)

        AppLog.i("App", "主进程启动（$packageName / ${currentProcessName()}）")

        // 上次如果是崩溃退出的，这里记一条，方便用户在调试页看到
        CrashLogger.lastCrashTime(this)?.let { time ->
            AppLog.w("App", "检测到上次运行以崩溃结束（记录时间戳 $time），可在调试页查看详情")
        }

        /*
         * 把旧的"全局单份悬浮窗设置"迁移到"每个配置一份"。
         *
         * ⚠️ 必须在 [CaptureController.init] **之前**跑：采集恢复读的是
         * "哪几个窗口开着"，而迁移正是把旧的那个布尔翻译成这份列表的地方。
         * 顺序反了的话，老用户升级后第一次启动会恢复不出采集。
         */
        OverlayLayouts.migrateLegacy(this)

        // 按上次的意图恢复采集：用户开着悬浮窗直接进游戏时，
        // 应用可能已经被系统回收过，恢复意图能保证采集不会被中断
        CaptureController.init(this, AppPrefs.get(this))

        /*
         * 「显示设置项说明」的初始值（默认开）。
         *
         * ⚠️ 必须在这里 load 一次：`SettingItem` 读的是内存里的
         * [SettingSubtitlesVisibility]，不读 prefs ——
         * 不 load 的话重启后会一律回到默认值 `true`，
         * 用户明明关过，重启又全冒出来了。
         */
        com.something.sthkey.ui.component.SettingSubtitlesVisibility.load(AppPrefs.get(this))

        // 字体库需要上下文才能读 assets 与私有目录
        FontRegistry.init(this)
        // 顺手清掉"记录还在、文件没了"的失效字体（用户清过数据等极端情况）
        FontRegistry.pruneMissing()

        /*
         * 图片字体（Minecraft 风格的位图图集）。
         *
         * ⚠️ 必须在 [FontRegistry.pruneMissing] **之前**初始化：
         * `FontRegistry.all()` 会去问图片字体库有哪些条目
         * （见 `FontRegistry.bitmapFonts`），没初始化就会漏掉它们。
         */
        BitmapFontStore.init(this)
        BitmapFontStore.pruneMissing()

        // Live2D 模型库同理：导入的模型放在私有目录
        /*
         * 自定义 Key 的媒体资源库（图片 / 动图 / 视频）。
         *
         * ⚠️ **必须初始化**，否则 `fileOfId` 永远返回 null，
         * 组件只会画成"（未选择资源）"的占位框 —— 看起来像资源没导入成功。
         */
        CustomMediaStore.init(this)

        Live2DModels.init(this)
        Live2DModels.pruneMissing()
        /*
         * 再清一次**没记录的目录**。
         *
         * ⚠️ `pruneMissing` 修好之前，多模式模型的记录被误删过，
         * 但 100+ MB 的目录还留在磁盘上（既占空间、又永远不会出现在库里）。
         * 这里顺手回收;判据很保守（32 位 id + 目录里确实有模型内容），
         * 见 `pruneOrphanDirectories` 的说明。
         */
        runCatching { Live2DModels.pruneOrphanDirectories() }
            .onSuccess { if (it > 0) AppLog.i("App", "回收了 $it 个无记录的模型目录") }
        // 生成页面的逻辑可能变过：把已导入模型的页面刷新到当前版本
        Live2DModelImporter.repairImportedPages()

        /*
         * 清掉已删除配置留下的悬浮窗开关与设置。
         *
         * 放在最后：要等配置仓库读完之后才有"现存的 id 集合"可比对。
         * 不做这一步的话，一个失效的 id 会永久占住"还有窗口开着"的判定，
         * 表现是"全部关掉之后监听仍然不停"。
         */
        OverlayLayouts.pruneMissing(this, ConfigStore.get(this).all().map { it.id }.toSet())

        /*
         * ============================================================
         * MCP 本地 HTTP 服务（2026-12-19）
         * ============================================================
         * 用户要求「软件运行时自动启动一个本地端口」。
         *
         * ⚠️ 端口与开关都存在 [AppPrefs] 里；这里只负责「启动」。
         * ⚠️ 绑定失败不弹窗（可能是端口被占用）—— 调试页会显示
         * 失败原因，用户改端口后 [McpServerState.setPort] 会重启。
         */
        com.something.sthkey.mcp.McpServerState.initContext(this)
        runCatching { com.something.sthkey.mcp.McpServerState.ensureStarted(this) }
            .onFailure { AppLog.w("App", "启动 MCP 服务失败：${it.message}") }
    }

    /**
     * 取当前进程名。
     *
     * ============================================================
     * ⚠️ `Process.myProcessName()` 需要 **API 33**，不是 28
     * ============================================================
     * 这段注释以前写的是"从 API 28 起可用，minSdk 是 30，因此可以直接用" ——
     * **那是错的**。编译用的 `api-versions.xml` 里写得很明白:
     *
     * ```
     * <method name="myProcessName()Ljava/lang/String;" since="33"/>
     * ```
     *
     * Android Lint 的 `NewApi` 报的也是 API 33，只是这个任务**没接进构建**，
     * 所以一直没人看见。
     *
     * ============================================================
     * ⚠️ 为什么现在这样写是**对的**（不是侥幸）
     * ============================================================
     * 本项目的 minSdk 是 30，也就是**支持 Android 11 / 12**。
     * 在 API 30~32 上调用这个方法会抛 `NoSuchMethodError`（不是
     * `NoSuchMethodException` —— 那是反射才抛的），而它在 [runCatching] 里，
     * 于是**被捕获、返回 null**，直接走下面的 `/proc/self/cmdline`。
     *
     * ⚠️ 这个"先试新 API、失败就退"的写法**必须保留**:
     * - 不能把 `runCatching` 去掉 —— 去掉之后 Android 11/12 上**直接崩**；
     * - 也不能直接改用 `/proc/self/cmdline` —— 它在个别机型/受限环境下读不到，
     *   新 API 才是更可靠的那条路。**两条互补，缺一条就会在另一半设备上出问题**。
     *
     * ============================================================
     * ⚠️ 它只用来打一行启动日志
     * ============================================================
     * 没有参与任何逻辑判断（"区分主进程与 UserService 进程"那个需求已经不需要了）。
     * 所以即使两条路都失败、返回空串，**功能上也毫无影响** ——
     * 只是启动日志里进程名那一项空着。
     */
    private fun currentProcessName(): String {
        /*
         * ⚠️ `Process.myProcessName()` 是 API 33 才有的。
         * 本应用最低支持 Android 9（API 28），所以先判版本 ——
         * 直接调会抛 `NoSuchMethodError`（虽然下面 `runCatching` 也接得住，
         * 但每次都靠异常来走正常分支既慢又会刷日志）。
         */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val direct = runCatching { Process.myProcessName() }.getOrNull()
            if (!direct.isNullOrBlank()) return direct
        }

        return runCatching {
            java.io.File("/proc/self/cmdline").readText().trim().trimEnd('\u0000')
        }.getOrDefault("")
    }
}

