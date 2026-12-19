package com.something.sthkey

import com.something.sthkey.ui.feature.settings.DocScreen
import com.something.sthkey.ui.feature.settings.findSettingsDoc
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius

import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.something.sthkey.capture.accessibility.AccessibilityGrant
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.core.prefs.CanvasColorPreset
import com.something.sthkey.data.incoming.IncomingFile
import com.something.sthkey.data.permission.PermissionHelper
import com.something.sthkey.data.update.UpdateChecker
import com.something.sthkey.domain.font.bitmap.BitmapFontImporter
import com.something.sthkey.domain.ui.BottomBarStyle
import com.something.sthkey.ui.AppStage
import com.something.sthkey.ui.component.FloatingTab
import com.something.sthkey.ui.component.LocalBottomBarInset
import com.something.sthkey.ui.component.LocalBottomBarOverlay
import com.something.sthkey.ui.component.MaterialFloatingBottomBar
import com.something.sthkey.ui.component.PendingBitmapImportDialog
import com.something.sthkey.ui.component.UpdateAvailableDialog
import com.something.sthkey.ui.feature.announcement.AnnouncementDialog
import com.something.sthkey.ui.feature.capture.CaptureModeScreen
import com.something.sthkey.ui.feature.config.ConfigEditorScreen
import com.something.sthkey.ui.feature.config.ConfigGroupDetailScreen
import com.something.sthkey.ui.feature.config.ConfigListScreen
import com.something.sthkey.ui.feature.custom.CustomLayoutEditorScreen
import com.something.sthkey.ui.feature.debug.DebugScreen
import com.something.sthkey.ui.feature.home.HomeScreen
import com.something.sthkey.ui.feature.incoming.IncomingFileDialog
import com.something.sthkey.ui.feature.settings.AboutScreen
import com.something.sthkey.ui.feature.settings.SettingsScreen
import com.something.sthkey.ui.feature.settings.ThemeScreen
import com.something.sthkey.ui.feature.setup.SetupScreen
import com.something.sthkey.ui.MainViewModel
import com.something.sthkey.ui.SubRoutes
import com.something.sthkey.ui.theme.SthKeyTheme
import com.something.sthkey.ui.Route
import com.something.sthkey.ui.TopDestination
import kotlinx.coroutines.launch


















/**
 * 应用唯一的 Activity。
 *
 * 职责被刻意压到最小：
 * - 决定进入引导页还是主界面；
 * - 承载 Compose 导航（底栏三项 + 两个二级页面）；
 * - 处理返回键语义。
 *
 * 不做任何采集 / 权限 / 配置逻辑，那些都在各自的层里。
 */
class MainActivity : ComponentActivity() {

    /**
     * 外部传进来的待导入配置包。
     *
     * ============================================================
     * ⚠️ 关键是 [onCreate] 与 [onNewIntent] **都要走这里**
     * ============================================================
     * 冷启动（应用没在运行）时只有 `onCreate` 会拿到那个 Intent；
     * 应用已在后台时只有 `onNewIntent` 会拿到。
     *
     * 只写 `onNewIntent` 的后果正是"第一次分享没用、再分享一次才行" ——
     * 因为第一次是冷启动，走了 `onCreate` 而那里没处理。
     * 所以两条路都调同一个 [handleIncomingIntent]，不存在只覆盖一条的情况。
     *
     * 用 Compose 状态（而不是普通字段）是为了让界面能**响应式**地
     * 弹出确认框：分享进来时应用可能停在任意页面，甚至还在引导页。
     */
    private var incomingRequest by mutableStateOf<IncomingFile.Request?>(null)

    /**
     * 待命名的图片字体。
     *
     * ⚠️ 由统一导入对话框「交出来」:它在关闭前把这个塞给我们，
     * 我们再在下面的组合里渲染命名窗口（不能两个 AlertDialog 同时开）。
     */
    private var pendingBitmapSource by mutableStateOf<BitmapFontImporter.Source?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        /*
         * ⚠️ 系统栏用**全透明**（与 SukiSU 一致），不要用 `enableEdgeToEdge()` 的默认
         * 半透明 scrim：默认那层 scrim 会在屏幕底部留一条"实色条"，
         * 悬浮胶囊压在上面就不像浮着了。
         *
         * ⚠️ 标准底栏不受影响：M3 `NavigationBar` 自己会把 surface 画到导航栏区域里。
         * ⚠️ API 29+ 还要关掉 `isNavigationBarContrastEnforced`，否则系统会再加一层底。
         */
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        AppLog.i(TAG, "MainActivity 创建")

        /*
         * 冷启动这条路。`savedInstanceState == null` 才处理：
         * 屏幕旋转等原因重建时系统会把**原来的** Intent 再给一次，
         * 不判断的话每次转屏都会重新弹一次导入确认框。
         */
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            /*
             * ⚠️ 主题现在由**偏好驱动**（设置页「外观」里改）。
             *
             * ⚠️ 用 `viewModel { }` 在这里再取一次 ViewModel —— 与 `SthKeyApp`
             * 里那个是**同一个实例**（`ViewModelStoreOwner` 是 Activity），
             * 所以「外观」里改完，这里立刻重组、底栏与配色一起变。
             *
             * ⚠️ 不能让 `SthKeyTheme` 自己去读 `AppPrefs`:
             * 那样改完偏好不会触发重组，用户点完"深色"要杀进程才生效。
             */
            /*
             * ⚠️⚠️ **提供 NavigationEventDispatcherOwner**
             * ============================================================
             * 当初是为了修这个崩溃:
             *
             * > java.lang.IllegalStateException: No NavigationEventDispatcher was
             * > provided via LocalNavigationEventDispatcherOwner
             *
             * ⚠️ 触发点是 Miuix 的 `FloatingNavigationBar`（**已随 Miuix 删除**）。
             *
             * ⚠️ 但这里**保留**这个 provider，因为:
             * `activity-compose` 1.13.0 的 `BackHandler` 也走 `NavigationEventHandler`，
             * 而本应用用 `BackHandler` 实现"在配置/设置页按返回先回主页"。
             *
             * ⚠️ 顺带说明咱们的依赖现状:
             *
             * | 依赖 | 版本 | 说明 |
             * |---|---|---|
             * | `activity-compose` | 1.13.0 | 比原来的 1.8.0 新，`ComponentActivity` 已实现该接口 |
             * | `navigation-compose` | 2.7.7 | 偏老，其 `NavHost` 不提供这个 Local，所以这里手动补 |
             *
             * ⚠️ `rememberNavigationEventDispatcherOwner()` 会从 ViewTree 找宿主 Activity 的
             * dispatcher，找不到时自己建一个 —— 两种情况都不会抛异常。
             */
            val navigationOwner = rememberNavigationEventDispatcherOwner()

            val appViewModel: MainViewModel = viewModel()
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navigationOwner,
            ) {
            SthKeyTheme(
                colorMode = appViewModel.appearanceColorMode,
                seedColor = appViewModel.seedColor,
                palette = appViewModel.appearancePalette,
                colorSpec = appViewModel.appearanceColorSpec,
                uiScalePercent = appViewModel.uiScalePercent,
            ) {
                /*
                 * ⚠️ **全局**的导出/导入进度对话框。
                 *
                 * 挂在应用根上，而不是某个页面:导出/导入有多个入口
                 * （配置列表 / 配置组合 / 编辑页），挂在单页里时
                 * 用户从别的入口进来就"啥提示都没有"（实测踩过）。
                 */
                /*
                 * ⚠️ **全局**的导出/导入进度对话框（挂在应用根，任何入口都能看到）。
                 *
                 * ============================================================
                 * 为什么进度条是"假装"的
                 * ============================================================
                 * 用户的原话:
                 * > 可以做个"大概"的吗，就像是某些浏览器那样……就算没有连网络，
                 * > 还是会假装把进度条慢慢拉，到接近完成时减速，一直不成功才会卡住
                 *
                 * 真实进度拿不到:写入走 SAF 的 OutputStream，没有字节级回调。
                 * 所以这里按**浏览器式**做法:每次阶段变化跳一小步，然后
                 * 逐帧逼近 92% 并越接近越慢；真正完成时对话框直接消失。
                 * 卡住不动 = 真的卡住了（这正是这个视觉的用处）。
                 */
                com.something.sthkey.ui.feature.config.ExportProgress.text?.let { text ->
                    /*
                     * ⚠️ 用 `tick` 而不是 `text` 做动画 key:
                     * 同一个阶段文案可能连续上报多次（例如"正在导入媒体"），
                     * 按文案做 key 的话进度条不会跳。
                     */
                    val tick = com.something.sthkey.ui.feature.config.ExportProgress.tick
                    var progress by androidx.compose.runtime.remember(tick) {
                        androidx.compose.runtime.mutableFloatStateOf(0.06f)
                    }
                    androidx.compose.runtime.LaunchedEffect(tick) {
                        progress = (progress + 0.07f).coerceAtMost(0.92f)
                        while (true) {
                            androidx.compose.runtime.withFrameMillis {
                                /* 越接近 92% 越慢（`0.92 - p` 自然衰减） */
                                progress += (0.92f - progress) * 0.012f
                            }
                        }
                    }

                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { },
                        title = {
                            androidx.compose.material3.Text(
                                text = text,
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            )
                        },
                        text = {
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.width(28.dp).height(28.dp),
                                    strokeWidth = 3.dp,
                                )
                                androidx.compose.foundation.layout.Spacer(
                                    modifier = Modifier.height(12.dp),
                                )
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { progress },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = { },
                    )
                }
                /*
                 * ⚠️⚠️ 根背景用 **surfaceContainer**（灰），不是 `surface`（白）
                 * ============================================================
                 * SukiSU 的 Scaffold 容器色就是 `surfaceContainer`:
                 * 页面是**灰底**、卡片是**白色** —— 这样才有「卡片浮在页面上」的层次。
                 *
                 * ⚠️ 之前我们是白底 + 灰行，方向正好反了:
                 * 整页偏亮（用户说的「我们软件色调更亮一点」），
                 * 而悬浮底栏那颗灰胶囊压在白底上就像一块砖（用户说的「实色背景」）。
                 */
                val rootBackground = MaterialTheme.colorScheme.surfaceContainer
                /*
                 * ⚠️ 状态栏/导航栏的**图标明暗**要跟着主题走。
                 *
                 * ⚠️ 不设的话:深色主题下状态栏图标还是黑的 —— 黑底黑字，看不见。
                 */
                val window = this@MainActivity.window
                /*
                 * ⚠️ 必须**先**在组合上下文里取一次系统深浅色，不能在 `when` 里就地调
                 * `isSystemInDarkTheme()` —— 那是 `@Composable`，放进普通分支表达式会编译不过。
                 */
                val systemDarkNow = androidx.compose.foundation.isSystemInDarkTheme()
                /* ⚠️ 明暗判断收敛到枚举本身（含「纯黑」也是深色），别再在这里散着一份 when */
                val darkThemeNow = appViewModel.appearanceColorMode.isDark(systemDarkNow)
                LaunchedEffect(window, darkThemeNow) {
                    androidx.core.view.WindowInsetsControllerCompat(
                        window, window.decorView,
                    ).apply {
                        isAppearanceLightStatusBars = !darkThemeNow
                        isAppearanceLightNavigationBars = !darkThemeNow
                    }
                    /*
                     * ⚠️ 再兜一次底：主题/深浅色切换后，有的机型会把导航栏颜色
                     * 重置回默认的 scrim（就是那条"实色"）。这里重新压回透明。
                     * API 35 起导航栏强制 edge-to-edge，颜色本身被忽略，不用设。
                     */
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    if (android.os.Build.VERSION.SDK_INT < 35) {
                        @Suppress("DEPRECATION")
                        window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = rootBackground,
                ) {
                    SthKeyApp(
                        incomingRequest = incomingRequest,
                        onIncomingHandled = { incomingRequest = null },
                        pendingBitmapSource = pendingBitmapSource,
                        /* ⚠️ 命名窗口由这里弹:导入对话框已经关掉了 */
                        onBitmapNamingRequested = { source -> pendingBitmapSource = source },
                        /* 有资源进了库 → 设置页重读列表 */
                        onBitmapNamingDone = { name ->
                            pendingBitmapSource = null
                            /*
                             * ⚠️ 命名成功后也要自增库版本号:图片字体是在命名窗口里
                             * 才真正落库的（外部导入时 `runImport` 只解读出图集）。
                             */
                            if (name.isNotBlank()) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "已加入字体库：「$name」",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
            }
            }
        }
    }

    /**
     * 应用已在运行时收到新的 Intent（用户又分享/打开了一次）。
     *
     * ⚠️ 必须调 `setIntent`：不调的话 `getIntent()` 之后一直返回**旧的**
     * 那个 Intent。这里虽然不依赖它，但保持这个约定能避免以后
     * 有人读 `intent` 时拿到过期数据。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * 从 Intent 里取出配置包并转成"待确认"状态。
     *
     * 注意这里**只是登记，不导入** —— 真正的导入在确认框里，
     * 由用户点了「导入」才发生（见 `IncomingConfigDialog`）。
     */
    private fun handleIncomingIntent(intent: Intent?) {
        val request = IncomingFile.extract(intent) ?: return
        AppLog.i(TAG, "收到外部文件：action=${intent?.action}")
        incomingRequest = request
    }

    private companion object {
        const val TAG = "App"
    }
}

/**
 * 应用根组件。
 *
 * 引导页与主界面是**并列**的两个阶段，而不是"盖一层遮罩"：
 * 引导完成后不应留在返回栈里，否则用户在主界面按返回键会退回引导页。
 */
@Composable
private fun SthKeyApp(
    viewModel: MainViewModel = viewModel(),
    /** 外部分享/打开进来的配置包；非 null 时弹确认框 */
    incomingRequest: IncomingFile.Request? = null,
    onIncomingHandled: () -> Unit = {},
    /* ⚠️ 图片字体待命名（统一导入对话框交出来的） */
    pendingBitmapSource: BitmapFontImporter.Source? = null,
    /** 有图片字体需要确认名字（Activity 关掉导入对话框后弹命名窗口） */
    onBitmapNamingRequested: (BitmapFontImporter.Source) -> Unit = {},
    onBitmapNamingDone: (String) -> Unit = {},
) {
    // rememberSaveable：进程被系统回收重建时仍停留在用户当时的状态
    /*
     * ============================================================
     * ⚠️⚠️ **初始阶段是同步算出来的**（所以启动**没有任何等待页面**）
     * ============================================================
     * 用户的原话:
     *
     * > 而且我并不想让用户每次进入都放一个这么丑的检查权限的页面，
     * > **你冷检查就行了**
     *
     * ⚠️ 所以不再有"校验中"那一屏:
     *
     * | 用户状态 | 首帧 |
     * |---|---|
     * | 以前配好过 | ✅ **直接主界面**（绝大多数情况） |
     * | 第一次装 / 以前点过跳过 | 引导页 |
     *
     * ⚠️ 而"权限后来没了"这种情况，由下面那段**静默校验**兜底:
     * 它跑完发现有问题，才把用户带到引导页（那时人已经在主界面了，
     * 但只过了不到一秒，看着就是"进来就提示你一下"）。
     */
    var stage by rememberSaveable {
        mutableStateOf(
            if (viewModel.isSetupCompleted) AppStage.MAIN.name else AppStage.SETUP.name,
        )
    }
    var showAnnouncement by rememberSaveable { mutableStateOf(false) }

    /**
     * 静默校验是否**已经生效过**。
     *
     * ⚠️ 只生效**一次**:跑完就置 `true`。
     * 不设这个的话，用户后来从设置里主动进引导页，
     * 会被那条 effect 反复弹回主界面。
     */
    var startupVerificationApplied by rememberSaveable { mutableStateOf(false) }

    /*
     * ============================================================
     * shell 打开无障碍后的提示
     * ============================================================
     * ⚠️ 收集的是 `AccessibilityGrant.notice`（唯一的成功点发出的）而不是
     * "开悬浮窗时那一步":无障碍最常是在**引导页**就被 shell 开好的，
     * 等用户来开悬浮窗时服务早就连上了，那些调用点根本不会被执行。
     *
     * ⚠️ 用 Toast 而不是弹窗:这是"顺带告诉你一声"的提示，
     * 弹窗会打断引导流程（用户正要点下一步）。
     */
    val notifyContext = LocalContext.current

    LaunchedEffect(Unit) {
        AccessibilityGrant.notice.collect { message ->
            Toast.makeText(notifyContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        /*
         * 配置列表已经就绪：版本号 +1，主页那个"每配置一个开关"的列表
         * 才会在首帧就显示出全部配置（它按版本号决定何时重取列表）。
         */
        viewModel.refreshConfigs()

        /*
         * ⚠️⚠️ 这里**不再调** `viewModel.refreshCapabilities()`
         * ============================================================
         * 用户报的"检查权限检查太久了" —— 原因之一就是**探测跑了两遍**:
         *
         * | 谁 | 什么时候 |
         * |---|---|
         * | `MainViewModel.init` | 创建 ViewModel 时（就是启动那一刻） |
         * | 这里 | 组合完第一帧时 |
         *
         * ⚠️ 两遍串起来等，`RootProbe` 的 15 秒超时就是 30 秒。
         * `init` 里那次已经覆盖了这件事，所以这里删掉。
         */
    }

    /*
     * ============================================================
     * ⚠️⚠️ **静默校验**:查出问题才把用户带回引导页
     * ============================================================
     * 用户的原话:
     *
     * > 我主要是为了**防止无障碍服务被系统自己取消然后用户还不知道**，
     * > 所以即便是点了进入应用，**下次启动也仍然需要校验**，
     * > 没问题**直接冷跳过**，有问题**再留在权限授权页**
     *
     * ⚠️ "冷跳过"= **不显示任何等待界面**，直接按上次的状态进；
     * 校验在后台跑，出结果后**只在有问题时**才干预。
     *
     * ⚠️ 这条 effect 只做一件事:把"以前配好过、但这次查出问题"的人
     * 送到引导页并说明原因。正常情况它**什么都不做**（用户无感）。
     */
    LaunchedEffect(viewModel.startupCheckDone, viewModel.startupCheckIssue) {
        if (startupVerificationApplied) return@LaunchedEffect
        if (!viewModel.startupCheckDone) return@LaunchedEffect
        startupVerificationApplied = true

        if (viewModel.isSetupCompleted && viewModel.startupCheckIssue != null) {
            AppLog.w("App", "启动校验未通过，带到引导页：${viewModel.startupCheckIssue}")
            stage = AppStage.SETUP.name
        }
    }

    /*
     * 更新公告在**进入主界面之后**才弹，而不是盖在权限引导页上：
     * 引导期用户还没拿到授权，先看到"更新了什么"没有意义，
     * 也容易和授权弹窗抢焦点。
     *
     * 用 stage 作 key：走过引导（或从设置里重进引导再回来）时都会重新判断，
     * 但判断读的是"已读版本"，已确认过就不会重复弹。
     */
    LaunchedEffect(stage) {
        if (stage == AppStage.MAIN.name && viewModel.shouldShowAnnouncement) {
            showAnnouncement = true
        }
    }

    /*
     * ============================================================
     * 检查更新
     * ============================================================
     * 进入主界面后跑一次（24h 冷却、开关、跳过版本的判断都在 ViewModel 里）。
     *
     * ⚠️ 一定要等**公告弹窗关掉之后**再检查：两个 AlertDialog 同时开着时，
     * 部分 ROM 会把先弹的那个顶掉（本文件上面也记过同一个坑）。
     */
    LaunchedEffect(stage, showAnnouncement) {
        if (stage == AppStage.MAIN.name && !showAnnouncement) {
            viewModel.autoCheckUpdatesIfNeeded()
        }
    }

    /* 手动检查的"已是最新/网络失败"之类的一次性提示 */
    LaunchedEffect(viewModel.updateToast) {
        viewModel.updateToast?.let { message ->
            Toast.makeText(notifyContext, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeUpdateToast()
        }
    }

    /*
     * ⚠️ 引导页和主界面在**同一个 Activity** 里，只是 Compose 的 `stage`
     * 状态切换。以前直接 `when` 换 composable，所以没有任何转场 ——
     * 用户看到的就是"啪"一下换屏。
     *
     * 这里用 `AnimatedContent` 给这个状态切换加转场：
     * - 去主界面：新页从右侧轻滑入，旧页向左滑出；
     * - 回引导页：方向反过来。
     */
    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            (fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.97f)) togetherWith
                (fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 1.02f))
        },
        label = "stage-transition",
    ) { currentStage ->
        when (currentStage) {
            AppStage.SETUP.name -> {
                SetupScreen(
                    viewModel = viewModel,
                    onFinished = {
                        /*
                         * ⚠️ 进入主界面前，确保采集真的在跑。
                         * 冷启动时 CaptureController.init 已经尝试过一次，
                         * 但如果那时还没授权（比如这次是先进引导页、再去配 ADB），
                         * 那次会失败；授权完成回到主界面后要再拉一次，
                         * 否则得等开悬浮窗才会启动监听。
                         */
                        viewModel.ensureCaptureRunning()
                        stage = AppStage.MAIN.name
                    },
                )
            }

            else -> {
                /*
                 * ⚠️ 这里用 `else` 而不是 `AppStage.MAIN.name ->`:
                 * `rememberSaveable` 可能从旧版本的 `savedInstanceState` 里
                 * 回放出一个**已经删掉的阶段名**（比如曾经的 `CHECKING`）。
                 * 用 `else` 接住，回放到未知值时落到主界面，而不是白屏。
                 */
                MainScaffold(
                    viewModel = viewModel,
                    onOpenSetup = { stage = AppStage.SETUP.name },
                )
            }
        }
    }

    if (showAnnouncement) {
        AnnouncementDialog(
            initialVersion = BuildConfig.VERSION_NAME,
            // 首次阅读：读满 3 秒才能确认，且不能点外部关掉
            requireReading = true,
            onConfirm = {
                viewModel.markAnnouncementSeen()
                showAnnouncement = false
            },
            onDismiss = null,
        )
    }

    /*
     * 「发现新版本」弹窗。
     *
     * ⚠️ 与公告弹窗互斥（同上：两个 AlertDialog 同时开会互相顶掉）。
     * 「前往下载」交给系统浏览器：本应用不自建下载/安装流程，
     * 用户还能自己决定走代理或镜像。
     *
     * 两种关闭方式**语义不同**：
     * - 点「以后再说」→ 记住这个版本，之后自动检查不再打扰；
     * - 点弹窗外部 / 返回键 → 只是关掉本次弹窗，不记跳过（下次仍可能提醒）。
     */
    if (!showAnnouncement) {
        viewModel.updateInfo?.let { info ->
            UpdateAvailableDialog(
                info = info,
                onDownload = {
                    PermissionHelper.openUrl(notifyContext, UpdateChecker.downloadTarget(info))
                    viewModel.dismissUpdate(skipThisVersion = false)
                },
                onLater = { viewModel.dismissUpdate(skipThisVersion = true) },
                onDismissRequest = { viewModel.dismissUpdate(skipThisVersion = false) },
            )
        }
    }

    /*
     * ============================================================
     * 外部分享/打开进来的配置包
     * ============================================================
     * 放在**最外层**（而不是某个页面里）：分享进来时应用可能停在任意页面，
     * 也可能还在引导页 —— 挂在具体页面上就会漏掉那些情况。
     *
     * 导入成功后刷新配置列表：`ConfigListScreen` 按版本号重取列表，
     * 不刷新的话用户切到配置页看不到刚导入的那一份
     * （表现是"导入了但列表里没有，重启才出现"）。
     */
    IncomingFileDialog(
        request = incomingRequest,
        onFinished = onIncomingHandled,
        /*
         * ⚠️ 外部导入成功后**立刻**让界面重读配置/组合。
         *
         * 外部导入不经过配置页的 launcher，`ConfigStore` 已经写进去了，
         * 但主页/配置页都是按 `configVersion` / `groupsVersion` 重取的 ——
         * 不通知的话要等下次进页面或重启才看得到（用户报的那个 bug）。
         */
        onImported = {
            viewModel.reloadConfigs()
            viewModel.reloadGroups()
        },
        /*
         * ⚠️ 图片字体要确认名字:先把统一导入对话框关掉再弹命名窗口，
         * 两个 AlertDialog 同时开着时部分 ROM 会把先弹的顶掉。
         */
        onNeedBitmapNaming = { source ->
            /*
             * ⚠️ 交给 Activity:命名窗口要在**这个对话框关掉之后**才弹，
             * 所以这里只能把 Source 抛上去，由 Activity 关对话框、再渲染命名窗口。
             */
            onBitmapNamingRequested(source)
            onIncomingHandled()
        },
    )

    /*
     * 图片字体的命名窗口。
     *
     * ⚠️ 它必须**单独**渲染:统一导入对话框在交出来之前已经关掉了
     * （见 `onNeedBitmapNaming` 的说明）。
     */
    PendingBitmapImportDialog(
        source = pendingBitmapSource,
        onDismiss = { onBitmapNamingDone("") },
        onRegistered = { _, name -> onBitmapNamingDone(name) },
        onFailed = { onBitmapNamingDone("") },
    )
}

/**
 * 主界面骨架：底部导航 + 一级页面 pager + 二级页面导航。
 *
 * 底栏只在**一级页面**显示；进入调试 / 关于 / 配置编辑这类二级页面时隐藏，
 * 让二级页面回到全屏专注的状态（也更符合 Material 的层级习惯）。
 *
 * ============================================================
 * ⚠️⚠️ 一级页面从 `NavHost` 换成了 `HorizontalPager`（用户拍板 A 方案）
 * ============================================================
 * 用户的原话:
 *
 * > 下一步把底栏优化一下，让主页切到设置栏的过程中，
 * > **配置页也渲染在滚动过程中**
 *
 * > 我赞同你说的"A（真正的左右滑动 + 底栏指示条，这才是现在 Android 的
 * > 标准做法）"，按你节奏来做就行
 *
 * ⚠️ 以前：三个页面是 `NavHost` 里的三条路由，切换靠 `AnimatedContent`
 * 的 `slideIntoContainer` —— **中间那一页压根没被组合**，所以从主页切到设置时
 * 配置页是"不存在"的，屏幕上只有两页在叠化滑动。
 *
 * ⚠️ 现在：三页常驻在 pager 里，切页是**真的横向滚动**，
 * 主页 → 设置的途中配置页会从屏幕上真实地滑过去。
 *
 * ⚠️ 顺带去掉了一个老补丁：以前切标签时要盖一层透明层拦触摸
 * （`tabTransitioning`），因为退场的旧页面**还在合成里、还在收事件**，
 * 于是"从配置页切回主页后立刻点悬浮窗开关"会点到还没退场的配置列表上。
 * pager 里每一页都在**自己正确的位置**上，手指落点所见即所得，
 * 所以那层拦截**不再需要**（留着反而会误伤滑动）。
 */
@Composable
private fun MainScaffold(
    viewModel: MainViewModel,
    onOpenSetup: () -> Unit,
) {
    /*
     * ⚠️⚠️ **miuix-nav 的返回栈**（2026-12-19 从 navigation-compose 换过来）。
     * ============================================================
     * ⚠️⚠️ **为什么用 `navBackStackOf` 而不是 `rememberNavBackStack`**
     * ============================================================
     * `rememberNavBackStack<Route>(Route.Main)` 是 miuix-nav 的标准用法 ——
     * 但它是 **`inline fun <reified T>`**，而 miuix-nav 的字节码是 **JVM 21**
     * （class major 65）编译的。
     *
     * 我们的 `jvmTarget` 钉在 **11**（`app/build.gradle.kts` 里有血泪说明：
     * 调到 21 会编出 `List.removeLast()` 的成员调用，Android 的 `ArrayList`
     * 没有这个方法 → **线上闪退**）。两者直接冲突：
     *
     * ```
     * Cannot inline bytecode built with JVM target 21 into bytecode
     * that is being built with JVM target 11.
     * ```
     *
     * ✅ 所以用 **`navBackStackOf(Route.Main)`** —— 它是**普通函数**（非 inline），
     * 不踩那个限制。代价：**不走 `rememberSaveable`** →
     * **进程被系统杀掉后返回栈不恢复**（回来落回 `Route.Main` 首页）。
     *
     * ⚠️ 这个代价可以接受（工具类应用；而且用户真的离开很久回来，
     * 落到首页反而更符合预期）。若将来要"杀进程后也恢复返回栈"，
     * 得想办法把 jvmTarget 调回 21 又要避免 `removeLast` 闪退（未做）。
     *
     * ⚠️ 其余 miuix-nav API（`NavDisplay` / `entry<T>` / `NavDisplayEffects`）
     * 都是普通函数/类，**不受** jvmTarget 11 影响 —— 只有 `rememberNavBackStack`
     * 这个 inline 函数会炸。
     */
    val backStack = remember { navBackStackOf(Route.Main) }

    /*
     * 当前路由 = 栈顶。⚠️ 用 `lastOrNull()` 而不是 `last()` —— 空栈时不能抛。
     * `Route.Main` 时才是"一级页面"（显示底栏）。
     */
    /*
     * ⚠️ **边缘右滑返回**（2026-12-19，照 SukiSU 的 `enableSwipeDismiss`）。
     * ============================================================
     * miuix-nav 自带的「滑动关闭」：从屏幕**左边缘往右滑**把当前页划走
     * （RTL 反向）。与**预测性返回**共用同一套动画（`animatedTop`）——
     * 所以它就像"系统返回手势"的另一种触发方式。
     *
     * 默认**开**（与 SukiSU 的 `enableSwipeDismiss = true` 一致）。
     * 开关在主题设置页（`ThemeScreen`）。
     *
     * ⚠️ 方向按 LTR/RTL 自动选（SukiSU 里也是这么写的 ——
     * `NavSwipeDirection` 是**物理屏幕方向**，不随 LayoutDirection 镜像）。
     */
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val swipeDismiss = if (viewModel.swipeDismissEnabled) {
        if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
            NavSwipeDirection.RightToLeft
        } else {
            NavSwipeDirection.LeftToRight
        }
    } else {
        NavSwipeDirection.None
    }

    val currentRoute: NavKey? = backStack.lastOrNull()

    /* 一级页面才显示底栏；二级页（含带参数的配置编辑页）一律隐藏 */
    val showBottomBar = currentRoute == Route.Main

    /*
     * ⚠️ `PagerState` 提到 `MainScaffold` 这一层，而不是放进 pager 的
     * `composable(MAIN)` 里 —— 因为**底栏要读它**来决定哪一项高亮。
     *
     * ⚠️ 放在这一层还有个好处:进二级页面再返回时，它不会因为
     * 那个 composable 被销毁而丢页号（这一层一直活着）。
     */
    val pagerState = rememberPagerState(
        initialPage = TopDestination.START.ordinal,
        pageCount = { TopDestination.pageCount },
    )
    val scope = rememberCoroutineScope()

    /*
     * 回到主页时刷新一次能力状态。
     *
     * ⚠️ 为什么挂在**这里**而不是主页那个 composable 的 `LaunchedEffect(Unit)`:
     * pager 里第 0 页在滑到第 1 页时**仍然被组合着**（相邻页要预渲染），
     * 所以"滑走再滑回主页"不会重新触发 `LaunchedEffect(Unit)` ——
     * 那样从系统设置页授权回来就看不到新状态了。
     *
     * ⚠️ 用 `(currentRoute, pagerState.currentPage)` 做 key:
     * 既覆盖"滑回主页"，也覆盖"从二级页面返回主页"。
     */
    LaunchedEffect(currentRoute, pagerState.currentPage) {
        if (currentRoute == Route.Main &&
            pagerState.currentPage == TopDestination.HOME.ordinal
        ) {
            viewModel.refreshCapabilities()
        }
    }

    /*
     * ============================================================
     * ⚠️⚠️ 返回键:在配置 / 设置页时**先回主页**，而不是直接退出应用
     * ============================================================
     * ⚠️ 这是换成 pager 之后**必须补的一处行为**，否则是个回归:
     *
     * | 以前（三条路由） | 换成 pager 之后（不补的话） |
     * |---|---|
     * | `switchTab` 用 `popUpTo(HOME)`，栈是 `[HOME, CONFIG]` | 栈里只剩 `[MAIN]` |
     * | 在配置页按返回 → **回主页** | 在配置页按返回 → ⚠️ **直接退出应用** |
     *
     * ⚠️ 一条路由的时候，返回键不拦就只能退出 —— 那是"我按了一下怎么退出了"
     * 的惊吓。所以这里把它变成"回主页"，与原来一致。
     *
     * ⚠️ `enabled` 必须判 `currentRoute == MAIN`:停在二级页面时
     * 返回键要交给 NavHost 自己 pop，不能被这里抢走。
     */
    BackHandler(
        enabled = currentRoute == Route.Main &&
            pagerState.currentPage != TopDestination.HOME.ordinal,
    ) {
        scope.launch {
            if (viewModel.navigationRail) {
                pagerState.scrollToPage(TopDestination.HOME.ordinal)
            } else {
                pagerState.animateScrollToPage(
                    page = TopDestination.HOME.ordinal,
                    animationSpec = tween(PAGER_SCROLL_DURATION_MS),
                )
            }
        }
    }

    /*
     * ============================================================
     * ⚠️⚠️ 选中项的来源
     * ============================================================
     * 用户的原话:
     *
     * > sukisu 底栏点击的时候就已经开始放动画了，你写的这个是切换完成才有动画，手感很差
     * > 软件左右滑动切换页面时，底栏的动画是切换完成才开始走的
     *
     * ⚠️ 两种情况**都要立刻有动画**，但来源不同:
     *
     * | 操作 | 谁在变 | 什么时候该跟 |
     * |---|---|---|
     * | 点底栏 | 我们主动滚过去 | 点下去**立刻**改（不能等滚动结束） |
     * | 左右滑动翻页 | `currentPage` 越过半程就变 | 拖动过程中就跟上，**不等 settle** |
     *
     * ⚠️ 那为什么不能无脑跟 `currentPage`:
     * `animateScrollToPage(2)` 从第 0 页出发时会**经过第 1 页**，
     * 无脑跟的话指示块会先跳到 1 再跳到 2（来回抽搐，这个坑踩过）。
     *
     * ⚠️ 所以用 [programmaticTarget] 区分"这次滚动是我们自己发起的":
     * 非 null 时**忽略**拖动跟随，只认点下去时定下的那个目标。
     */
    var selectedPage by remember { mutableIntStateOf(TopDestination.START.ordinal) }

    /** 正在进行的**编程滚动**的目标页；null = 当前是用户手指在拖 */
    var programmaticTarget by remember { mutableStateOf<Int?>(null) }

    /*
     * 手指拖动时跟随 `currentPage`。
     *
     * ⚠️ 读 `isScrollInProgress` 是为了避免"页面根本没在动时也重设一遍"
     * ——那会让 `selectedPage` 在没有滚动的情况下被写成 currentPage，
     * 把编程滚动刚设好的目标冲掉。
     */
    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) return@LaunchedEffect
        if (programmaticTarget != null) return@LaunchedEffect
        selectedPage = pagerState.currentPage
    }

    /* 停稳后对齐一次（兜底：拖动被取消、页面数量变化、编程滚动结束都靠它收尾） */
    LaunchedEffect(pagerState.settledPage) {
        programmaticTarget = null
        selectedPage = pagerState.settledPage
    }


    /*
     * 悬浮胶囊给内容让出的高度。
     *
     * ⚠️ 必须把**导航栏内边距**算进去:胶囊自己会避开手势条，
     * 内容只按 64 + 12*2 留空间的话，最后一项会正好藏到手势条下面。
     */

    /*
     * 点底栏 → 立刻改选中项（动画随即开始）+ 滚动过去。
     *
     * ⚠️ 顺序很关键:**先改选中项、再滚动**。
     * 反过来的话要等滚动结束才看到高亮变化（用户报的"切完才有动画"）。
     */
    /*
     * ============================================================
     * ⚠️ 悬浮底栏的**尺寸与开关**
     * ============================================================
     * ⚠️ 它不进 `Scaffold` 的 `bottomBar` 槽位（那样会预留一条空白 =「实色背景」），
     * 而是叠在内容之上；高度通过 `LocalBottomBarInset` 传给需要避让的东西。
     */
    /*
     * ⚠️ 侧边导航栏开启时**整条底栏都不显示**（悬浮样式自然也停用）——
     * 在屏幕左侧再浮一条胶囊本来就说不通，所以这里直接把 floating 置 false，
     * 后面所有"悬浮栏预算 / 叠加层 / 系统栏透明"的判断都跟着它走。
     */
    val navigationRail = viewModel.navigationRail
    /* 标准底栏已移除：底栏只剩悬浮一种，开了侧边栏就不显示 */
    val floatingBar = !navigationRail

    /** 侧边栏只在一级页面显示（和底栏一样，进二级页就收起来） */
    val showRail = navigationRail && showBottomBar

    /*
     * 胶囊自己会避开手势条（`applyWindowInsets = true`），
     * 所以给内容让出的高度必须把**导航栏内边距**也算进去，
     * 否则最后一项会正好藏到手势条下面。
     */
    val navigationBarInset = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val floatingBarReserved = 64.dp + 12.dp + 12.dp + navigationBarInset

    val animateTo: (TopDestination) -> Unit = { destination ->
        /*
         * ⚠️ 先改选中项（动画立刻开始），再标记"这次滚动是程序发起的"，最后才滚。
         * 顺序反了就又回到"切完才有动画"那个手感。
         */
        selectedPage = destination.ordinal
        programmaticTarget = destination.ordinal
        AppLog.i(
            "App",
            "底栏点了「${destination.label}」→ 滚到第 ${destination.ordinal} 页" +
                "（当前 ${pagerState.currentPage}）",
        )
        scope.launch {
            /*
             * 侧边栏下**直接跳转**：竖着滚一屏的动画很丑，用户明确要求去掉。
             */
            if (navigationRail) {
                pagerState.scrollToPage(destination.ordinal)
            } else {
                pagerState.animateScrollToPage(
                    page = destination.ordinal,
                    animationSpec = tween(PAGER_SCROLL_DURATION_MS),
                )
            }
        }
    }

    Scaffold(
        /*
         * ⚠️⚠️ 容器色必须与**页面**一致，否则状态栏/导航栏会和页面对不上
         * ============================================================
         * 用户报的:
         *
         * > 主色选择除了跟随壁纸以外的任意颜色时，系统顶部状态栏和导航栏
         * > 会与背景色不一样
         *
         * ⚠️ 原因:这个外层 `Scaffold` 原来**没指定** `containerColor`，
         * 默认取 `colorScheme.background`；而各页面自己画的是 `surfaceContainer`。
         *
         * | 配色来源 | background | surfaceContainer | 看得出来吗 |
         * |---|---|---|---|
         * | 手写的固定配色 | #EDEDF6 | #EDEDF6 | 一样，看不出来 |
         * | 取色（种子） | #FDF7FF | #F2ECF5 | ⚠️ 差一档，状态栏那一圈就露馅 |
         *
         * ⚠️ 状态栏/导航栏那一圈（系统栏内边距所在的区域）归**外层** Scaffold 画，
         * 所以两者必须同色 —— 页面换色时这里也要跟着换。
         */
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        /*
         * ⚠️ 悬浮底栏模式下**去掉底部系统栏内边距**：让内容铺到屏幕最底，
         * 否则导航栏上方会截出一条纯色带（用户报的"还有条背景色"）。
         * 避让由 `LocalBottomBarInset`（含导航栏高度）负责。
         */
        contentWindowInsets = if (floatingBar && showBottomBar) {
            WindowInsets.systemBars.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
            )
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        bottomBar = {
            /*
             * ⚠️⚠️ 两种样式**都**放在 `bottomBar` 槽里，不再自己叠在内容上
             * ============================================================
             * 用户的原话:
             *
             * > 配置页的新建配置按钮，启用悬浮底栏时，新建按钮会跑到底栏后面
             *
             * ⚠️ 原因:我上一版把悬浮底栏挪出槽位、改成叠在内容之上，
             * 于是 `Scaffold` **不知道底部有东西** —— 内容内边距和 FAB 位置都不让开，
             * 底部按钮就被胶囊压住了。
             *
             * ⚠️ SukiSU 的做法就是放进 `bottomBar` 槽:
             * 这样 `innerPadding` 与 FAB 都会自动避开它。
             *
             * ⚠️ 那"看不出悬浮"怎么解决？——不是靠叠放，是靠**底色一致**:
             * 页面底色和胶囊所在的槽位都是 `surfaceContainer`，
             * 胶囊（`surfaceContainerHighest`）在它上面只深一档，自然像浮着。
             * 之前那片"实色背景"是**白底 + 灰胶囊**的对比造成的。
             */
            /*
             * ⚠️ **只有「标准」样式**才占底栏槽位。
             *
             * ⚠️ 悬浮样式放槽位里会给它**预留一条空白**，
             * 看起来就像"底栏被安在一块实色背景上"（用户三番两次指出的坑）。
             * 悬浮样式改为叠在内容之上，见下面 `Box` 里的那一段。
             */
            if (showBottomBar && !floatingBar && !navigationRail) {
                SthKeyBottomBar(
                    currentPage = selectedPage,
                    onSelect = { destination -> animateTo(destination) },
                )
            }
        },
    ) { innerPadding ->
        /*
         * ⚠️ **每个 entry 的内容要加的内边距**（2026-12-19）。
         * ============================================================
         * `NavDisplay` 现在是全屏的（圆角裁剪要按屏幕角算），
         * 内边距在 entry 里加（见每个 `entry<...>` 里的 `modifier = contentPaddingModifier`）。
         *
         * ⚠️ **rail 模式下不能加 left** —— `innerPadding` 的 left 是 systemBars 的，
         * 而侧边栏（rail）是我们在 `Row` 里独立摆的（已经占掉了左边）。
         * 原来 `NavDisplay`（那时还是 `NavHost`）的 modifier 就是这么分的：
         * rail → 只加 top/bottom；非 rail → 四边。
         */
        val contentPadding = if (showRail) {
            PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding(),
            )
        } else {
            innerPadding
        }

        /*
         * ⚠️⚠️ 悬浮底栏的真实高度传给页面（`LocalBottomBarInset`）
         * ============================================================
         * 悬浮样式下底栏**不占槽位**（否则会留一条空白），
         * 于是"需要避让"的东西自己加内边距:
         * 列表的 `contentPadding.bottom`、以及悬浮按钮的下边距。
         */
        CompositionLocalProvider(
            LocalBottomBarInset provides
                if (floatingBar && showBottomBar) floatingBarReserved else 0.dp,
            /*
             * ⚠️ 页面里的 `Scaffold` 也要知道现在是"悬浮压在上面"：
             * 它必须把底部系统栏内边距去掉，内容才能铺到屏幕最底。
             */
            LocalBottomBarOverlay provides (floatingBar && showBottomBar),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                /*
                 * 侧边栏（平板/横屏）。
                 *
                 * ⚠️ 只给**一级页面**显示：进二级页时内容要全宽，rail 会让页面变窄。
                 * ⚠️ 顶部/底部内边距要自己加：Rail 是贴着屏幕边放的，
                 *    不加就会顶到状态栏下面、或者被手势条压住。
                 */
                if (showRail) {
                    SthKeyNavigationRail(
                        currentPage = selectedPage,
                        onSelect = { destination -> animateTo(destination) },
                        expanded = viewModel.navRailExpanded,
                        onExpandedChange = viewModel::applyNavRailExpanded,
                        /*
                         * ⚠️ 不要再手动加状态栏/导航栏内边距：
                         * `WideNavigationRail` 自己用 `windowInsets` 处理了，
                         * 手动再加会双份（rail 会缩成中间一截）。
                         */
                        modifier = Modifier.fillMaxHeight(),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                NavDisplay(
                    backStack = backStack,
                    /*
                     * ⚠️ `NavDisplayEffects` 就是「**淡黑**」的来源（2026-12-19）。
                     * ============================================================
                     * 用户要求：「页面切换的淡黑动画……始终开启，参考 sukisu 的做法」。
                     * SukiSU 的写法就是 `NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius())`——
                     * `dimAmount` 默认 **0.5f**（最顶层之下的全屏调暗遮罩）。
                     *
                     * ⚠️ 不要设 `dimAmount = 0f`（那就关掉了）。
                     * ⚠️ 系统圆角：`rememberNavSystemCornerRadius()` 跟随设备的屏幕圆角 ——
                     * 与 SukiSU 完全一致（它那个 `NavDisplayEffects(cornerClipRadius = ...)` 就是这个）。
                     */
                    effects = NavDisplayEffects(
                        cornerClipRadius = rememberNavSystemCornerRadius(),
                    ),
                    /*
                     * ⚠️ 返回键：交给系统返回（`NavDisplay` 自己处理）——
                     * `backStack.removeLastOrNull()` 就是 pop。
                     *
                     * ⚠️ 我们在 `MainScaffold` 里还有一个 BackHandler（一级 pager 的
                     * "返回先回主页"）—— 那个 `enabled` 只在 `Route.Main` 时才开，
                     * 所以二级页的返回仍然由这里处理，不会打架。
                     */
                    onBack = { backStack.removeLastOrNull() },
                    /*
                     * ⚠️⚠️ **NavDisplay 必须是全屏的**（2026-12-19 用户反馈）
                     * ============================================================
                     * 用户原话：
                     * > "状态栏和导航栏没有被计入动画，圆角在中间"
                     *
                     * 根因：之前这里写的是 `Modifier.padding(innerPadding)` ——
                     * 那会把 `NavDisplay` 的**宿主容器**缩成"内容区"（状态栏以下、
                     * 导航栏以上）。
                     *
                     * 而 `NavDisplayEffects` 的**圆角裁剪 / 滑动 / 视差**都是按
                     * **宿主的 layoutSize** 算的（见 `NavDisplay.kt` 里
                     * `onSizeChanged { layoutSize = it }`）→
                     * 圆角就切在"内容区"的四角 = **屏幕中间**，而不是屏幕真正的圆角。
                     *
                     * ✅ 现在：**宿主全屏**（`fillMaxSize()`），
                     * 内边距（系统栏 + 底栏）改成**每个 entry 的内容自己加** ——
                     * 这也正是 SukiSU 的做法：它的外层是 `Scaffold { navDisplay() }`，
                     * **丢弃** innerPadding，页面里再各自套 `ExpressiveScaffold`。
                     *
                     * ⚠️ 所以下面**每个 `entry<...>` 里都要** `Modifier.padding(innerPadding)`
                     * （见每个 entry 的第一行注释）—— 漏一个就会"顶到状态栏下面"。
                     */
                    modifier = Modifier.fillMaxSize(),
                ) {
            /*
             * ⚠️ **一级页面**（三页 pager）。
             *
             * ⚠️ 外面那层 `BlockInputWhenHidden` 保留:进二级页时这一整页会退场，
             * 而它退场期间仍可能收到触摸（"从二级页返回后立刻点底栏"这类）。
             */
            entry<Route.Main>(swipeDismiss = swipeDismiss) {
                BlockInputWhenHidden(isCurrent = currentRoute == Route.Main,
                    contentPadding = contentPadding,
                ) {
                    /*
                     * ⚠️ 侧边导航栏下**上下翻页**（用户要求）：
                     * rail 是纵向排布，内容再横向滑很别扭。
                     * 两种 `Pager` 共用同一个 `pagerState`，所以在这里分支即可。
                     */
                    val pageContent: @Composable (Int) -> Unit = { page ->
                        when (TopDestination.entries[page]) {
                            TopDestination.HOME -> HomeScreen(
                                viewModel = viewModel,
                                /*
                                 * ⚠️ 「工作状态」大卡片点进来 —— 采集通道设置页。
                                 * 它原来是调试页里的「采集模式」，用户要求搬到卡片里
                                 * （见 `WorkStatusCard` 的说明）。
                                 */
                                onOpenCaptureMode = {
                                    backStack.add(Route.CaptureMode)
                                },
                            )

                            TopDestination.CONFIG -> ConfigListScreen(
                                viewModel = viewModel,
                                onEditConfig = { configId ->
                                    backStack.add(Route.ConfigEditor(configId))
                                },
                                onEditGroup = { groupId ->
                                    backStack.add(Route.GroupDetail(groupId))
                                },
                            )

                            TopDestination.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                onOpenTheme = { backStack.add(Route.Theme) },
                                onOpenDebug = { backStack.add(Route.Debug) },
                                onOpenAbout = { backStack.add(Route.About) },
                                onReopenSetup = onOpenSetup,
                                onOpenDoc = { docId -> backStack.add(Route.Doc(docId)) },
                            )
                        }
                    }

                    /*
                     * 切换 rail 时把当前页对齐一下：两种 Pager 的滚动状态量纲不同，
                     * 不对齐的话切完可能停在"半页"的位置。
                     */
                    LaunchedEffect(navigationRail) {
                        pagerState.scrollToPage(pagerState.currentPage)
                    }

                    if (navigationRail) {
                        /*
                         * ⚠️ 侧边栏模式下**禁止滑动/滚轮翻页**（SukiSU 也是这么隔绝的）。
                         * 只允许通过侧边栏点击切页：竖着拖动/滚轮划到别的页面会让人
                         * 以为"页面串了"，而且和侧边栏的选中态对不上。
                         *
                         * `userScrollEnabled = false` 之后，程序化的 `scrollToPage`
                         * 仍然有效 —— 侧边栏点击、返回键回主页都走它。
                         */
                        VerticalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            userScrollEnabled = false,
                        ) { page -> pageContent(page) }
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            userScrollEnabled = true,
                        ) { page -> pageContent(page) }
                    }
                }
            }

            /*
             * 二级页面
             */

            entry<Route.ConfigEditor>(swipeDismiss = swipeDismiss) { route ->
                val configId = route.configId
                BlockInputWhenHidden(isCurrent = currentRoute == route,
                    contentPadding = contentPadding,
                ) {
                    ConfigEditorScreen(
                        viewModel = viewModel,
                        configId = configId,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenCustomEditor = { id ->
                            backStack.add(Route.CustomEditor(id))
                        },
                    )
                }
            }

            /*
             * 自定义 Key 的图形化编辑器。
             *
             * 独立的二级页面（不显示底栏）：它有工具栏、画布、属性面板三块，
             * 塞进配置编辑页那个滚动列表里既挤，画布和页面滚动也会打架。
             */
            entry<Route.CustomEditor>(swipeDismiss = swipeDismiss) { route ->
                val configId = route.configId
                val config = viewModel.findConfig(configId)
                /*
                 * ⚠️ **这里不传 `contentPadding`（传 0）**（2026-12-19）。
                 * ============================================================
                 * `CustomLayoutEditorScreen` **自己**做了 `statusBarsPadding()` /
                 * `navigationBarsPadding()` / `imePadding()` ——
                 * 再传 `contentPadding` 就是**双重避让**（顶部多出一截空气）。
                 */
                BlockInputWhenHidden(isCurrent = currentRoute == route,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    if (config == null) {
                        // 配置被删掉了：直接退回，别让用户对着一个空页面
                        LaunchedEffect(Unit) { backStack.removeLastOrNull() }
                    } else {
                        /*
                         * 属性面板停在哪一边。
                         *
                         * ============================================================
                         * "自动"只在**首次**打开时生效
                         * ============================================================
                         * 偏好的初值是 [EditorPanelSide.AUTO]，界面把它解析成
                         * 具体的一边（平板→左、手机→下）；用户一点按钮就变成
                         * 他选的那个位置并写回偏好。
                         *
                         * 于是：第一次进来是平板就落在左边；用户之后手动切到下方，
                         * 下次打开仍然是下方 —— 不会突然又跑回左边（那看起来就像
                         * "设置没记住"）。
                         *
                         * `autoChosen` 只用来决定顶栏那个按钮要不要显示
                         * `-自动` 后缀：位置是自动定的、还是用户自己点的。
                         */
                        val context = LocalContext.current
                        val prefs = remember(context) { AppPrefs.get(context) }
                        var panelSide by remember { mutableStateOf(prefs.editorPanelSide) }
                        var autoChosen by remember { mutableStateOf(!prefs.editorPanelSideChosen) }
                        /*
                         * 画布的两个边框开关 + 画布底色。
                         *
                         * ⚠️ 它们都在**编辑器页的「更多」**里改（不在设置页 ——
                         * 这句注释以前写的是"在设置页切换"，已经过时）。
                         * 这里持有状态是因为编辑器页要能立刻看到效果，
                         * 同时写回 `AppPrefs` 让它**下次进来还记得**。
                         */
                        var showWindowFrame by remember {
                            mutableStateOf(prefs.editorShowWindowFrame)
                        }
                        var showSelectedFrame by remember {
                            mutableStateOf(prefs.editorShowSelectedFrame)
                        }
                        var canvasColor by remember {
                            mutableStateOf(prefs.editorCanvasColor)
                        }

                        /*
                         * 回到这个页面时重新读一次偏好。
                         *
                         * 它们是 `remember` 的局部状态，而可能在别处被改
                         * （例如多窗口/进程重建）—— 不重读的话画布还是旧的。
                         * key 用当前路由，于是每次回到这个页面都会重读。
                         */
                        LaunchedEffect(currentRoute) {
                            showWindowFrame = prefs.editorShowWindowFrame
                            showSelectedFrame = prefs.editorShowSelectedFrame
                            canvasColor = prefs.editorCanvasColor
                        }

                        CustomLayoutEditorScreen(
                            config = config,
                            panelSide = panelSide,
                            autoChosen = autoChosen,
                            showWindowFrame = showWindowFrame,
                            showSelectedFrame = showSelectedFrame,
                            onShowWindowFrameChange = { show ->
                                /*
                                 * 写进应用级偏好而不是这份配置：
                                 * 画布边框是"看的方式"，与编辑哪份配置无关。
                                 * 写回 prefs 是为了下次进编辑器还能记住。
                                 */
                                showWindowFrame = show
                                prefs.editorShowWindowFrame = show
                            },
                            onShowSelectedFrameChange = { show ->
                                showSelectedFrame = show
                                prefs.editorShowSelectedFrame = show
                            },
                            canvasColor = canvasColor,
                            onCanvasColorChange = { argb ->
                                /*
                                 * ⚠️ 与上面两个开关**同一个存法**:
                                 * 写进 `AppPrefs`（应用级偏好），不是这份配置 ——
                                 * 所以**导出配置时不会带上它**，也不会影响
                                 * 悬浮窗与配置预览（用户明确要求"只是本地选项"）。
                                 */
                                canvasColor = argb
                                prefs.editorCanvasColor = argb
                            },
                            onPanelSideChange = { picked ->
                                panelSide = picked
                                autoChosen = false
                                prefs.editorPanelSide = picked
                                prefs.editorPanelSideChosen = true
                            },
                            onSave = { components ->
                                viewModel.updateConfigById(configId) { current ->
                                    current.copy(
                                        custom = current.custom.copy(components = components),
                                    )
                                }
                                backStack.removeLastOrNull()
                            },
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                }
            }

            /*
             * ⚠️ 「采集通道」页 —— 从主页「工作状态」大卡片点进来。
             *
             * ⚠️ 它原来在调试页里（「采集模式」那一块），用户要求搬到卡片里:
             * 「切换采集通道」是日常操作，藏在调试页里会让普通用户以为它很危险。
             */
            entry<Route.CaptureMode>(swipeDismiss = swipeDismiss) {
                BlockInputWhenHidden(isCurrent = currentRoute == Route.CaptureMode,
                    contentPadding = contentPadding,
                ) {
                    CaptureModeScreen(
                        viewModel = viewModel,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
            }

            entry<Route.Debug>(swipeDismiss = swipeDismiss) {
                BlockInputWhenHidden(isCurrent = currentRoute == Route.Debug,
                    contentPadding = contentPadding,
                ) {
                    DebugScreen(
                        viewModel = viewModel,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
            }

            entry<Route.About>(swipeDismiss = swipeDismiss) {
                BlockInputWhenHidden(isCurrent = currentRoute == Route.About,
                    contentPadding = contentPadding,
                ) {
                    AboutScreen(
                        onBack = { backStack.removeLastOrNull() },
                        viewModel = viewModel,
                    )
                }
            }

            /*
             * 说明文档（「设置 → 疑难杂症」点进来）。
             *
             * ⚠️ 带参数 `doc/{docId}`：文档会长，每份写一条路由会越加越乱
             * （见 `SubRoutes.DOC` 的说明）。
             *
             * ⚠️ 找不到对应的文档时**直接弹回**，不要显示空白页 ——
             * 参数只可能来自我们自己的按钮，正常不会错；
             * 但万一路由拼接出问题，弹回比空白页更容易被用户接受。
             */
            entry<Route.Doc>(swipeDismiss = swipeDismiss) { route ->
                BlockInputWhenHidden(isCurrent = currentRoute == route,
                    contentPadding = contentPadding,
                ) {
                    val docId = route.docId
                    val doc = findSettingsDoc(docId)
                    if (doc == null) {
                        /*
                         * 文档不存在（参数错）：直接弹回。
                         *
                         * ⚠️ 在 composable 体内直接调 `popBackStack()` 会在组合期间修改回栈，
                         * 引起"在组合中修改状态"。用 `LaunchedEffect` 放到下一帧。
                         */
                        LaunchedEffect(Unit) { backStack.removeLastOrNull() }
                    } else {
                        DocScreen(
                            title = doc.title,
                            doc = doc.content,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                }
            }

            /*
             * 主题设置（从「设置 → 外观 → 主题设置」点进来）。
             *
             * ⚠️ 也套 `BlockInputWhenHidden`:退场动画期间这一页仍在树上，
             * 不盖住的话"返回后立刻点底栏"的点击会被它吃掉。
             */
            entry<Route.Theme>(swipeDismiss = swipeDismiss) {
                BlockInputWhenHidden(isCurrent = currentRoute == Route.Theme,
                    contentPadding = contentPadding,
                ) {
                    ThemeScreen(
                        viewModel = viewModel,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
            }

            /*
             * 配置组合详情页（从配置页的组合卡片点进来）。
             */
            entry<Route.GroupDetail>(swipeDismiss = swipeDismiss) { route ->
                val groupId = route.groupId
                BlockInputWhenHidden(isCurrent = currentRoute == route,
                    contentPadding = contentPadding,
                ) {
                    ConfigGroupDetailScreen(
                        viewModel = viewModel,
                        groupId = groupId,
                        onBack = { backStack.removeLastOrNull() },
                        onEditConfig = { configId ->
                            backStack.add(Route.ConfigEditor(configId))
                        },
                    )
                }
            }
        }

            /*
             * 悬浮底栏叠在内容之上（不占布局空间）—— 这才是"悬浮"该有的样子。
             *
             * ⚠️ 它自己会避开系统栏（`applyWindowInsets = true`），
             * 这里只负责对齐到底部。
             */
            if (floatingBar && showBottomBar) {
                SthKeyBottomBar(
                    currentPage = selectedPage,
                    onSelect = { destination -> animateTo(destination) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
                }
            }
        }
    }
}

/** 二级页进退动画时长（毫秒）；短到"看得见但不碍事" */
private const val TRANSITION_DURATION_MS = 220

/**
 * 点底栏时**滚动**到目标页的时长（毫秒）。
 *
 * ============================================================
 * ⚠️ 为什么要有这个常量，以及为什么不瞬间跳
 * ============================================================
 * 用户的原话:
 *
 * > 让主页切到设置栏的过程中，**配置页也渲染在滚动过程中**
 *
 * ⚠️ 所以点底栏不能 `scrollToPage`（瞬间跳）—— 那样中间那一页
 * 一帧都不会出现，等于白改。
 *
 * ⚠️ 也不能用默认的弹簧动画:跨两页时弹簧会先冲过头再回弹一次，
 * 看起来像"抖了一下"。匀速 `tween` 滑过最稳。
 *
 * ⚠️ 320ms 是折中:再短看不清中间的配置页，再长点个 tab 要等。
 */
private const val PAGER_SCROLL_DURATION_MS = 320

/**
 * 平板的最短边阈值（dp）：Android 官方对 `sw600dp` 的定义。
 *
 * 与 [com.something.sthkey.ui.feature.custom] 里那份是同一个值，
 * 但那份是 private。两处都只用于"是不是平板"这一个判断，
 * 重复一个数字比为此建一个公共常量文件更省事。
 */
private const val TABLET_MIN_WIDTH_DP = 600

/**
 * 过渡期间挡住**即将退场**页面的触摸。
 *
 * ============================================================
 * 为什么需要
 * ============================================================
 * 切页动画期间旧页面仍在合成里，而且**仍然接收触摸**。实际踩到的例子：
 * 从配置页切回主页后立刻点悬浮窗开关，那一击落在了还没退场的配置列表上，
 * 于是把配置切成了列表里对应位置的那一个 —— 用户完全没碰过卡片。
 *
 * 这里在非当前页面上盖一层透明层，把触摸全部吃掉：
 * - 动画期间点在新页面上 → 照常响应（新页面在上层，先拿到事件）；
 * - 点在新页面还没铺满的那部分（即旧页面）→ 被吃掉，**什么都不会发生**。
 *
 * 后一种情况下"没反应"是可接受的 —— 比"悄悄改了别的配置"好得多，
 * 而且只有短短 220ms。
 */
@Composable
private fun BlockInputWhenHidden(
    isCurrent: Boolean,
    /*
     * ⚠️ `contentPadding`（2026-12-19 改）：**只缩内容，不缩底色**。
     * ============================================================
     * 上一版把 padding 加在**整个 Box** 上 → **页面底色也跟着被缩了** →
     * 状态栏/导航栏那圈露出的是外层 Scaffold 的底色 →
     * 转场时 scrim 盖上去就**变灰**（用户截图）。
     *
     * 现在：
     * - **外层 Box 全屏 + 铺底色**（`containerColor`）→ 系统栏区域也是页面底色
     * - **内层 Box 才加 padding** → 只有内容避让
     *
     * 这也正是 SukiSU 的形状（它的 `ExpressiveScaffold` 在每个页面里，
     * `containerColor` 铺满全屏）。
     */
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            /* ⚠️ 底色铺满全屏（包括系统栏那圈）—— 见上面注释 */
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            content()
        }

        if (!isCurrent) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}

/**
 * 底部导航栏（**Material 3**，两种样式）。
 *
 * ============================================================
 * ⚠️ 两种样式都是 Material3 实现的，没有第三方依赖
 * ============================================================
 * | 样式 | 实现 |
 * |---|---|
 * | [BottomBarStyle.STANDARD] | Material3 `NavigationBar` + `NavigationBarItem` |
 * | [BottomBarStyle.FLOATING] | [MaterialFloatingBottomBar]（照 SukiSU 的悬浮胶囊） |
 *
 * ⚠️ 样式从偏好读（`设置 → 外观 → 主题设置 → 底栏样式`），改完立刻生效。
 *
 * ⚠️ 曾经还有一套基于 Miuix 的实现，已随 Miuix 一起删除。
 *
 * @param currentPage 当前停在第几页（= `pagerState.settledPage`）
 * @param style 底栏样式
 * @param onSelect 点了某一项（去做动画滚动）
 */
@Composable
private fun SthKeyBottomBar(
    currentPage: Int,
    onSelect: (TopDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    MaterialFloatingBottomBar(
        modifier = modifier,
        tabs = TopDestination.entries.map { destination ->
            FloatingTab(
                label = destination.label,
                selectedIcon = destination.selectedIcon(),
                unselectedIcon = destination.unselectedIcon(),
            )
        },
        selectedIndex = currentPage,
        onSelect = { index ->
            TopDestination.entries.getOrNull(index)?.let(onSelect)
        },
    )
}

/**
 * 侧边导航栏（平板 / 横屏）。
 *
 * ============================================================
 * 为什么是**可选开关**，而不是按宽度自动切
 * ============================================================
 * SukiSU 在平板上默认就是左侧 rail、且不能切回底栏。我们的做法是给一个开关：
 *
 * | | SukiSU | 我们 |
 * |---|---|---|
 * | 触发 | 按屏幕宽度自动 | 用户自己开 |
 * | 手机上 | 仍是底栏 | 也能开（有人就喜欢） |
 *
 * ⚠️ 开启后**底栏整条不显示**（含悬浮样式）—— 左侧再浮一条胶囊没有意义，
 *    所以 `floatingBar` 在那边已经与 `navigationRail` 互斥。
 *
 * ⚠️ 只在一级页面显示：二级页要全宽，rail 会把内容挤窄。
 *
 * ============================================================
 * 样式照 SukiSU 的 `NavigationRailMaterial`，但**自己拼**
 * ============================================================
 * SukiSU 用的是 M3 `WideNavigationRail`；本项目 material3 是 1.4.0，
 * 那个 API 还带 `internal` 的实验注解、参数也不一样（没有 `contentPadding`），
 * 所以这里用 `NavigationRail` 的基础零件自己搭，效果对得上、也没有实验 API 的坑：
 *
 * | 项 | 做法 |
 * |---|---|
 * | 展开 / 收起 | 宽度 `80dp ↔ 200dp` 用 `animateDpAsState` 过渡，标签 `AnimatedVisibility` 淡入淡出 |
 * | 顶部的开关按钮 | 收起时 `Menu`、展开时 `MenuOpen` |
 * | 选中态 | 胶囊铺 `primary` + 图标 / 文字 `onPrimary`，颜色用 `animateColorAsState` 渐变 |
 * | 间距 | 三项之间 `spacedBy(10.dp)`，比默认松 |
 * | 系统栏 | 自己 `windowInsetsPadding`，外面**不要**再加，否则双份 |
 * | 记住展开状态 | 存偏好 `appearance_nav_rail_expanded` |
 */
@Composable
private fun SthKeyNavigationRail(
    currentPage: Int,
    onSelect: (TopDestination) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val width by animateDpAsState(
        targetValue = if (expanded) 200.dp else 80.dp,
        animationSpec = tween(220),
        label = "nav_rail_width",
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        /* 顶部：展开 / 收起 */
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            IconButton(
                onClick = { onExpandedChange(!expanded) },
                modifier = Modifier.padding(start = 16.dp),
            ) {
                Icon(
                    imageVector = if (expanded) {
                        Icons.AutoMirrored.Filled.MenuOpen
                    } else {
                        Icons.Filled.Menu
                    },
                    contentDescription = if (expanded) "收起侧边栏" else "展开侧边栏",
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        TopDestination.entries.forEach { destination ->
            NavigationRailEntry(
                destination = destination,
                selected = currentPage == destination.ordinal,
                expanded = expanded,
                onClick = { onSelect(destination) },
            )
        }
    }
}

/** 侧边栏里的一项：选中胶囊 + 图标 +（展开时）文字 */
@Composable
private fun NavigationRailEntry(
    destination: TopDestination,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    /*
     * ⚠️ 用 `animateColorAsState` 而不是直接切色：选中/取消选中时
     * 胶囊和图标颜色是"渐变"过去的，这是 SukiSU 那个 rail 手感的关键。
     */
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(220),
        label = "nav_rail_item_container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "nav_rail_item_content",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .clickable(enabled = !selected, onClick = onClick)
            .padding(horizontal = if (expanded) 16.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) {
                destination.selectedIcon()
            } else {
                destination.unselectedIcon()
            },
            contentDescription = destination.label,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(animationSpec = tween(150)) +
                expandHorizontally(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(100)) +
                shrinkHorizontally(animationSpec = tween(220)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = destination.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 一级页面的图标（标准底栏用，选中/未选中同一个） */
private fun TopDestination.icon(): ImageVector = when (this) {
    TopDestination.HOME -> Icons.Default.Home
    TopDestination.CONFIG -> Icons.Default.Tune
    TopDestination.SETTINGS -> Icons.Default.Settings
}

/**
 * 悬浮底栏**选中**时的图标（实心）。
 *
 * ⚠️ 为什么悬浮底栏要两套图标:未选中时只有图标没有文字，
 * 靠"实心 / 描边"来区分选中态比靠颜色更清楚（小图标上颜色差异很弱）。
 * 标准底栏不需要 —— 它本来就有 `NavigationBarItem` 的选中指示器。
 */
private fun TopDestination.selectedIcon(): ImageVector = when (this) {
    TopDestination.HOME -> Icons.Filled.Home
    TopDestination.CONFIG -> Icons.Filled.Tune
    TopDestination.SETTINGS -> Icons.Filled.Settings
}

/** 悬浮底栏**未选中**时的图标（描边） */
private fun TopDestination.unselectedIcon(): ImageVector = when (this) {
    TopDestination.HOME -> Icons.Outlined.Home
    TopDestination.CONFIG -> Icons.Outlined.Tune
    TopDestination.SETTINGS -> Icons.Outlined.Settings
}

