package com.something.sthkey.ui.component

import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.asPaddingValues
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp






/**
 * 页面骨架。
 *
 * 统一三件事，避免每个页面各写一套 Scaffold：
 * 1. 顶栏（标题 + 可选副标题 + 可选返回键）；
 * 2. 内容区的水平内边距与横向间距；
 * 3. 滚动方式（[LazyColumn] 或普通 [Column]）。
 *
 * [bottomBar] 用于需要常驻底部操作的页面（例如"保存生效"模式下的配置编辑页）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    MaterialScreenScaffold(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onBack = onBack,
        actions = actions,
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        content = content,
    )
}

/** Material 3 皮肤的骨架（原来那一套，行为完全不变） */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    /*
     * ⚠️ 折叠滚动行为：`LargeFlexibleTopAppBar` **必须**拿到它才会"往下滑变小标题"。
     * 不传的话那个组件退化成固定的大标题栏。
     *
     * `exitUntilCollapsedScrollBehavior` = 滚到顶部时收起，且一直保持在收起态，
     * 与 SukiSU 的表现一致。
     */
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        rememberTopAppBarState(),
    )

    /*
     * ⚠️⚠️ `nestedScroll` 必须挂在**内容**的滚动容器上，不能挂在 `Scaffold` 上
     * （这正是 SukiSU 的做法：`Modifier.padding(innerPadding).nestedScroll(...).verticalScroll(...)`）。
     *
     * 挂在 `Scaffold` 上的话，这个连接器**收不到**内层滚动容器发出的偏移量 ——
     * 表现是顶栏**永远不收缩**，一直保持展开的大标题。
     *
     * 但 `ScreenScaffold` 的 `content` 签名是 `(PaddingValues) -> Unit`，没法多传一个参数，
     * 所以用 `CompositionLocal` 把这个 connection 传下去，由内容层自己挂上去。
     */
    CompositionLocalProvider(
        /*
         * ⚠️⚠️ **只有一级页面**才给连接器（2026-12-12 修复"二级页无法滚动"）
         * ============================================================
         * 之前这里无条件给了 `scrollBehavior.nestedScrollConnection` ——
         * 结果**二级页面全部滚不动**（主页点进去、主题设置、调试页…）。
         *
         * 原因：那个 connection 属于 `LargeFlexibleTopAppBar` 的 `scrollBehavior`，
         * 它只负责"把偏移量喂给顶栏、让它收缩"。二级页面用的是**普通 `TopAppBar`**，
         * 没有折叠行为，这个连接器**不消费任何东西**，于是滚动事件被它吃掉，
         * 内层 `verticalScroll` / `LazyColumn` 收不到 → 页面卡住。
         *
         * 一级页面才有折叠顶栏，才需要这个连接器。
         */
        LocalTopBarScrollConnection provides if (onBack == null) {
            scrollBehavior.nestedScrollConnection
        } else {
            null
        },
    ) {

    /*
     * ============================================================
     * ⚠️⚠️ 顶栏（2026-12-12 第三次改版，对齐 SukiSU）
     * ============================================================
     * 演变历史：
     *
     * | 版本 | 做法 | 问题 |
     * |---|---|---|
     * | v1 | `LargeTopAppBar` | 标题压在顶栏底部 → 标题偏低 |
     * | v2 | 普通 `TopAppBar` + 大号粗体 | 顶部留一大块空气，不折叠 |
     * | **v3（现在）** | **`LargeFlexibleTopAppBar` + 滚动收缩** | ✅ |
     *
     * ⚠️ v2 时这里的注释说"`LargeFlexibleTopAppBar` 是 internal，本项目用不了"——
     * 那是 material3 1.4.0 的事实。现在已把 material3 升到 **1.5.0-alpha28**
     * （见 `libs.versions.toml`，与 SukiSU 同版本），它变成 public 了。
     *
     * ⚠️ 分工：
     * | 页面类型 | 顶栏 | 理由 |
     * |---|---|---|
     * | 一级（无返回键） | `LargeFlexibleTopAppBar` | 大标题是**页面身份**，值得占空间、值得折叠 |
     * | 二级（有返回键） | 普通 `TopAppBar` | 标题是**上下文**（哪个配置/分组），且有返回键挤着 |
     */

    Scaffold(
        modifier = modifier,
        /* ⚠️ 页面底色 surfaceContainer（灰）+ 卡片 surface（白）—— 与 SukiSU 一致 */
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        /*
         * ⚠️⚠️ **内层 Scaffold 不能再留顶部系统栏内边距**（2026-12-12 修复"顶部一大块空气"）
         * ============================================================
         * 我们是**两层 Scaffold**：
         *
         * | 层 | 在哪 | 负责什么 |
         * |---|---|---|
         * | 外层 | `MainActivity` | 导航（底栏 / 侧栏）+ **系统栏内边距** |
         * | 内层 | 这里 | 单个页面的顶栏 + 内容 |
         *
         * 两层都给 `Top` 的话，**状态栏高度会被算两次** ——
         * 表现就是大标题上方多出一大块空白（用户截图对比 SukiSU 发现的）。
         *
         * SukiSU 只有一层 Scaffold，所以它给 Top 是对的；我们外层已经让过了，
         * 这里就必须**只留 Horizontal**。
         *
         * ⚠️ 底部同理：悬浮底栏模式下外层也不留底部，避让交给 `LocalBottomBarInset`。
         */
        /*
         * ⚠️⚠️ **必须包含 IME**（2026-12-12，修"软键盘盖住输入框"）
         * ============================================================
         * 之前这里写的是 `systemBars.only(Horizontal)` —— 只留横向。
         *
         * ⚠️ 副作用是：**键盘的全高也不再算进 `innerPadding`**，
         * 于是 `ScrollableScreen` / 主页这些页面里的输入框被键盘直接盖住。
         * 用户报的"键位映射栏的文本框唤起软键盘时页面没有抬高"就是这个。
         *
         * （对比：`ColorPickerDialog` 之类的 `AlertDialog` 没问题 ——
         * 它们有**独立的 Window**，系统自动 adjustResize，不经过这里。）
         *
         * ⚠️ 顶部仍然**不给**：外层 `MainActivity` 的 Scaffold 已经让过状态栏，
         * 再让一次就是"顶部一大块空气"（那个 bug 刚修过，别退回去）。
         */
        contentWindowInsets = WindowInsets.systemBars
            .only(WindowInsetsSides.Horizontal)
            .union(WindowInsets.ime),
        topBar = {
            if (onBack == null) {
                /*
                 * ============================================================
                 * 一级页面：`LargeFlexibleTopAppBar`（2026-12-12，对齐 SukiSU）
                 * ============================================================
                 * 用户要求：
                 * > 顶部看是大标题，往下滑逐渐过渡为小标题
                 * > 顶部不要留一块空气
                 *
                 * SukiSU 用的就是这个组件（`LargeFlexibleTopAppBar`），
                 * 它才是真正"大标题滚动收缩"的那个；普通的 `LargeTopAppBar`
                 * 只是把标题压在一条高顶栏的**底部**，标题偏低，而且顶部留白很大。
                 *
                 * ⚠️ 这个组件在 material3 **1.5.0-alpha28** 之前是 `internal`，
                 * 所以以前做不了。现在已经把 material3 升到 1.5.0-alpha28
                 * （见 `gradle/libs.versions.toml`），才用得上。
                 *
                 * ⚠️ 必须传 `scrollBehavior`：不传的话它就是个固定的大标题顶栏，
                 * 滚动时不会收缩。
                 */
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = { actions() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        /* ⚠️ 与页面底色一致，否则顶栏会在灰底上留一条白带 */
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    /*
                     * ⚠️⚠️ **不给顶栏系统栏内边距**（2026-12-12 修复"顶部一大块空气"）
                     * ============================================================
                     * 这就是那块空气的**真正来源**，而且在旧顶栏时就存在（用户确认）。
                     *
                     * 链路是这样的：
                     *
                     * ```
                     * 外层 MainActivity Scaffold
                     *   └─ contentWindowInsets 含 Top
                     *        └─ NavHost: Modifier.padding(innerPadding)   ← 状态栏高度已让出来
                     *             └─ 内层 ScreenScaffold（本组件）
                     *                  └─ topBar 又写了 windowInsets = safeDrawing.Top
                     *                       ↑ 又让了一次状态栏 = 两倍
                     * ```
                     *
                     * 外层已经把状态栏让出来了，顶栏**不能再让**。
                     * 之前我改的是 `contentWindowInsets`（那条也重复，一并修了），
                     * 但顶栏自己这一份没动，所以"没变化"。
                     *
                     * ⚠️ 用 `WindowInsets(0)` 而不是 `WindowInsets.safeDrawing`：
                     * 后者会让顶栏把自己往下推一个状态栏高度，于是标题上方留白。
                     */
                    windowInsets = WindowInsets(0),
                    scrollBehavior = scrollBehavior,
                )
            } else {
                /*
                 * ============================================================
                 * 二级页面：普通 `TopAppBar`（带返回键）
                 * ============================================================
                 * ⚠️ 二级页面**不用**大标题折叠：
                 * 它的标题是"某个配置的名字"/"某个分组"，是**上下文**不是页面身份，
                 * 而且返回键 + 快捷键那一排本来就窄，再放大标题会挤。
                 */
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        /*
                         * ⚠️ 返回按钮要有**圆形底**（用户要求，SukiSU 同款）:
                         * 光秃秃一个箭头压在页面上不够清楚，加圆形底之后一眼能认出可点。
                         *
                         * ⚠️ 用 `IconButtonDefaults.iconButtonColors(containerColor = ...)`，
                         * 不要自己包 `Box` + `background` —— 那样会丢掉水波与 48dp 触摸区。
                         *
                         * ⚠️ 底色 `surfaceContainerHighest`（比页面深一档），与 SukiSU 的
                         * `TopBarBackButton` 一致。
                         */
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(horizontal = 10.dp),
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    },
                    actions = { actions() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        /* ⚠️ 与页面底色一致，否则顶栏会在灰底上留一条白带 */
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    /* ⚠️ 同 [LargeFlexibleTopAppBar]：外层已避过状态栏，这里不能再避 */
                    windowInsets = WindowInsets(0),
                )
            }
        },
        /*
         * ⚠️ 悬浮底栏**不进** `bottomBar` 槽位（那样会预留一条空白，
         * 看起来像"底栏被安在一块背景上"）。
         *
         * ⚠️ 代价是 `Scaffold` 不知道底部有东西，所以**悬浮按钮要自己上移**，
         * 否则会被胶囊挡住（用户报的「新建配置按钮跑到底栏后面」）。
         * 高度从 `LocalBottomBarInset` 拿 —— 只有悬浮样式下它不是 0。
         */
        floatingActionButton = {
            Box(modifier = Modifier.padding(bottom = LocalBottomBarInset.current)) {
                floatingActionButton()
            }
        },
        bottomBar = { bottomBar?.invoke() },
        content = content,
    )
    }
}


/**
 * 顶栏折叠用的 `NestedScrollConnection`。
 *
 * - 一级页面（`LargeFlexibleTopAppBar`）会把它挂到滚动容器上，让大标题能收缩；
 * - 二级页面是普通顶栏、不折叠，这里通常是 `null`。
 *
 * ⚠️ 内容层用法（SukiSU 同款，顺序不能变）：
 * ```
 * Modifier
 *     .padding(innerPadding)
 *     .let { if (conn != null) it.nestedScroll(conn) else it }
 *     .verticalScroll(state)
 * ```
 * `nestedScroll` 必须在 `verticalScroll` **之前**（外层），它才能收到滚动偏移。
 */
val LocalTopBarScrollConnection = staticCompositionLocalOf<NestedScrollConnection?> { null }

/**
 * 可滚动页面容器：把 [ScreenScaffold] 与 LazyColumn 组合起来。
 *
 * 用 LazyColumn 而不是 Column + verticalScroll：配置页条目较多，
 * 懒加载能避免一次性组合全部内容。
 */
@Composable
fun ScrollableScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    ScreenScaffold(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onBack = onBack,
        actions = actions,
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                /*
                 * ⚠️ 顶栏折叠：`nestedScroll` 必须在 `LazyColumn` 自身（外层），
                 * 才能收到它的滚动偏移。见 [LocalTopBarScrollConnection]。
                 */
                .let { m ->
                    LocalTopBarScrollConnection.current?.let { m.nestedScroll(it) } ?: m
                },
            /*
             * ⚠️ 键盘弹起的避让**不在这里** —— 由 `contentWindowInsets` 里的
             * `WindowInsets.ime` 负责（见上面那段说明）。
             * 在这里再加一次会**重复**：键盘弹起时底部会空出一大块。
             */
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 24.dp + LocalBottomBarInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** 分区标题，用在卡片组之间 */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp, start = 4.dp),
    )
}

/**
 * 分区说明文字。
 *
 * ============================================================
 * ⚠️ 与 [SettingItem] 一样受「显示设置项说明」控制（2026-12-12）
 * ============================================================
 * 它是**最典型的解释性文案** —— "颜色只填 6 位十六进制"、"正值是往右、
 * 往下"这类，本来就是为了让新用户看懂。
 *
 * 老用户关掉开关后，整页应该真的干净，所以这里也要跟着隐藏。
 *
 * @param essential 主文案是否属于**必需信息**（默认 false）。
 *   留这个参数是为了将来有"分区级诊断"时不用再改签名。
 */
@Composable
fun SectionHint(
    text: String,
    modifier: Modifier = Modifier,
    essential: Boolean = false,
) {
    if (!essential && !SettingSubtitlesVisibility.enabled) return

    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/**
 * **可折叠**的分区标题 —— 已挪到 [SectionCollapse.kt]。
 *
 * ⚠️ 挪走的原因:它和"可折叠分区"那个封装必须放在一起。
 * 分开时调用方会自己写 `if (key in expanded) { 标题; 内容 }`，
 * 而那个写法出过两次事故（标题被包进守卫 → 整块消失且无法展开）。
 * 详见 `SectionCollapse.kt` 顶部那段。
 */

/**
 * 卡片容器。
 *
 * 用于把相关联的设置项收进一张圆角卡片，是设置类界面的主要视觉单元。
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    /*
     * ============================================================
     * ⚠️⚠️ 「切开」的实现：白卡底 + 行间透明缝 + **分段圆角**（2026-12-12）
     * ============================================================
     * 用户要求：组件之间不要横线，要 SukiSU 那样**直接切开**，
     * 并且"隔断处的组件要有微小圆角"。
     *
     * ============================================================
     * SukiSU 到底是怎么做的（读源码得到的结论）
     * ============================================================
     * ```kotlin
     * private val SegmentedOuterRadius = 24.dp   // 首/末行外侧角
     * private val SegmentedInnerRadius = 6.dp    // 相邻行之间的角落
     * ```
     * 1. 行底色用 **`surfaceBright`**（最亮那一档）；
     * 2. 行之间只隔 `SegmentedGap` = **2dp**，**不填色**（页面底色透上来）；
     * 3. 圆角**按位置分级**：首行 `top=24, bottom=6`；中间行 `6/6`；末行 `6/24`。
     *
     * ⚠️ 第 3 条是最容易被忽略的：**不是每行都用同一个圆角**。
     * 正因为首尾是大圆角、内部是小圆角，整组看起来才像"一张卡片被切成几段"，
     * 而不是"几张小卡片堆在一起"。
     *
     * ============================================================
     * 我们怎么知道"自己是第几行"
     * ============================================================
     * `SettingsCard` 拿到的本来是个普通 lambda，**数不出子项数量**。
     * 所以这里在 `Column` 之前包一个 `GroupShapeScope`（类似 SukiSU 的
     * `SegmentedColumnScope`）：`SettingItem` 从中认领一个序号，
     * 再由外层告诉它"一共几个"。
     *
     * ⚠️ 只在 `SettingItem` 参与时才计数（见 `GroupShapeScope.next`），
     * 卡片里的 `Text` / 滑块这类内容不占位 —— 否则圆角会错位。
     *
     * ============================================================
     * ⚠️⚠️ 卡片仍然是**一整块白底**，但行**自己再画一层**白底（2026-12-12）
     * ============================================================
     * 这是"中间没有圆角"的根因修正。
     *
     * 之前 `SettingRowSurface` 是 `Color.Transparent` —— 圆角虽然设了，
     * 但画在**透明层**上，视觉白底来自这里的一整块，所有行看起来都是同一个矩形，
     * 圆角等于白设。
     *
     * 现在行自己画 `surfaceBright`（与卡片同色），段与段之间的圆角就看得见了。
     *
     * ⚠️ 卡片这层白底**必须保留**：卡片里约 30 处是 `Text` / `SliderRow` /
     * 自定义 `Column`，它们不会自己画底色。去掉这层就会重演历史事故：
     *
     * > 配置页的配置卡片的背景没了，全糊背景上了，而且还有很多东西都没背景了，
     * > 你要知道不止 switch 组件需要背景
     *
     * 两层同色叠加看不出差别，但**兜住了**忘包 `SectionBlock` 的内容。
     */
    Column(modifier = modifier.fillMaxWidth()) {
        /*
         * “SukiSU 式切开 + 分段圆角”已**废弃**（2026-12-12 收尾）。
         *
         * 试了 5 个版本：缝填同色 → 纯白缝（难看）；缝填灰 → 盖住圆角；
         * 行自绘底色 → 白上画白；卡片底调暗制造亮度差 → 圆角可见了，
         * 但**卡片比周围暗一块，观感诡异**。
         *
         * 最后一条是决定性的：为了分段圆角付出的代价（整块卡片变暗）
         * 比"没有分段圆角"更难看。用户判断不做。
         *
         * 所以回到最简单可靠的方案：**卡片一整块同色 + `CardDivider` 横线**。
         * 分段形状的机制（`GroupShapeScope`）也一并移除，不留死代码。
         */
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            /* ⚠️ `surfaceBright` 而不是 `surface`：后者在我们的主题里跟页面底色太接近 */
            color = MaterialTheme.colorScheme.surfaceBright,
        ) {
            Column { content() }
        }
    }
}

/**
 * 卡片里的**非行内容**块（`Text`、滑块、自定义 `Column`…）。
 *
 * ⚠️ 当前 `SettingsCard` 是一整块白底，非行内容**本来就有背景** ——
 * 这个函数现在不是必需的，保留只是为了给将来可能的分段方案留一个统一入口。
 */
@Composable
fun SectionBlock(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), content = content)
}

/**
 * 卡片里行与行之间的分隔 —— **留缝，不画线**（2026-12-12）。
 *
 * ============================================================
 * 用户要的是这个，不是横线
 * ============================================================
 * > 我指的是没有分割线，已经改为留缝的版本，圆角问题不管
 *
 * 所以：
 * - **不画线**（横线拿掉）；
 * - 行之间留 [SettingsCardGap] 的缝；
 * - 缝里填**页面背景色** —— 卡片本身是 `surfaceBright`（亮），
 *   缝用 `surfaceContainer`（暗）才能"切"出来。
 *
 * ⚠️ 为什么不直接把缝做成"透明"：
 * 卡片 `Surface` 是一整块 `surfaceBright`，透明缝盖上去还是白的，
 * **看不到任何东西**（白对白）。必须显式填一档更暗的颜色模拟"露出页面底色"。
 *
 * ============================================================
 * 分段圆角：不做
 * ============================================================
 * 试过 5 个版本想让段边缘出现 6dp 圆角（行自绘底色 / 卡片透明 /
 * 改卡片底色制造亮度差…），最好的结果也是**卡片比周围暗一块，观感诡异**。
 * 用户判断"不做无用功了"。所以行的 shape 保持统一 `RowShape`。
 *
 * ⚠️ 缝本身**没有圆角**，是直边 —— 这是已知且接受的状态。
 */
@Composable
fun CardDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SettingsCardGap)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    )
}

/** 分段卡片里行与行之间的缝宽（对齐 SukiSU 的 `ListItemDefaults.SegmentedGap`） */
private val SettingsCardGap = 2.dp

/** 真正的一条细线（用于同一块**内部**的分隔，不是行与行之间） */
@Composable
fun CardDividerLine(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** 两个区块之间的空隙 */
@Composable
fun Gap(height: Int = 8) {
    Spacer(modifier = Modifier.height(height.dp))
}

/**
 * 从 Compose 的 `LocalContext` 拿到宿主 Activity。
 *
 * 用途：个别系统 API 必须由 Activity 发起（例如 Shizuku 的授权对话框，
 * 它内部走的是 `Activity.requestPermissions()`）。
 * 这类引用**不能长期持有**（配置变更后旧 Activity 即失效并泄漏），
 * 所以只在点击回调里临时取一次。
 */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** 空状态提示：列表没有内容时使用，避免出现"白屏" */
@Composable
fun EmptyHint(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = 32.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
