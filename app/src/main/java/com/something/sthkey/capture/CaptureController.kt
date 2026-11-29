package com.something.sthkey.capture

import com.something.sthkey.capture.shizuku.ShizukuGeteventInputSource
import com.something.sthkey.capture.adb.AdbAuthorization
import com.something.sthkey.capture.shell.AdbShellLauncher
import com.something.sthkey.capture.gamepad.AdbGamepadLauncher
import com.something.sthkey.capture.accessibility.AccessibilityGrant
import com.something.sthkey.capture.accessibility.AccessibilityInputSource
import com.something.sthkey.capture.accessibility.SthKeyAccessibilityService
import com.something.sthkey.capture.accessibility.GamepadKeyListener
import com.something.sthkey.capture.gamepad.GamepadProcessLauncher
import com.something.sthkey.capture.touch.TouchCapture
import com.something.sthkey.capture.gamepad.RootGamepadLauncher
import com.something.sthkey.capture.gamepad.ShizukuGamepadLauncher
import com.something.sthkey.capture.gamepad.GamepadBit
import com.something.sthkey.capture.gamepad.GamepadButtonResolver
import com.something.sthkey.capture.gamepad.GamepadNativeMonitor
import com.something.sthkey.capture.shizuku.ABS_HAT0X
import com.something.sthkey.capture.shizuku.ABS_HAT0Y
import com.something.sthkey.capture.shizuku.ABS_RX
import com.something.sthkey.capture.shizuku.ABS_RY
import com.something.sthkey.capture.shizuku.ABS_X
import com.something.sthkey.capture.shizuku.ABS_Y
import com.something.sthkey.capture.shizuku.AxisNormalizer
import com.something.sthkey.capture.shizuku.AxisNames
import com.something.sthkey.capture.shizuku.AxisRange
import com.something.sthkey.capture.shizuku.ButtonNames
import com.something.sthkey.capture.shizuku.LegacyHidGamepad
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.data.config.ConfigStore
import com.something.sthkey.domain.capture.CaptureCapabilities
import com.something.sthkey.domain.capture.KeyMode
import com.something.sthkey.domain.capture.RootProbe
import com.something.sthkey.domain.capture.ShizukuBridge
import com.something.sthkey.domain.capture.resolveCaptureMode
import com.something.sthkey.domain.custom.StickDirectionCodes
import com.something.sthkey.domain.keys.KeyCodes
import com.something.sthkey.domain.config.KeyStrokesConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 采集控制器（采集层的总入口）。
 *
 * ============================================================
 * 职责
 * ============================================================
 * 1. 解析实际要用的通道（自动 / root / Shizuku）；
 * 2. 启动输入源（全局 `getevent`，设备清单由它自己枚举）→ 把事件归约成"按下的键集合"写进 [CaptureSession]；
 * 3. 失败时重试，退出时彻底清理（子进程 + 线程 + 按键状态）。
 *
 * ============================================================
 * 与旧项目的三个关键差别
 * ============================================================
 * 1. **不需要用户开监听、不需要选设备**：调用 [start] 即自动扫描全部设备并开始读；
 * 2. **没有"已选择的设备"这种状态**：可读设备就是全部，
 *    "选错设备导致按了没反应"这类问题从根上消失；
 * 3. **状态集中在这一层**：UI 只读 [CaptureSession]，
 *    不再像旧项目那样把监听状态散落在 Activity 的各个 remember 里。
 *
 * ============================================================
 * 线程模型
 * ============================================================
 * - 控制逻辑跑在自己的 IO 协程里（扫描、启停都是阻塞操作）；
 * - 设备读取在 [RootInputSource] 自己的线程上；
 * - 事件回调里只做"更新按下键集合"，写进线程安全的 StateFlow，
 *   **不需要 post 到主线程**（Compose 订阅时自动切回主线程）。
 */
object CaptureController {

    private const val TAG = "Capture"

    /** 启动失败后的重试间隔 */
    private const val RETRY_DELAY_MS = 3_000L

    /** 最大重试次数：su 授权弹窗可能还没点完，给一两次机会就够，避免无 root 时刷屏 */
    private const val MAX_RETRY = 2

    /**
     * 扳机的**按下阈值**（归一化后的 `0..1`）。
     *
     * ============================================================
     * 为什么是 0.5
     * ============================================================
     * 屏幕上的 LT/RT 是**二进制指示器**（亮 / 不亮），而扳机是连续值，
     * 必须划一条线。取一半的理由:
     *
     * - 真实手柄的扳机在**半按**处有明确的段落感，那是玩家心里的
     *   "按下去了"；
     * - 取太小（比如 0.1）会**误亮** —— 手指搭在扳机上就会触发；
     * - 取太大（比如 0.9）会**按到底才亮**，看起来像没反应。
     *
     * ⚠️ 以后如果用户想看到"按了多少"，那要做的是**扳机条组件**
     * （读 `lt` / `rt` 的连续值），而不是把这里改成比例点亮 ——
     * 二进制指示器没有"半亮"这个状态。
     */
    private const val TRIGGER_THRESHOLD = 0.5f

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 由 [init] 注入，之后的启停都只依赖它 */
    private var prefs: AppPrefs? = null

    /**
     * 应用上下文。
     *
     * 用于读取当前配置 —— CPS 统计需要"键码 → 键位"的映射，而那个映射由配置决定。
     * 只在事件回调里读一次（配置对象本身很轻），不做缓存，避免配置改了却用旧映射。
     */
    private var appContext: android.content.Context? = null

    /** 当前输入源（这一版只可能是 root） */
    private var source: InputSource? = null

    /** 按键状态机（线程安全） */
    private val keyState = KeyStateManager()

    /**
     * "哪个设备按着哪些键"的记账。
     *
     * 只为一件事服务：**设备被拔掉时精确释放它留下的按键状态**。
     * 全局监听（`getevent -lt`）下设备可能在按键还按着时被拔掉，
     * 内核不会补发 UP —— 不释放的话那个键会永久卡在按下态。
     *
     * ⚠️ 放在这里而不是各个读取源里：这是"事件 → 按键状态"的**唯一
     * 归约点**，root 与 Shizuku 两条路都在这里汇合，记账放这儿两边
     * 都能用；放进读取源就只有那一条路有，而两只手各写一份迟早不一致。
     */
    private val heldKeys = HeldKeyTracker()

    private var startJob: Job? = null

    /** 订阅输入源的设备数变化；换输入源/停止时取消 */
    private var deviceCountJob: Job? = null

    private val _capabilities = MutableStateFlow(CaptureCapabilities.UNKNOWN)
    val capabilities: StateFlow<CaptureCapabilities> = _capabilities.asStateFlow()

    private val _enabled = MutableStateFlow(false)

    /** 用户是否希望采集开启（与界面生命周期解耦，由持久化的意图恢复） */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /**
     * 初始化（在 Application 里调用一次）。
     *
     * ============================================================
     * ⚠️ 现在**无条件启动采集**
     * ============================================================
     * 原来是"按上次的意图恢复"：读 `prefs.captureEnabled`，
     * 上次开着才启动。那套逻辑是为"采集跟着悬浮窗开关走"服务的 ——
     * 关掉全部悬浮窗就停采集，所以需要记住用户上次的意图。
     *
     * **那个耦合已经拆掉了**：现在只要应用活着，采集就一直跑。
     * 于是"上次的意图"这个概念也不存在了 —— 采集不再是一个
     * 用户开关的东西，而是应用运行的一部分。
     *
     * 为什么可以一直开着：
     *
     * - **不需要重启就能识别新设备**：全局监听下 `getevent` 自己
     *   枚举设备并打印热插拔公告，所以"常驻"不再是为了热插拔；
     * - **代价很小**：一条 `getevent` 进程 + 一个读取线程，
     *   空闲时几乎不耗电（没有事件就没有回调）；
     * - **收益是"插上就能用"**：用户不必先想着"我得先把监听开起来"。
     *
     * ⚠️ 代价要说清：一直跑意味着**一直占着一条特权通道**
     * （root 的 `su` 子进程或 Shizuku 的远端进程）。
     * 这是刻意的取舍，不是疏忽。
     */
    fun init(context: android.content.Context, prefs: AppPrefs) {
        this.appContext = context.applicationContext
        this.prefs = prefs
        AppLog.i(TAG, "采集控制器初始化，自动启动采集")
        start()
    }

    /**
     * 开始采集（幂等）。
     *
     * 失败会按 [MAX_RETRY] 重试；最终失败则进入 [CaptureState.FAILED]。
     *
     * ⚠️ 失败后**不会**跨进程自动再试了。从前会把"用户想开"这个意图
     * 存进偏好、下次进程启动再试一次 —— 现在没有那个意图了（采集恒开），
     * 所以失败就停在 FAILED，靠调试页那个"重启监听"按钮手动重来，
     * 或者等用户的操作（开悬浮窗 / 点快捷方式）再触发一次 [start]。
     */
    fun start() {
        if (_enabled.value) {
            AppLog.d(TAG, "采集已开启，忽略重复启动")
            return
        }

        _enabled.value = true

        /*
         * 手柄语义通道**常开**（不依赖当前采集通道）：
         * root/Shizuku/ADB 下我们不读 Android 输入分发，但无障碍服务本来就为
         * 悬浮窗常驻，可以顺带拿到手柄 KeyEvent 的语义，用来和原生 evdev 合并。
         */
        registerGamepadSemanticChannel()
        gamepadCompatMode = prefs?.gamepadCompatibilityMode
            ?: GamepadButtonResolver.CompatibilityMode.AUTO

        startJob?.cancel()
        startJob = scope.launch {
            CaptureSession.updateState(CaptureState.STARTING, "正在准备采集…")
            AppLog.i(TAG, "开始启动采集")

            var attempt = 0
            while (attempt <= MAX_RETRY) {
                val ok = runCatching { startOnce() }
                    .onFailure { AppLog.e(TAG, "启动采集异常", it) }
                    .getOrDefault(false)

                if (ok) return@launch

                attempt++
                if (attempt > MAX_RETRY) break
                AppLog.w(TAG, "启动失败，${RETRY_DELAY_MS}ms 后重试（第 $attempt 次）")
                delay(RETRY_DELAY_MS)
            }

            AppLog.e(TAG, "采集启动失败（已重试 $MAX_RETRY 次）")
            stopInternal()
        }
    }

    /**
     * 触屏样式需不需要**触摸采集**。
     *
     * ============================================================
     * ⚠️ 为什么由 `OverlayService` 调、而通道由这里决定
     * ============================================================
     * 只有 [com.something.sthkey.capture.OverlayService] 知道"现在有没有
     * 触屏样式的悬浮窗开着"（那是窗口集合的事）；而只有**这里**知道
     * "实际走 root 还是 Shizuku"（它探测能力并解析 `KeyMode`）。
     *
     * ⚠️ 让 `OverlayService` 自己去判通道是错的 ——
     * 它没有 root / Shizuku 的探测结果，只能猜，而猜错的后果是
     * "采集走 Shizuku、触屏走 root"这种用户解释不了的状态。
     * 所以分工是:**它说要不要，这里说怎么起**。
     *
     * ⚠️ 触屏采集是**一个**单例（`TouchCapture`），因为屏幕只有一块 ——
     * 就算同时开了五个触屏配置，它们读的也是**同一份**触点数据，
     * 各自按自己的区域去算。所以这里只需要一个布尔量。
     */
    fun setTouchNeeded(needed: Boolean) {
        if (touchNeeded == needed) return
        touchNeeded = needed
        AppLog.i(TAG, if (needed) "需要触摸采集（有触屏样式的窗口）" else "不再需要触摸采集")
        syncTouchCapture()
    }

    /**
     * 采集**实际上**在不在读事件。
     *
     * ⚠️ 与 [enabled] 的区别很重要：
     *
     * | | 含义 |
     * |---|---|
     * | [enabled] | 用户**想不想**采集（意图，会持久化） |
     * | 本方法 | 采集**真的**在跑吗（事实） |
     *
     * 两者会分叉：读取进程被系统杀掉、root / Shizuku 掉线时，
     * `enabled` 还是 true，但一个事件都读不到。
     *
     * 分叉时必须看这个 —— 只看 `enabled` 的话，"点快捷方式自愈"
     * 这类逻辑会以为一切正常，什么都不做。
     */
    fun isRunning(): Boolean = source?.isRunning() == true

    /**
     * 按当前状态决定触摸采集该起还是该停。
     *
     * ⚠️ 只在**采集在跑、且确实需要**时才起 ——
     * 采集没跑的话起了也没用（没人消费那些触点），
     * 而且会白占一个 `/data/local/tmp` 里的 helper 进程。
     *
     * ⚠️ 通道用**同一次**解析出来的那个（[resolvedTouchLauncher]，
     * 在 [startOnce] 里按 `resolveCaptureMode` 的结果设好）——
     * 不另判一次，那样会出现"采集走 Shizuku、触屏走 root"。
     */
    private fun syncTouchCapture() {
        val context = appContext
        if (context == null) {
            AppLog.w(TAG, "尚未初始化，无法启动触摸采集")
            return
        }

        if (!touchNeeded || !_enabled.value) {
            if (TouchCapture.isRunning()) {
                AppLog.i(TAG, "停止触摸采集")
                TouchCapture.stop()
            }
            return
        }

        if (TouchCapture.isRunning()) return

        val launcher = resolvedTouchLauncher
        if (launcher == null) {
            /*
             * 采集还没起来过 → 通道还没解析。等 [startOnce] 设好之后
             * 会再调一次 [syncTouchCapture]（见那里的调用）。
             */
            AppLog.i(TAG, "触摸采集等待通道解析")
            return
        }

        TouchCapture.start(context, launcher)?.let { reason ->
            AppLog.w(TAG, "触摸采集启动失败：$reason")
        }
    }

    /** 停止采集（用户主动关闭：清掉自动恢复的意图） */
    fun stop() {
        if (!_enabled.value && source == null) return

        _enabled.value = false

        startJob?.cancel()
        startJob = null
        stopInternal()
        CaptureSession.updateState(CaptureState.IDLE, "未监听")
    }

    /**
     * 重新探测能力（调试页 / 引导页"重新检测"用）。
     *
     * 只刷新状态，不打断正在运行的采集。
     *
     * 它是**挂起**的：调用方（UI）需要知道探测什么时候真的结束，
     * 才能把"检测中"的忙碌态收回去。root 探测要跑 `su`，
     * 首次会等用户在授权弹窗上点确认，几秒钟都很正常 ——
     * 用一个写死的短延时假装探测已完成，只会让用户以为点了没反应。
     */
    suspend fun refreshCapabilities() {
        val root = RootProbe.probe()
        val shizuku = ShizukuBridge.isPermissionGrantedSafe()

        /*
         * ============================================================
         * ⚠️⚠️ 顺手**用 shell 把无障碍打开**（用户明确要求）
         * ============================================================
         * 用户的原话:
         *
         * > 用户如果授权了 shizuku/root，理应可以通过 shell 直接授权无障碍……
         * > 既然有了 shell **那直接启动的时候也授权一下无障碍做个保障**就好了
         *
         * ⚠️ 为什么必须在**这里**（探测能力时）做:
         *
         * | 时机 | 问题 |
         * |---|---|
         * | 用户点"启动悬浮窗"时 | ⚠️ 太晚 —— 那时已经要建窗口了，建不出来就是失败 |
         * | 应用启动 / 探测能力时 | ✅ 提前修好，用户点启动时一切就绪 |
         *
         * ⚠️ 而且它要能修**"用户自己把无障碍关掉了"**这种情况:
         * 有 shell 就每次启动都检查一遍，关掉了就自动重新打开 ——
         * 用户不用自己想起来去系统设置里点回来。
         *
         * ⚠️ 只在**已经拿到特权**时才做；拿不到就跳过（那种情况只能靠用户手动开）。
         * ⚠️ 失败**不报错** —— 它只是"保障"，主流程不该因为它失败而中断。
         */
        val adbReady = AdbAuthorization.isConnected()
        if (!SthKeyAccessibilityService.isConnected() && (root.available || shizuku || adbReady)) {
            runCatching {
                /*
                 * ⚠️ `appContext` 是**可空的**（未初始化时为 null）——
                 * 这里用 `?: return@runCatching` 兜住，而不是 `!!`:
                 * 未初始化时"没授权成功"可以接受（别处还会重试），
                 * 而崩掉整个采集就太过分了。
                 */
                val ctx = appContext ?: return@runCatching
                val result = AccessibilityGrant.grant(
                    context = ctx,
                    useRoot = root.available,
                    useAdb = !root.available && !shizuku && adbReady,
                )
                if (result.ok) {
                    AppLog.i(TAG, "已用 shell 自动开启无障碍服务")
                } else {
                    AppLog.w(TAG, "自动开启无障碍未成功：${result.detail}")
                }
            }.onFailure {
                AppLog.w(TAG, "自动开启无障碍异常：${it.javaClass.simpleName}")
            }
        }

        _capabilities.value = CaptureCapabilities(
            rootAvailable = root.available,
            rootDetail = root.detail,
            shizukuReady = shizuku,
            adbReady = AdbAuthorization.isConnected(),
            accessibilityReady = SthKeyAccessibilityService.isConnected(),
        )
    }

    /*
     * ============================================================
     * 内部实现
     * ============================================================
     */

    private fun stopInternal() {
        AppLog.i(TAG, "停止采集")
        unregisterGamepadSemanticChannel()
        resetGamepadSemanticState("停止采集")
        stopGamepadMonitor()
        /*
         * ⚠️ 触摸采集也要停 —— 它读的是同一类权限（`/dev/input`），
         * 采集都停了还留着它只是白占一个 helper 进程。
         *
         * ⚠️ 顺便把"这次解析出来的通道"清掉:下次 start 会重新解析，
         * 留着旧的会在通道变化（用户从 root 换成 Shizuku）时用错一条。
         */
        if (TouchCapture.isRunning()) TouchCapture.stop()
        resolvedTouchLauncher = null
        runCatching { source?.stop() }
            .onFailure { AppLog.w(TAG, "停止输入源出错：${it.javaClass.simpleName}") }
        source = null

        /*
         * 关键：必须清空按键状态，否则设备断开时会留下"卡住的键"
         *
         * ⚠️ 这几行**以前是各自重复写了两遍**的（`source?.stop()` 也是）——
         * 那是一次改动的残留。重复本身无害（都是幂等的），但会让后来人
         * 以为是"两件不同的事"，所以清掉。
         */
        keyState.clear()
        CaptureSession.clearKeys()
        /* 手柄的轴状态也要清 —— 否则悬浮窗上会留着"最后推到的位置" */
        activeStickCodes = emptySet()
        CaptureSession.clearSticks()
        CaptureSession.updateChannel(null)
        CaptureSession.updateState(CaptureState.IDLE, "未监听")

        /*
         * ⚠️ **扳机门闩也必须清** —— 这一条以前漏了，而它正是
         * "停止监听再重新开始，LT/RT 还是卡在按下状态"的原因:
         * 门闩留着旧值，重启后第一帧就与真实值对不上，于是再也不发事件。
         * 见 [resetTriggerState] 的注释。
         *
         * ⚠️ 必须放在**所有状态清理之后、且 monitor 已经完全停掉之后**
         * （[stopGamepadMonitor] 在最上面）。反过来的话，还没退出的读线程
         * 会在我们复位之后又写一次门闩 —— **那正好又会造出一个卡住的状态**。
         */
        resetTriggerState("停止采集")
    }

    /**
     * 执行一次启动。
     *
     * @return 是否成功开始读取
     */
    private suspend fun startOnce(): Boolean {
        val prefs = this.prefs ?: run {
            AppLog.e(TAG, "尚未初始化（prefs 为空），无法启动采集")
            CaptureSession.updateState(CaptureState.FAILED, "采集未初始化")
            return false
        }

        // 1. 探测能力并解析实际通道
        val rootProbe = RootProbe.probe()
        val shizukuReady = ShizukuBridge.isPermissionGrantedSafe()
        val capabilities = CaptureCapabilities(
            rootAvailable = rootProbe.available,
            rootDetail = rootProbe.detail,
            shizukuReady = shizukuReady,
            adbReady = AdbAuthorization.isConnected(),
            /*
             * ⚠️ **每次启动都现探**，不要缓存。
             *
             * ⚠️ 用户随时可能在系统设置里关掉无障碍 ——
             * 拿着启动时的快照做决定，就会出现"采集以为能用、实际收不到事件"。
             */
            accessibilityReady = SthKeyAccessibilityService.isConnected(),
        )
        _capabilities.value = capabilities

        val resolved = resolveCaptureMode(prefs.keyMode, capabilities)
        AppLog.i(
            TAG,
            "通道解析：请求 ${prefs.keyMode.label} → 实际 ${resolved.mode.label}（${resolved.reason}）",
        )

        /*
         * 2. 分通道启动。
         *
         * ⚠️ **这里不再准备设备列表**。
         *
         * 老实现要按通道分别处理"谁来列 `/dev/input`"：
         * root 自己 `su -c ls`，Shizuku 则**根本没有权限 ls**
         * （主应用不是 shell 身份），得让输入源自己去远端扫。
         * 两套逻辑走错一边就直接失败。
         *
         * 现在两条通道都是全局监听（`getevent -t` 不带设备参数），
         * 设备清单由 `getevent` 自己枚举并通过公告给出 ——
         * 那层"谁来列设备"的分叉整个消失了。
         */
        if (resolved.mode == KeyMode.SHIZUKU) {
            if (!shizukuReady) {
                CaptureSession.updateState(
                    CaptureState.FAILED,
                    "Shizuku 未授权或未运行，请到引导页 / 调试页完成授权",
                )
                return false
            }
            /*
             * ============================================================
             * ⚠️ 手柄 monitor 在 Shizuku 通道**也要启动**（这里曾经漏了）
             * ============================================================
             * 用户的原话:"我现在自己用 shizuku 也用不了摇杆那些，
             * 扳机键也用不了……只能检测字母键，摇杆和其他键无反应"。
             *
             * 根因:手柄的**轴**（`EV_ABS`）只有原生 helper 提供
             * （见 [GamepadNativeMonitor] 的说明），而那个 helper
             * 以前只在 root 分支启动、且写死走 `su` —— 于是 Shizuku 用户
             * 的摇杆与扳机**永远不动**，按键却正常（那走 `getevent`）。
             *
             * ⚠️ Shizuku 的 shell 身份**本来就能读 `/dev/input`** ——
             * 证据就是下面那条 `getevent` 在无 root 时跑得好好的。
             * 所以缺的从来不是权限，只是没人用 Shizuku 去起 helper。
             *
             * ⚠️ 只换 [GamepadProcessLauncher]，**命令一字不改** ——
             * 复制到 `/data/local/tmp` + `chmod 700` + `exec`
             * 这套流程两条通道通用（`/data/local/tmp` shell 也可写）。
             */
            startGamepadMonitor(ShizukuGamepadLauncher(), gamepadFallbacks("Shizuku"))
            /*
             * ⚠️ 触摸采集用**同一个** launcher（同一条通道）。
             * 它不一定需要（没有触屏窗口时 [touchNeeded] 是 false），
             * [syncTouchCapture] 会自己判断 —— 这里只负责把
             * "这次解析出来的通道"告诉它。
             */
            resolvedTouchLauncher = ShizukuGamepadLauncher()
            syncTouchCapture()
            return startSource(ShizukuGeteventInputSource(), "Shizuku 直连")
        }

        if (resolved.mode == KeyMode.ADB) {
            if (!AdbAuthorization.isConnected()) {
                CaptureSession.updateState(
                    CaptureState.FAILED,
                    "ADB 未连接，请到引导页 / 采集通道页完成授权",
                )
                return false
            }
            startGamepadMonitor(AdbGamepadLauncher(), gamepadFallbacks("ADB"))
            resolvedTouchLauncher = AdbGamepadLauncher()
            syncTouchCapture()
            return startSource(
                ShizukuGeteventInputSource(
                    launcher = AdbShellLauncher(),
                    channel = CaptureChannel.ADB,
                ),
                "ADB 直连",
            )
        }

        /*
         * ============================================================
         * 无障碍通道
         * ============================================================
         * ⚠️⚠️ 这一支**不启动** getevent / 手柄 monitor / 触摸采集 ——
         * 它们**全都需要 `/dev/input`**，而纯无障碍读不到。
         *
         * ⚠️ 硬要启也是一样的结果:起个进程、读不到东西、白耗电，
         * 而且会让状态卡显示"监听中"却什么反应都没有 —— 那种**假成功**
         * 比明确失败更难查。
         */
        if (resolved.mode == KeyMode.ACCESSIBILITY) {
            /*
             * ⚠️ 再确认一次服务连着。
             *
             * ⚠️ 上面的 capabilities 是刚探的，但中间可能隔了一瞬 ——
             * 用户真在那一刻关掉无障碍的话，这里要给出**准确的**提示，
             * 而不是让 [AccessibilityInputSource] 静默失败。
             */
            if (!SthKeyAccessibilityService.isConnected()) {
                CaptureSession.updateState(
                    CaptureState.FAILED,
                    "无障碍服务未开启，请在系统设置 → 无障碍里启用 sth key",
                )
                return false
            }
            return startSource(AccessibilityInputSource(), "无障碍")
        }

        /*
         * ⚠️ root 现在**不再需要预先扫设备**。
         *
         * `getevent -lt` 自己会枚举全部设备、并在热插拔时打印公告 ——
         * 那正是这次改造的目的。原来那趟 `su -c ls /dev/input/event*`
         * 不但多余，还有一个坏后果：**扫不到设备就报失败**，
         * 而"现在没有设备"和"读不了设备"是两回事 ——
         * 用户完全可能先开监听、再插手柄（这正是热插拔要支持的场景）。
         *
         * 所以只检查 root 可用性，设备清单交给 `getevent`。
         */
        return when (resolved.mode) {
            KeyMode.ROOT -> {
                if (!rootProbe.available) {
                    CaptureSession.updateState(CaptureState.FAILED, "未检测到 root，无法读取按键")
                    return false
                }
                /*
                 * ⚠️ 手柄 monitor 与 `getevent` **并行**启动。
                 *
                 * 它是独立的一条链：`getevent` 管键盘鼠标，native monitor
                 * 管手柄的摇杆与扳机。两者失败互不影响 ——
                 * 手柄起不来时键鼠仍然工作。
                 *
                 * ⚠️ Shizuku 通道在**上面**也启动了同一个 monitor，
                 * 只是换成 [ShizukuGamepadLauncher]（见那边的说明）。
                 */
                startGamepadMonitor(RootGamepadLauncher(), gamepadFallbacks("root"))
                /* ⚠️ 触摸采集同一条通道，见上面 Shizuku 分支的说明 */
                resolvedTouchLauncher = RootGamepadLauncher()
                syncTouchCapture()
                startSource(RootInputSource(), "root")
            }

            // Shizuku 与 AUTO 在上面已处理；这里只是穷尽分支
            else -> {
                CaptureSession.updateState(
                    CaptureState.FAILED,
                    "采集通道解析异常：${resolved.mode.label}",
                )
                false
            }
        }
    }

    /**
     * 启动一个输入源并把状态登记进 [CaptureSession]。
     *
     * root 与 Shizuku 的差别只在"谁去起那个进程"，启动后的状态维护
     * 完全一样，所以这段逻辑共用 —— 以后加手柄/触屏也走这里。
     *
     * ⚠️ **没有 `devicePaths` 参数**，这是刻意的：全局监听
     * （`getevent -t` 不带设备参数）下设备清单由 `getevent` 自己枚举
     * 并通过公告给出，外部预扫一遍不但多余，还**立刻就过时**。
     */
    private fun startSource(
        inputSource: InputSource,
        label: String,
    ): Boolean {
        if (source?.isRunning() == true) {
            AppLog.d(TAG, "输入源已在运行")
            return true
        }

        keyState.clear()
        CaptureSession.clearKeys()
        heldKeys.releaseAll()

        source = inputSource
        CaptureSession.updateChannel(inputSource.channel)

        AppLog.i(TAG, "启动 $label 输入源")

        inputSource.start(
            onEvent = ::handleEvent,
            onError = { message ->
                // 回调在读取线程上：StateFlow 线程安全，直接写即可
                AppLog.w(TAG, "$label 输入源报错：$message")
                CaptureSession.updateState(CaptureState.FAILED, message)
            },
        )

        /*
         * 设备数由**输入源自己报**（如果它支持）。
         *
         * ⚠️ 不能改成"启动前扫一遍、用那个数字"：全局监听下设备清单是
         * `getevent` 给的，而且热插拔时会变 —— 用启动那一刻的数字，
         * 用户会看到"插了手柄但界面还写着 3 个设备"。
         */
        deviceCountJob?.cancel()
        deviceCountJob = inputSource.deviceCount?.let { flow ->
            scope.launch {
                flow.collect { count -> CaptureSession.updateDeviceCount(count) }
            }
        }

        /*
         * Shizuku 通道是**异步**的（要先发 Binder 事务把远端进程起起来），
         * 此刻不可能已经就绪，所以这里不判死、也不轮询观察：
         *
         * 状态由输入源自己负责 —— 连上并读到设备公告之后它会把状态标成
         * RUNNING，失败则通过 onError 回调上报，在这里被标成 FAILED。
         *
         * 之所以不在控制器里轮询：源自己最清楚每一步的结果，
         * 控制器再猜一遍只会出现两处状态互相覆盖的问题。
         */
        if (inputSource.channel == CaptureChannel.SHIZUKU) {
            CaptureSession.updateState(
                CaptureState.STARTING,
                "正在连接 Shizuku 服务…",
            )
            return true
        }

        if (!inputSource.isRunning()) {
            source = null
            return false
        }

        /*
         * 全局监听下**启动那一刻还不知道有几个设备** —— 公告随后才到，
         * 条数由上面那个 deviceCount 订阅更新。所以说"正在监听"
         * 而不是"正在监听 N 个"。
         */
        CaptureSession.updateState(
            CaptureState.RUNNING,
            if (inputSource.deviceCount != null) {
                "正在监听输入设备"
            } else {
                "正在监听"
            },
        )
        AppLog.i(TAG, "$label 采集已启动（设备清单由 getevent 公告给出）")
        return true
    }

    /**
     * 处理一条输入事件（**运行在设备读取线程上**）。
     *
     * 这里只做状态计算，不碰任何 UI：算完写进线程安全的 StateFlow 即可。
     * 旧版这里是 `mainHandler.post { ... }`，每来一个事件切一次线程，
     * 高频输入下开销很可观 —— 现在不需要了。
     */
    private fun handleEvent(event: InputEvent) {
        when {
            /*
             * ⚠️ 这个分支必须**排在 isKey 之前**。
             *
             * `EV_DEVICE_GONE` 是读取源发明的信号（不是内核事件），
             * 表示"某个输入设备没了"。它要在这里把**那个设备持有的键**
             * 释放掉 —— 设备可能在按键还按着时被拔掉，内核不会补发 UP，
             * 不释放的话那个键会永久卡在按下态。
             *
             * 排在前面的原因：这个事件的 `code` / `value` 没有按键语义，
             * 落进 `isKey` 分支会往 [keyState] 里写垃圾。
             */
            event.type == InputEvent.EV_DEVICE_GONE -> {
                val released = heldKeys.releaseDevice(event.device.orEmpty())
                if (released.isNotEmpty()) {
                    released.forEach { code -> keyState.update(code, InputEvent.VALUE_UP) }
                    CaptureSession.setPressedKeys(keyState.snapshot())
                    AppLog.i(TAG, "设备 ${event.device} 断开，释放了 ${released.size} 个按键状态")
                }
            }

            /*
             * 手柄设备的原始 EV_KEY **一律丢掉**：按键统一由"语义合并通道"
             * （Android KeyEvent + 原生掩码）负责。
             *
             * ⚠️ 不丢的话，顺序键位设备的原始码会再触发一次错误按键
             * （LB 原始码 0x134 会被当成 X），跟合并通道打架。
             */
            event.isKey && isGamepadDeviceEvent(event) -> Unit

            event.isKey -> handleKeyEvent(event)

            event.isRelative -> {
                /*
                 * 鼠标移动：Live2D 样式用它驱动猫的头 / 眼球 / 鼠标位置。
                 *
                 * 按键样式用不到它（所以这条分支以前是空的），但照样要收集 ——
                 * 采集层不该知道当前是哪种样式在用，否则又变成"按样式分支"。
                 */
                when (event.code) {
                    InputEvent.REL_X -> CaptureSession.addMouseMotion(event.value, 0)
                    InputEvent.REL_Y -> CaptureSession.addMouseMotion(0, event.value)
                }
            }

            event.isSync -> {
                // 一帧结束：当前按事件即时更新，不需要按帧聚合
            }
        }
    }

    /**
     * 手柄的轴状态（**由原生 monitor 喂进来**）。
     *
     * ============================================================
     * ⚠️ 这里曾经有一整套 Kotlin 侧的轴解析，已经全部删掉
     * ============================================================
     * 删掉的是:`DeviceCapabilities` 探测（`getevent -i`）、
     * `AxisNormalizer`（中点校准 + 死区 + 归一化）、
     * `InputDeviceProbe`（启动探测 + 热插拔补探）、
     * 以及本文件里的 `handleAxisEvent` / `axisRangeFor` / 那一堆诊断日志。
     *
     * **为什么删**:那套东西解决的是"`getevent` 不告诉你轴范围"这个
     * 根本问题，而在用户设备上反复出错:
     *
     * 1. 探测时机不对 → 用"假定范围"顶着，读出来的值是错的；
     * 2. 中点校准不可靠 → **松手后拇指偏向一个角落**（反复复现）；
     * 3. 左右摇杆的轴位置不固定、按键与摇杆可能在不同节点；
     * 4. 没有 SYN 聚合 → 一次物理动作触发好几个回调，动画被反复打断。
     *
     * 原生 monitor 用 ioctl 从根上解决了这些（见 `GamepadNativeProtocol`
     * 的类注释），所以那 900 行 Kotlin **一行都不需要了**。
     *
     * ⚠️ **不要再在 Kotlin 侧加"补偿性"逻辑**（比如自己再校一次中点、
     * 再钳一次范围）—— 那会把 native 已经做对的事情弄坏，
     * 而且两个地方各改一半时没人能说清哪个是对的。
     */
    fun setGamepadStick(axis: Int, value: Float) {
        val s = CaptureSession.sticks.value
        when (axis) {
            GamepadNativeMonitor.AXIS_LEFT_X -> CaptureSession.setLeftStick(value, s.ly)
            GamepadNativeMonitor.AXIS_LEFT_Y -> CaptureSession.setLeftStick(s.lx, value)
            GamepadNativeMonitor.AXIS_RIGHT_X -> CaptureSession.setRightStick(value, s.ry)
            GamepadNativeMonitor.AXIS_RIGHT_Y -> CaptureSession.setRightStick(s.rx, value)

            /*
             * ============================================================
             * 扳机：模拟轴 → 当成按键上报
             * ============================================================
             * ⚠️ **扳机在手柄上不是按键**（这段踩过坑，见下面）。
             *
             * evdev 里:
             *
             * | 东西 | 怎么报 |
             * |---|---|
             * | LB / RB（肩键） | **按键** `BTN_TL` / `BTN_TR` |
             * | LT / RT（扳机） | **模拟轴** `ABS_Z` / `ABS_RZ`（`0..255`，或 `0..1023`） |
             *
             * 而 native 协议把它们分得更清楚:
             *
             * ```
             * GAMEPAD lx ly rx ry lt rt buttons
             *                  ↑  ↑   ↑
             *                  |  |   位掩码（位 6/7 = LB/RB）
             *                  |  右扳机 0..1000
             *                  左扳机 0..1000
             * ```
             *
             * ⚠️ 所以我们**不能**把 LT/RT 绑成 `BTN_TL` / `BTN_TR` ——
             * 那是 **LB / RB**。绑错的表现在用户那里就是:
             * "配置里写的是 LT/RT，按下去亮的却是 LB/RB"。
             *
             * ============================================================
             * 怎么把"轴"变成"按键"
             * ============================================================
             * 屏幕上的 LT/RT 是**二进制指示器**（亮 / 不亮），而扳机是连续值。
             * 用**过阈值**来判定，阈值取一半（真实手柄的"半按"位置）。
             *
             * 这样做而不是"让 UI 直接读扳机轴"的理由:
             * **渲染层只认 `pressedCodes`**。在采集层把轴折成按键，
             * 键盘样式、手柄样式、CPS 统计、设备记账就全都自动能用，
             * 不需要为扳机再开一条通道。
             */
            GamepadNativeMonitor.AXIS_TRIGGER_LEFT -> emitTrigger(
                code = KeyCodes.PSEUDO_KEY_TRIGGER_LEFT,
                value = value,
            )

            GamepadNativeMonitor.AXIS_TRIGGER_RIGHT -> emitTrigger(
                code = KeyCodes.PSEUDO_KEY_TRIGGER_RIGHT,
                value = value,
            )
        }
    }

    /**
     * 扳机过阈值时发一条"按下 / 抬起"。
     *
     * ⚠️ **只在跨越阈值时发事件**，不是每次轴变化都发 ——
     * 扳机在 `0..1000` 之间连续抖动，每次都发会让 CPS 统计飞涨。
     *
     * 状态记在 [triggerDown] 里（每个扳机一位），所以反复经过阈值
     * 只会产生成对的 down / up。
     */
    /**
     * 扳机的过阈值判定 —— **每次拿到扳机值都调**，不是"只在变化时"。
     *
     * ============================================================
     * ⚠️⚠️ 为什么改成"持续对账"而不是"边沿判定"
     * ============================================================
     * 老实现是纯粹的**边沿判定**:只在"跨越阈值"那一下发事件，
     * 状态记在 [triggerDown] 那个锁存里。
     *
     * 那种结构的致命弱点是:**锁存一旦被脏数据顶上去，就再也没有
     * 任何东西来纠正它** —— 后续的真实值每次都被判定成"没有变化"，
     * 于是一条事件都不发。用户看到的正是这个:"LT/RT 一直显示按下、
     * 按下去反而显示未按下、重启监听都没用"。
     *
     * 脏数据来自手柄**开机那一小段**:native 侧在对多轴活动做能力重探，
     * 期间会吐出一串不可信的轴值。用户的原话:"单独动哪个摇杆都不会有事，
     * **两个一起动就会复现**"。而 native 是预编译的 `.so`，那个源头
     * **我们改不了** —— 所以只能让这一侧**自愈**。
     *
     * ============================================================
     * 现在的做法:每一次都对账
     * ============================================================
     * 以**真实值**为准，把 [triggerDown] 那个锁存当成"我们上次报了什么"，
     * 两者不一致就补一条事件。于是:
     *
     * - 脏数据顶上去 → 真实值回来时**立刻**被纠正（不再依赖边沿）；
     * - 出任何异常（漏事件、顺序错乱、锁存漂了）→ **下一帧自愈**；
     * - 幂等由 [setGamepadButton] 保证，所以"对账"**不会**产生重复事件。
     *
     * ⚠️ 每帧都调不等于每帧都发事件 —— 只在**确实不一致**时才发。
     * 按住扳机不动时，`down` 与锁存一致，这里是空转。
     */
    private fun emitTrigger(code: Int, value: Float) {
        val down = value >= TRIGGER_THRESHOLD
        /* 位 0 = 左扳机，位 1 = 右扳机 */
        val bit = if (code == KeyCodes.PSEUDO_KEY_TRIGGER_LEFT) 1 else 2

        /*
         * ⚠️ 用 **CAS 循环**而不是 `get()` + `set()`。
         *
         * 这个锁存有两个写入者:本函数（monitor 的读线程）与
         * [resetTriggerState]（"手柄就绪"回调 —— 可能是**另一次会话的新线程**，
         * 旧线程还没退干净时两边会重叠）。非原子的 get-then-set 会让
         * "读到的旧值"与"写回时的实际值"不一致，那**正好又会造出一个
         * 卡住的锁存** —— 也就是刚修掉的那个 bug。
         */
        while (true) {
            val wasDown = triggerDown.get()
            if (down == (wasDown and bit != 0)) return
            val next = if (down) wasDown or bit else wasDown and bit.inv()
            if (triggerDown.compareAndSet(wasDown, next)) {
                setGamepadButton(code, down)
                return
            }
        }
    }

    /** 扳机的"按下"状态，位 0 = 左、位 1 = 右 */
    private val triggerDown = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * 把两个扳机的门闩**清零**，并抬起还留在 `pressedCodes` 里的扳机键码。
     *
     * ============================================================
     * ⚠️⚠️ 为什么必须有这个函数（这里漏了，导致一个很难描述的真机 bug）
     * ============================================================
     * 用户的原话:"我插上拓展坞后，手柄还没启动，然后我手动按开关启动手柄，
     * 会有一小段时间开机，这一段时间，如果我着急动了摇杆，就会导致手柄开机
     * 之后，悬浮窗上 LT 与 RT 被**一直识别成按下状态**……按 LT、RT 也不能恢复，
     * 而是一种相反的状态……重启监听都没用，只能划掉后台才能恢复"。
     *
     * 成因是一条**没有出口的锁存**:
     *
     * 1. 手柄开机的那一小段时间会连续上报**抖动的轴值**（所以"着急动摇杆"
     *    才会触发 —— 那段窗口里轴数据本来就在乱跳）；
     * 2. 扳机是**过阈值**判定（见 [emitTrigger]），抖动值跨过阈值就把
     *    [triggerDown] 的那一位**永久置上**；
     * 3. [triggerDown] **以前从来没有任何地方重置**。于是手柄真正就绪、
     *    真实值回到 0 时，`down(false) == wasDown(已置位 → true)` 成立 →
     *    [emitTrigger] **直接 return，一条事件都不发**；
     * 4. `pressedCodes` 里那两位就一直留着 → LT/RT 永远显示按下；
     * 5. **"重启监听"救不回来**：[triggerDown] 是采集控制器的字段，
     *    [stopInternal] 只清了 `keyState` 与摇杆，**没清它**；
     * 6. **"按下显示未按下、松开显示按下"** 正是"锁存位卡住"的典型表现:
     *    状态机与真实状态差了一次翻转之后，每一条事件都被反向解读。
     *
     * ============================================================
     * 为什么在"手柄就绪"时调用（而不是加一个手动按钮）
     * ============================================================
     * 手柄**每次**就绪都是一个干净的起点 —— 那一刻逻辑上没有任何扳机是按下的。
     * 清掉门闩之后，紧随其后的第一条 `GAMEPAD` 行会带上**真实**的扳机值，
     * 于是 `down != wasDown` 成立，状态**自然就同步到真值**了
     * （按着就亮、没按就不亮），不需要我们猜。
     *
     * ⚠️ 顺带把 `pressedCodes` 里的扳机键码也抬起 —— 否则"手柄开机时扳机
     * 恰好是脏值、之后又没再上报"的情况下，那两个键码会一直卡在按下集合里。
     *
     * ⚠️ 幂等:本来就没按下时什么都不做（不发多余事件）。
     */
    private fun resetTriggerState(reason: String) {
        if (triggerDown.getAndSet(0) == 0) return

        AppLog.i(TAG, "复位扳机状态（$reason）")
        setGamepadButton(KeyCodes.PSEUDO_KEY_TRIGGER_LEFT, down = false)
        setGamepadButton(KeyCodes.PSEUDO_KEY_TRIGGER_RIGHT, down = false)
    }

    /**
     * 手柄按键（**由原生 monitor 喂进来**）。
     *
     * ⚠️ 走的是**与键盘完全相同**的那条路（[handleKeyEvent]）——
     * 这样 CPS 统计、设备记账、按下动画全都不用为手柄写第二份。
     *
     * 这也意味着 `pressedCodes` 里同时装着键盘键码与手柄键码，
     * 而消费方（按键组件 / 手柄组件）按**键码**取用，不需要知道来源。
     *
     * ============================================================
     * ⚠️⚠️ **幂等**:状态没变就直接返回，绝不发重复事件
     * ============================================================
     * 这不是优化，是**修一个真机 bug 的必要条件**。
     *
     * [handleKeyEvent] 会把这个键记进 [heldKeys]，而 [HeldKeyTracker]
     * 是**按引用计数**的:
     *
     * ```
     * DOWN → byDevice[device] = 计数 + 1
     * UP   → byDevice[device] = 计数 - 1，归零才真正释放
     * ```
     *
     * 所以**重复发同一条 DOWN 会把计数顶上去，而一个 UP 只还原 1** ——
     * 计数再也回不到 0，这个键**从此不会被释放**。
     *
     * 用户遇到的就是这个（原话）:"手柄开机之后，悬浮窗上 LT 与 RT 被
     * **一直识别成按下状态**……重启监听都没用，只能划掉后台才能恢复"
     * （`stopInternal` 会 `heldKeys.releaseAll()` 并重建，所以划掉后台能好）。
     *
     * ⚠️ 重复 DOWN 至少有三个来源，**都堵在这里最省事**:
     * 1. 手柄开机那一小段上报**抖动的扳机值**，反复跨越阈值 →
     *    [emitTrigger] 每次都发一条 DOWN；
     * 2. [resetTriggerState] 发的"抬起"刚好落在真实状态仍是按下的时候 →
     *    下一次真实状态又发一条 DOWN；
     * 3. 摇杆/按键与扳机共用 `device = null`（空串）这一个计数器，
     *    互相之间也会把计数垫高。
     *
     * ⚠️ 读 [keyState] 判断而不是自己再维护一份"上次发过什么":
     * 那份影子状态迟早会与 `keyState` / `heldKeys` 漂开，而**漂开就是
     * 又一个永久卡键**。`keyState` 本身就是那个唯一真源。
     */
    fun setGamepadButton(code: Int, down: Boolean) {
        /*
         * ⚠️ `keyState.snapshot()` 每次都要复制整个集合。
         * 手柄按键的频率（摇杆每帧一条 `GAMEPAD` 行，但按键只在变化时才调这里）
         * 远低于键盘，所以这点开销可以忽略 —— 换来的是"永远不会重复发"。
         */
        val alreadyDown = code in keyState.snapshot()
        if (alreadyDown == down) return

        handleKeyEvent(
            InputEvent(
                type = InputEvent.EV_KEY,
                code = code,
                value = if (down) InputEvent.VALUE_DOWN else InputEvent.VALUE_UP,
                /*
                 * ⚠️ 设备路径传 null。
                 *
                 * 手柄按键不由 `getevent` 那条路送来，没有 evdev 节点路径；
                 * 而 [heldKeys] 的"设备拔出时释放按键"依赖路径。
                 *
                 * 传 null 的后果是:手柄按键会被记在"路径未知"名下，
                 * 于是**任何设备拔出都会释放手柄的按键** —— 那正是我们
                 * 想要的行为（手柄拔了，它按着的键就该灭）。
                 */
                device = null,
            ),
        )
    }

    /** 手柄断开:清掉它留下的轴状态（按键由 [GamepadNativeMonitor] 自己发 UP） */
    fun clearGamepadAxes() {
        activeStickCodes = emptySet()
        CaptureSession.clearSticks()
    }

    /* ============================================================
     * 手柄摇杆八段式
     * ============================================================ */

    /**
     * 上一次已经触发过的摇杆方向码。
     *
     * ⚠️ 只有**变化**时才记 CPS —— 每帧都记的话按住一秒就是几十次假 CPS。
     * 与真实按键的边沿计数是同一个语义。
     */
    @Volatile
    private var activeStickCodes: Set<Int> = emptySet()

    /**
     * 按**当前完整摇杆状态**重算八段式方向；有新增方向就记一次 CPS。
     *
     * ⚠️ 由 [GamepadNativeMonitor.onStickFrame] 在**一帧的轴都到齐之后**调用，
     * 不能按单轴调用（否则斜推会产生"右 → 右上"两个假方向）。
     *
     * ⚠️ CPS 走 `recordCpsClick` —— 它内部用 `cpsBucketOf`：
     * 自定义 Key 会把摇杆方向记进 `@code:<内部码>` 桶，与显示侧同一个函数。
     */
    private fun refreshStickDirections() {
        val s = CaptureSession.sticks.value
        val next = StickDirectionCodes.activeCodes(s.lx, s.ly, s.rx, s.ry)
        if (next == activeStickCodes) return

        val added = next - activeStickCodes
        activeStickCodes = next
        CaptureSession.setStickDirections(next)

        if (added.isEmpty()) return
        val ctx = appContext ?: return
        added.forEach { code ->
            /* 与物理键同一条路:按配置的 CPS 桶记，全局计数器也同步维护 */
            recordCpsClick(ctx, code).forEach { bucket ->
                CaptureSession.cps.recordClick(bucket)
            }
        }
    }

    /* ============================================================
     * 原生手柄 monitor 的启停
     * ============================================================ */

    @Volatile
    private var gamepadMonitor: GamepadNativeMonitor? = null

    /* ============================================================
     * 手柄按键"语义合并"（与 Axon 对齐）
     *
     * ============================================================
     * 为什么要合并两路
     * ============================================================
     * - 原生 helper（evdev）能给出**物理**按键位，但它的映射表是按标准
     *   Xbox 布局写死的，遇到厂商变体就会错位/丢键；
     * - Android `KeyEvent` 有**语义**（LB 就是 BUTTON_L1），但拿不到纯轴。
     *
     * Axon 的做法是把两路都归一成 `GamepadBit` 掩码再合并：
     * Android 已识别过的位覆盖原生位，另外用原生"最近变化快照"校正
     * "LB 被 Android 报成 BUTTON_X"这类别名。这里照抄同一套。
     * ============================================================ */

    /** 合并状态的锁（原生读到按键在 helper 线程，KeyEvent 在系统线程） */
    private val gamepadSemanticLock = Any()

    /** 原生（evdev）掩码，已是 `GamepadBit` 语义位 */
    private var rawGamepadButtons = 0

    /** 额外来源（如 Vader USB 背键通道），直接并入原生 */
    private var extraGamepadButtons = 0

    /** Android `KeyEvent` 累计的按下位 */
    private var androidGamepadButtons = 0

    /** Android 已经"认识"过的位（决定合并时覆盖谁） */
    private var androidGamepadKnownMask = 0

    /** 上一次合并结果（只在变化时发按键事件） */
    private var mergedGamepadButtons = 0

    /** 上一次已经发给采集层的按键码集合（用来算边沿） */
    private val pressedGamepadCodes = mutableSetOf<Int>()

    /** 原生掩码最近一次变化（校正 Android 别名用，语义同 Axon） */
    private var recentRawChangedMask = 0
    private var recentRawSnapshot = 0
    private var recentRawChangedAt = 0L

    /** 这台手柄是不是"通用 HID 顺序键位"（原生掩码要先换回标准位） */
    @Volatile
    private var legacyRawMaskLayout: Boolean = false

    /** 原生 profile 里是否带 `dunefox-l1-fix`（BTN_THUMB2 实际是 L1） */
    @Volatile
    private var legacyThumb2AsL1: Boolean = false

    /** 手柄语义通道是否已注册到无障碍服务 */
    @Volatile
    private var gamepadSemanticRegistered: Boolean = false

    /**
     * 当前兼容模式（用户可在「采集通道」页切换，默认 AUTO）。
     *
     * 合并策略见 [GamepadButtonResolver.merge]；切换后**立即生效**并重算一次，
     * 出现"某键串位/没反应"时用户可以自己试试别的模式。
     */
    @Volatile
    private var gamepadCompatMode = GamepadButtonResolver.CompatibilityMode.AUTO

    /** 无障碍服务的回调（只在服务连着时才会被调用） */
    private val gamepadKeyListener = GamepadKeyListener { event ->
        onGamepadKeyEvent(event)
    }

    /**
     * 现在有没有**触屏样式**的窗口开着（由 `OverlayService` 告知）。
     *
     * ⚠️ 默认 `false`:没有窗口当然不需要触摸采集。
     */
    @Volatile
    private var touchNeeded: Boolean = false

    /**
     * 触摸采集该走哪条通道 —— 与手柄同一次解析的结果。
     *
     * ⚠️ 存下来而不是每次重判:重判会得到"可能不同"的答案
     * （能力探测有缓存/时机差异），于是出现"采集走 Shizuku、
     * 触屏走 root"这种用户解释不了的状态。
     *
     * ⚠️ `null` = 采集还没起来过、通道还没解析 ——
     * 那时 [syncTouchCapture] 只记一条日志，等 [startOnce] 设好后再起。
     */
    @Volatile
    private var resolvedTouchLauncher: GamepadProcessLauncher? = null

    /**
     * 启动原生手柄 monitor。
     *
     * ============================================================
     * ⚠️ 它是**独立于 `getevent` 那条路**的第二个输入源
     * ============================================================
     * | 来源 | 负责 |
     * |---|---|
     * | `getevent`（[RootInputSource]） | 键盘、鼠标 |
     * | 本 monitor（native） | **手柄的摇杆、扳机、按键** |
     *
     * 两条同时跑，各管一半。**不合并成一条**是因为手柄需要的
     * 轴能力查询（`ioctl EVIOCGABS`）是 `getevent` 给不了的 ——
     * 硬要合并就得回到那套"探测 + 假定范围"的老路（踩过的坑）。
     *
     * ⚠️ **失败不算采集失败**：手柄起不来时键盘鼠标仍然工作，
     * 所以这里只记日志、不改 `CaptureState`。用户看到的是
     * "键鼠正常、手柄没反应"，而不是整个采集红掉。
     *
     * ============================================================
     * ⚠️ [launcher] 决定"谁去起 helper" —— 两条通道都要调它
     * ============================================================
     * | 通道 | launcher | 起进程的方式 |
     * |---|---|---|
     * | root | [RootGamepadLauncher] | `su -c` |
     * | Shizuku | [ShizukuGamepadLauncher] | 远端 `sh -c`（复用 [ShizukuShell]） |
     *
     * ⚠️ 这里**必须传参、不能有默认值**:有默认值的话，将来新增一条通道时
     * 会静默地用了错误的 launcher（手柄没反应，但看不出哪里错了）。
     */
    /**
     * 主通道起不来时的备用通道。
     *
     * 手柄 helper 和采集通道可以不同：比如 getevent 走 ADB，轴仍可以用 Shizuku
     * 起 helper。这样某一条 shell 暂时失效时，摇杆/扳机不会直接没反应。
     */
    private fun gamepadFallbacks(primary: String): List<GamepadProcessLauncher> = buildList {
        if (primary != "ADB" && AdbAuthorization.isConnected()) add(AdbGamepadLauncher())
        if (primary != "Shizuku" && com.something.sthkey.capture.shizuku.ShizukuShell.hasPermission()) {
            add(ShizukuGamepadLauncher())
        }
        if (primary != "root" && capabilities.value.rootAvailable) add(RootGamepadLauncher())
    }

    private fun startGamepadMonitor(
        launcher: GamepadProcessLauncher,
        fallbackLaunchers: List<GamepadProcessLauncher> = emptyList(),
    ) {
        if (gamepadMonitor?.isRunning() == true) return

        val context = appContext ?: return

        val monitor = GamepadNativeMonitor(
            context = context,
            launcher = launcher,
            fallbackLaunchers = fallbackLaunchers,
            onReady = { detail ->
                AppLog.i(TAG, "手柄已连接：$detail")
                /*
                 * ⚠️ 手柄每次就绪都重新同步扳机状态 —— 这是那个"LT/RT 卡在
                 * 按下状态、重启监听也救不回来"的 bug 的修复点。
                 * 完整成因见 [resetTriggerState] 的注释。
                 */
                resetTriggerState("手柄就绪")
                /* 原生 profile 告诉我们的两个厂商特征 */
                legacyThumb2AsL1 = detail.contains("dunefox-l1-fix")
                legacyRawMaskLayout = detectLegacyRawMaskLayout()
            },
            onDisconnected = {
                /* 断开时把轴归零，避免摇杆停在最后的位置 */
                clearGamepadAxes()
                /* 原生按键位也要归零，否则合并层会以为还按着 */
                onGamepadRawMask(0)
            },
            onButtonsMask = ::onGamepadRawMask,
            onAxis = ::setGamepadStick,
            /* ⚠️ 一帧的轴都到齐后再算八段式方向（见 refreshStickDirections） */
            onStickFrame = ::refreshStickDirections,
        )

        val error = monitor.start()
        if (error != null) {
            AppLog.w(TAG, "手柄 monitor 启动失败（${launcher.label}）：$error")
            return
        }
        gamepadMonitor = monitor
    }

    /** 停掉手柄 monitor。**幂等** —— [stopInternal] 可能被反复调用 */
    private fun stopGamepadMonitor() {
        gamepadMonitor?.let { monitor ->
            runCatching { monitor.stop() }
                .onFailure { AppLog.w(TAG, "停止手柄 monitor 出错：${it.javaClass.simpleName}") }
        }
        gamepadMonitor = null
    }

    /** 按键分支（原来在 `handleEvent` 里，被抽出来是因为那段已经太长） */
    private fun handleKeyEvent(event: InputEvent) {
        /*
         * 手柄按键已经由"语义合并通道"归一成标准 evdev 码（见
         * [onGamepadKeyEvent] / [publishMergedGamepadButtons]），所以这里
         * 不再做任何厂商重映射 —— 重映射只应发生在**源头**那一层。
         */
        val code = event.code

        /*
         * ============================================================
         * 诊断日志：每一个按键事件**原样**记下来（DEBUG 级，导出日志里能看到）
         * ============================================================
         * 排查"某个键从来没反应"时必须能区分两种完全不同的情况：
         *
         * - 这里**根本没有**这条事件 → 键没进 evdev / 被源头过滤 /
         *   厂商把它映射成了别的设备；
         * - 这里有，但码不是预期的 → 映射问题（例如 LB 实际报成了
         *   `BTN_THUMB2` 或 `BTN_TRIGGER_HAPPY*`）。
         *
         * ⚠️ 用 DEBUG 级：正常用户不会注意，但导出日志会包含它
         * （`AppLog.dump()` 不过滤级别）。
         */
        AppLog.d(
            TAG,
            "按键 value=${event.value} code=${event.code}(0x${event.code.toString(16).padStart(4, '0')})" +
                " ${ButtonNames.of(event.code)}" +
                (if (code != event.code) " → 兼容映射 0x${code.toString(16).padStart(4, '0')}" else "") +
                " device=${event.device ?: "(手柄 native)"}",
        )

        keyState.update(code, event.value)

        /*
         * 记账：这个键由哪个设备按着。
         *
         * 只为"设备拔出时能精确释放"服务 —— 见上面那个分支。
         * `device` 为 null 时记在空串名下，效果是"路径未知的设备"，
         * 那种情况下拔任何设备都会释放全部键（保守但安全）。
         */
        heldKeys.onKey(
            code = code,
            pressed = event.value != InputEvent.VALUE_UP,
            device = event.device,
        )

        /*
         * 记录点击，供 CPS 统计。
         *
         * 按**键位**记录而不是键码：一个位置（如 LMB）可以绑任意键码，
         * 写死 272/273 的话"用键盘键代替鼠标"的玩家 CPS 永远是 0。
         * 具体怎么记、为什么每份配置都记，见 [recordCpsClick]。
         *
         * 两处都要写：
         * - [recordCpsClick] → 每份配置自己的计数器（悬浮窗按它显示）；
         * - [CaptureSession.cps] → 全局计数器（调试页的面板在看它）。
         * 只写一处就会出现"某一边永远不动"。
         */
        if (event.value == InputEvent.VALUE_DOWN) {
            appContext?.let { context ->
                recordCpsClick(context, code).forEach { slotId ->
                    CaptureSession.cps.recordClick(slotId)
                }
            }
        }

        CaptureSession.setPressedKeys(keyState.snapshot())
    }

    /**
     * 切换手柄**兼容模式**（设置页调用）。
     *
     * ⚠️ 立即重算一次：用户切完模式时手柄可能正按着键，不重算就要等下一次
     * 变化才生效，看起来像"切了没用"。
     */
    fun setGamepadCompatibilityMode(mode: GamepadButtonResolver.CompatibilityMode) {
        gamepadCompatMode = mode
        prefs?.gamepadCompatibilityMode = mode
        AppLog.i(TAG, "手柄兼容模式 → ${mode.label}（${mode.id}）")
        publishMergedGamepadButtons()
    }

    /** 当前手柄兼容模式（设置页展示用） */
    fun currentGamepadCompatibilityMode(): GamepadButtonResolver.CompatibilityMode = gamepadCompatMode

    /** 这条事件是不是来自"手柄类"设备（按键交给语义通道处理） */
    private fun isGamepadDeviceEvent(event: InputEvent): Boolean {
        /*
         * ⚠️ 不能只靠能力表：能力探测是**异步**的（尤其 Shizuku 通道），
         * 启动后头一秒能力表还是空的，原始手柄键会漏进来。
         *
         * 手柄键码段是固定的（BTN_SOUTH..THUMBR / DPAD / TRIGGER_HAPPY），
         * 键盘与鼠标都不会用这些段 —— 所以按码段直接判定是安全的。
         */
        if (isGamepadEvdevCode(event.code)) return true
        val device = event.device ?: return false
        return source?.capabilities?.get(device)?.looksLikeGamepad == true
    }

    /** 手柄专属的 evdev 键码段（键盘/鼠标不会用这些码） */
    private fun isGamepadEvdevCode(code: Int): Boolean =
        code in 0x130..0x13e || code in 0x220..0x223 || code in 0x2c0..0x2e7

    /**
     * 当前手柄是不是"通用 HID 顺序键位"设备（能力表指纹，见 [LegacyHidGamepad]）。
     *
     * ⚠️ 只用来决定"原生掩码要不要先换位"；Android 语义那一路不需要这个判断。
     */
    private fun detectLegacyRawMaskLayout(): Boolean {
        val caps = source?.capabilities ?: return false
        val hit = caps.values.firstOrNull { LegacyHidGamepad.remapFor(it).isNotEmpty() }
        if (hit != null) {
            AppLog.i(
                TAG,
                "手柄键位兼容：${hit.name}（${hit.path}）是通用 HID 顺序键位，" +
                    "原生掩码将先换回标准位再与 Android 语义合并",
            )
        }
        return hit != null
    }

    private fun registerGamepadSemanticChannel() {
        if (gamepadSemanticRegistered) return
        gamepadSemanticRegistered = true
        SthKeyAccessibilityService.addGamepadKeyListener(gamepadKeyListener)
        AppLog.i(TAG, "手柄语义通道已注册（Android KeyEvent + 原生掩码合并）")
    }

    private fun unregisterGamepadSemanticChannel() {
        if (!gamepadSemanticRegistered) return
        gamepadSemanticRegistered = false
        SthKeyAccessibilityService.removeGamepadKeyListener(gamepadKeyListener)
    }

    /** 采集（重新）启动/停止时把合并状态清干净，避免上一场的按下位残留 */
    private fun resetGamepadSemanticState(reason: String) {
        val released = synchronized(gamepadSemanticLock) {
            val stale = pressedGamepadCodes.toList()
            pressedGamepadCodes.clear()
            rawGamepadButtons = 0
            extraGamepadButtons = 0
            androidGamepadButtons = 0
            androidGamepadKnownMask = 0
            mergedGamepadButtons = 0
            recentRawChangedMask = 0
            recentRawSnapshot = 0
            recentRawChangedAt = 0L
            legacyThumb2AsL1 = false
            legacyRawMaskLayout = false
            stale
        }
        /* 先释放再清空：否则这些键会"卡在按下"（与 keyState 的唯一真源保持一致） */
        released.forEach { setGamepadButton(it, false) }
        if (released.isNotEmpty()) AppLog.i(TAG, "手柄语义通道复位（$reason），释放 ${released.size} 个按键")
    }

    /**
     * 原生 helper 上报的按键掩码（`GamepadBit` 语义位）。
     *
     * ⚠️ 顺序键位设备要先把位换回标准位（[LegacyHidGamepad.remapRawMask]），
     * 否则原生会说"LB 是 X、RB 丢了"，而 Android 语义又说"LB 是 L1"，
     * 合并后就会同时亮 X 和 LB。
     */
    private fun onGamepadRawMask(rawMask: Int) {
        var handled = false
        synchronized(gamepadSemanticLock) {
            /*
             * 能力探测是异步的：monitor 有时比 `getevent -i` 先就绪，
             * 那时 [legacyRawMaskLayout] 还是 false。这里在第一次收到掩码时补判一次。
             */
            if (!legacyRawMaskLayout && source?.capabilities?.isNotEmpty() == true) {
                legacyRawMaskLayout = detectLegacyRawMaskLayout()
            }
            val converted = if (legacyRawMaskLayout) {
                LegacyHidGamepad.remapRawMask(rawMask)
            } else {
                rawMask
            }
            val changed = rawGamepadButtons xor converted
            if (changed != 0) {
                recentRawChangedMask = changed
                recentRawSnapshot = converted
                recentRawChangedAt = android.os.SystemClock.uptimeMillis()
            }
            rawGamepadButtons = converted
            handled = true
        }
        if (handled) publishMergedGamepadButtons()
    }

    /**
     * 一个 Android 手柄 `KeyEvent`（来自无障碍服务的**常驻语义通道**）。
     *
     * 这段是 Axon `resolveGamepadAndroidBit()` 的移植：先用扫描码/keyCode
     * 解析出语义位，再用原生快照校正厂商别名（Dune Fox 的 LB→BUTTON_X 等）。
     */
    private fun onGamepadKeyEvent(event: android.view.KeyEvent) {
        val action = event.action
        if (action != android.view.KeyEvent.ACTION_DOWN &&
            action != android.view.KeyEvent.ACTION_UP
        ) {
            return
        }
        val pressed = action == android.view.KeyEvent.ACTION_DOWN

        var bit = GamepadButtonResolver.resolveAndroidEvent(
            event.keyCode,
            /*
             * 顺序键位设备：扫描码也要先换回标准位置，否则 Android 会把
             * 物理 LB(0x134) 解析成 X、把物理 Back(0x136) 解析成 L1，
             * 与换过位的原生掩码合并后会"一个键亮两个"。
             */
            if (legacyRawMaskLayout) {
                LegacyHidGamepad.remapCode(event.scanCode)
            } else {
                event.scanCode
            },
        )
        if (bit == 0) return

        /* Dune Fox：legacy BTN_THUMB2(290) 实际是 L1 */
        if (legacyThumb2AsL1 && event.scanCode == 290) bit = GamepadBit.L1

        /*
         * 厂商别名校正：Android 把物理 LB 报成 BUTTON_X 时，用原生快照判掉。
         * 只有"原生说 L1 按着、且没有物理 X"才改写；真 X 永远有自己的位。
         */
        if (bit == GamepadBit.WEST) {
            synchronized(gamepadSemanticLock) {
                val rawL1 = rawGamepadButtons and GamepadBit.L1 != 0
                val rawX = rawGamepadButtons and GamepadBit.X_ALIAS_GROUP != 0
                if (rawL1 && !rawX) {
                    bit = GamepadBit.L1
                } else {
                    val age = android.os.SystemClock.uptimeMillis() - recentRawChangedAt
                    if (age in 0L..220L) {
                        val changed = recentRawChangedMask
                        val l1Changed = changed and GamepadBit.L1 != 0
                        val xChanged = changed and GamepadBit.X_ALIAS_GROUP != 0
                        val rawL1Pressed = recentRawSnapshot and GamepadBit.L1 != 0
                        if (l1Changed && !xChanged && rawL1Pressed == pressed) {
                            bit = GamepadBit.L1
                        }
                    }
                }
            }
        }

        synchronized(gamepadSemanticLock) {
            androidGamepadKnownMask = androidGamepadKnownMask or bit
            androidGamepadButtons = if (pressed) {
                androidGamepadButtons or bit
            } else {
                androidGamepadButtons and bit.inv()
            }
        }
        publishMergedGamepadButtons()
    }

    /** 合并两路掩码，并把**变化**翻译成我们的 evdev 按键事件 */
    private fun publishMergedGamepadButtons() {
        val down = mutableListOf<Int>()
        val up = mutableListOf<Int>()
        var mergedForLog = 0
        synchronized(gamepadSemanticLock) {
            val merged = GamepadButtonResolver.merge(
                rawButtons = rawGamepadButtons,
                androidButtons = androidGamepadButtons,
                androidKnownMask = androidGamepadKnownMask,
                mode = gamepadCompatMode,
                extraButtons = extraGamepadButtons,
            )
            if (merged == mergedGamepadButtons) return
            mergedGamepadButtons = merged
            mergedForLog = merged

            val codes = mutableSetOf<Int>()
            GamepadBit.bits(merged).forEach { bit ->
                GamepadBit.toAppCode(bit)?.let { codes += it }
            }
            (codes - pressedGamepadCodes).forEach { down += it }
            (pressedGamepadCodes - codes).forEach { up += it }
            pressedGamepadCodes.clear()
            pressedGamepadCodes.addAll(codes)
        }

        /* ⚠️ 用 setGamepadButton（幂等），与扳机伪键共用同一个状态机 */
        up.forEach { setGamepadButton(it, false) }
        down.forEach { setGamepadButton(it, true) }

        AppLog.d(
            TAG,
            "手柄语义合并 mask=0x${mergedForLog.toString(16).padStart(8, '0')} → " +
                if (mergedForLog == 0) {
                    "（无）"
                } else {
                    GamepadBit.bits(mergedForLog).joinToString(" ") { GamepadBit.nameOf(it) }
                },
        )
    }
}
