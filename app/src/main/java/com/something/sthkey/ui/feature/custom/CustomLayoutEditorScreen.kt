package com.something.sthkey.ui.feature.custom

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.wrapContentSize
import com.something.sthkey.ui.component.MarkdownText
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import com.something.sthkey.domain.custom.EditorSelection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.core.prefs.CanvasColorPreset
import com.something.sthkey.domain.config.KeyStrokesConfig
import com.something.sthkey.domain.custom.createComponent
import com.something.sthkey.domain.custom.CustomComponent
import com.something.sthkey.domain.custom.CustomLayout
import com.something.sthkey.domain.custom.CustomLayoutDraft
import com.something.sthkey.domain.custom.CustomLayoutSettings
import com.something.sthkey.domain.custom.DEFAULT_KEYBOARD_JOYSTICK_KEYS
import com.something.sthkey.domain.custom.displayName
import com.something.sthkey.domain.custom.duplicateComponent
import com.something.sthkey.domain.custom.JoystickComponent
import com.something.sthkey.domain.custom.JoystickDirection
import com.something.sthkey.domain.custom.KeyComponent
import com.something.sthkey.domain.custom.summary
import com.something.sthkey.domain.custom.TextComponent
import com.something.sthkey.domain.custom.textStyle
import com.something.sthkey.domain.custom.typeLabel
import com.something.sthkey.domain.custom.withCpsKeyCodesAt
import com.something.sthkey.domain.custom.withInputKeyCodes
import com.something.sthkey.domain.custom.withTextStyle
import com.something.sthkey.domain.font.bitmap.AtlasGrid
import com.something.sthkey.domain.font.bitmap.BitmapFontImporter
import com.something.sthkey.domain.font.bitmap.BitmapFontSpec
import com.something.sthkey.domain.font.bitmap.BitmapFontStore
import com.something.sthkey.domain.font.FontRegistry
import com.something.sthkey.domain.keys.KeyCodes
import com.something.sthkey.ui.component.BitmapFontPickerDialog
import com.something.sthkey.ui.component.ExpressiveSwitch
import com.something.sthkey.ui.component.SettingSubtitlesVisibility
import com.something.sthkey.ui.component.FontPickerDialog
import com.something.sthkey.ui.component.KeyBindingSetDialog
import com.something.sthkey.ui.component.KeySelectorDialog
import com.something.sthkey.ui.component.PendingBitmapImportDialog
import com.something.sthkey.ui.EditorPanelSide
import com.something.sthkey.ui.overlay.CLOCK_PREVIEW_MILLIS
import com.something.sthkey.ui.overlay.CustomKeyCanvas
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/** 选中框的描边宽度（dp） */
private const val SELECTION_STROKE_DP = 2f

/** 侧栏模式下面板的宽度（dp）—— 刚好放得下"标签 + 数值 + 滑块"一行 */
private val SIDE_PANEL_WIDTH = 330.dp

/** 平板的最短边阈值（dp）：Android 官方对 `sw600dp` 的定义 */
private const val TABLET_MIN_WIDTH_DP = 600

/**
 * 自定义 Key 的编辑器（二级页面）。
 *
 * ============================================================
 * ⚠️ 这里**没有画布手势**，这是刻意的
 * ============================================================
 * 第一版让用户在画布上拖动组件。那套东西引入了 `awaitEachGesture` 手势、
 * 工作区缩放、命中坐标换算、`pointerInput` key 与内容变化的相互影响 ——
 * 复杂度和它带来的收益完全不成比例，而且出问题时（看起来"整个界面都是死的"）
 * 极难定位到底是手势、坐标还是状态传播。
 *
 * 现在改成：**画布只负责"看"，属性面板负责"改"**，定位用 X / Y 滑块。
 * 于是这个页面**一行触摸处理都不需要**，所有编辑都走同一类控件（滑块），
 * 坏就一起坏、好就一起好，排查面小得多。
 *
 * 代价是失去了"直接拖"的直觉，换来的是**可靠**。这在编辑一个悬浮窗布局时是划算的。
 *
 * ============================================================
 * 画布是固定的 600×600
 * ============================================================
 * 见 [CustomLayout.canvasWidth] 的说明：固定尺寸让"滑块取值范围"有确定的上界，
 * 也不会出现"挪一个组件、整个窗口跟着长大"。画布在屏幕上按可用空间等比缩放显示，
 * 所以 600×600 在任何设备上都看得全。
 *
 * ============================================================
 * 属性面板可以换边（下 / 左 / 右 / 自动）
 * ============================================================
 * 属性面板是按"手机竖屏、面板在下方"设计的，到了平板上就不合适了 ——
 * 横屏上下空间很矮、左右大片空白。位置交给用户选，见 [EditorPanelSide]。
 *
 * **组件条固定在顶部**，不跟着面板走：它是"选哪个组件"的入口，
 * 而面板是"改这个组件"的地方。把它钉在画布上方，切换面板位置时
 * 选组件的动线完全不变，侧栏里也能专心放属性。
 */
@Composable
fun CustomLayoutEditorScreen(
    config: KeyStrokesConfig,
    onSave: (List<CustomComponent>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    panelSide: EditorPanelSide = EditorPanelSide.DEFAULT,
    /** 当前位置是不是由"自动"定的；只影响顶栏那个按钮要不要显示 `-自动` 后缀 */
    autoChosen: Boolean = false,
    /**
     * 画布上是否画出**悬浮窗范围**（内容包围盒）。
     *
     * 由设置页控制（默认开）：它是"摆出来的东西在屏幕上占多大"的唯一提示，
     * 而"组件贴到这条线之外会被裁"这个坑恰恰要看得见边界才能避开。
     */
    showWindowFrame: Boolean = true,
    /** 画布上是否画出**当前选中组件**的边框 */
    showSelectedFrame: Boolean = true,
    /**
     * 画布**底色**（预设之一）。
     *
     * ⚠️ 与上面两个开关**同一个性质**:它是"怎么看画布"的偏好，
     * 存在应用级偏好里（`AppPrefs.editorCanvasColor`），
     * 所以**不随配置导出**、也不影响悬浮窗与预览。
     *
     * ⚠️ 类型是 [CanvasColorPreset] 而不是 `Int` ——
     * 存的是**预设 id**，不是色值（用户提的:"这样更方便存储"）。
     */
    canvasColor: CanvasColorPreset = CanvasColorPreset.DEFAULT,
    /** 「更多」里切换这两个全局选项 */
    onShowWindowFrameChange: (Boolean) -> Unit = {},
    onShowSelectedFrameChange: (Boolean) -> Unit = {},
    /** 「更多」里改画布底色（**分段按钮**，只在这几个预设之间切换） */
    onCanvasColorChange: (CanvasColorPreset) -> Unit = {},
    onPanelSideChange: (EditorPanelSide) -> Unit = {},
) {
    /*
     * 草稿只在进入这个页面时创建一次。
     *
     * key 用 config.id：换了配置就重新取一份草稿，绝不能把 A 的编辑结果
     * 写到 B 上（那是"改一个另一个也变了"的翻版）。
     */
    val draft = remember(config.id) { CustomLayoutDraft(config.custom) }

    /** 导入 / 导出这类磁盘操作与 Toast 都要用（`EditorSelection` 读选中也要） */
    val context = LocalContext.current

    /*
     * ============================================================
     * 选中的组件：**恢复上次的选择**（2026-12-19 用户要求）
     * ============================================================
     * 之前每次进来都选第一个组件 —— 用户每次都要重新点一下。
     * 现在从 [EditorSelection] 读上次的选中，**每个配置各记各的**。
     *
     * ⚠️ **可能对不上**：组件被删了 / 恢复默认布局了 / 换了设备。
     * 所以读出来的 id 必须**在当前组件列表里存在**才采用，否则退回第一个。
     * （不能直接采用 —— 选中一个不存在的 id 会让属性面板空着、框也不显示。）
     */
    var selectedId by remember {
        val saved = EditorSelection.get(context, config.id)
        val valid = saved?.takeIf { id -> draft.current.components.any { it.id == id } }
        mutableStateOf(valid ?: draft.current.components.firstOrNull()?.id)
    }

    /*
     * ⚠️⚠️ **选中变化就立刻保存**（2026-12-19 用户要求"实时保存"）。
     * ============================================================
     * 第一版用 `DisposableEffect` 的 `onDispose` 存 —— 只在正常离开页面时跑。
     * 用户提醒："要不实时保存，这样大退也能记录此时编辑的组件"
     *
     * 确实：`onDispose` 在**进程被系统杀掉 / 强行停止 / 划掉任务**时不会执行，
     * 那几秒之前点的组件就丢了。
     *
     * 现在改成 `LaunchedEffect(selectedId)` —— 选中一变就写。
     *
     * ⚠️ 开销很小：
     * - `SharedPreferences.apply()` 是**异步**的（不阻塞主线程）；
     * - 选中变化频率低（用户点击才变，不是每帧）。
     *
     * ⚠️ 只在 `selectedId` 非空时写 —— 空值表示"什么都没选"
     * （比如组件全删了），这时写进去反而更乱。
     */
    LaunchedEffect(selectedId) {
        selectedId?.let { EditorSelection.set(context, config.id, it) }
    }
    var editingListenFor by remember { mutableStateOf<KeyComponent?>(null) }
    /*
     * ⚠️ 「摇杆-键盘」的四个键位:必须带**第几个方向** —— 只存组件的话，
     * 点「下」也会改到「上」（与 `editingCpsKeysFor` 带占位符下标同一个理由）。
     */
    var editingJoystickKeyFor by remember {
        mutableStateOf<Pair<JoystickComponent, Int>?>(null)
    }
    var editingCpsKeysFor by remember { mutableStateOf<Pair<TextComponent, Int>?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    /* 图层面板是否展开（2026-12-13 图层功能） */
    var showLayerPanel by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }

    /*
     * 图片字体是**独立的一个对话框**（常规字体必选 + 图片字体可选），
     * 所以状态也是独立的。合成一个布尔量的话，用户从图片字体那一项
     * 进去也会把"选择常规字体"弹出来。
     */
    var showBitmapFontPicker by remember { mutableStateOf(false) }

    /**
     * 待命名的图片字体导入。
     *
     * 选完文件先不登记，而是等用户起名字 —— 图集文件名基本都叫
     * `ascii.png`，直接拿它当字体名的话导几张之后列表里全是同名条目。
     */
    val pendingBitmapImport = remember {
        mutableStateOf<BitmapFontImporter.Source?>(null)
    }

    /** 「更多」菜单：画布边框那类"编辑器相关但全局生效"的选项放这里 */
    var showMoreMenu by remember { mutableStateOf(false) }
    /**
     * 字体列表的刷新令牌。
     *
     * 导入字体发生在**字体对话框外面**（SAF 选择器要 Activity），
     * 对话框自己感知不到，所以导入完成后把这个值 +1，让它重读列表 ——
     * 否则会出现"导入成功了但列表里没有，得关掉重开才看得到"。
     */
    var fontRevision by remember { mutableStateOf(0) }

    /**
     * 用户是**为了导入字体**才关掉对话框的；导入流程结束后要把对话框打开。
     *
     * ⚠️ 用一个显式的意图标记，而不是"在回调里直接 setState"：
     * 选择器返回时这个 Composable 可能刚经历过一轮重组，
     * 显式标记让"该不该重开"成为一个**可读的状态**，而不是隐式的时序假设。
     *
     * 三种情况都要把它清掉（见 [LaunchedEffect]）：选了文件、没选文件、
     * 选择器根本没起来 —— 漏掉任何一种都会让对话框莫名其妙地自己弹出来。
     */
    var reopenFontPicker by remember { mutableStateOf(false) }

    /** 字体导入是磁盘操作，要放协程里 */
    val scope = rememberCoroutineScope()

    /**
     * 正在等用户确认删除的组件。
     *
     * 存**整个组件**而不是 id：弹窗上要显示"删的是哪一个"（类型 + 文字），
     * 而只存 id 的话就得在弹窗里再去列表里查一次 —— 多一次查找、
     * 多一种"查不到"的分支要处理。
     */
    var pendingDelete by remember { mutableStateOf<CustomComponent?>(null) }

    /*
     * `draft.current` 是 Compose 状态：读它就订阅了重组，
     * 所以这里**不需要**任何手动刷新。见 CustomLayoutDraft 的说明。
     */
    val settings = draft.current
    val selected = settings.components.firstOrNull { it.id == selectedId }

    /*
     * "自动"在这一刻解析成具体的一边。
     *
     * 用 `LocalConfiguration.smallestScreenWidthDp` 而不是当前宽高：
     * 它描述的是**设备形态**（最短边），转屏时不变 ——
     * 所以"这是不是平板"不会因为横竖屏切换而变来变去。
     */
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= TABLET_MIN_WIDTH_DP
    val side = panelSide.resolved(isTablet)
    val sidePanel = side == EditorPanelSide.LEFT || side == EditorPanelSide.RIGHT

    /**
     * ⚠️ 给 launcher 回调读的**实时值**，不是快照。
     *
     * `rememberLauncherForActivityResult` 会把回调 lambda 记住（它内部只在
     * 注册时用一次）。而 lambda 捕获的是**注册那一刻**的变量快照 ——
     * 于是回调里读到的 `reopenFontPicker` 可能永远是初始的 `false`，
     * 结果就是"导入完成了但对话框不回来"，而且看起来毫无道理。
     *
     * `rememberUpdatedState` 给的是一个"永远是当前值"的容器，
     * 回调通过它读，就不会读到过期快照。`selected` 同理 ——
     * 用户可能在选择器开着的时候切了组件。
     */
    val reopenFontPickerState = rememberUpdatedState(reopenFontPicker)
    val selectedForImport = rememberUpdatedState(selected)

    /**
     * 字体导入的文件选择器。
     *
     * ⚠️ 这**整个 launcher 之前是缺的**：字体对话框的 `onImport` 写的是
     * `{ showFontPicker = false }` —— 只把对话框关掉，根本没拉起文件选择器，
     * 所以自定义编辑页里"导入字体文件"那个按钮点了跟没点一样。
     *
     * Key 样式的编辑页有完整的一套（launcher + 导入 + 刷新令牌），
     * 自定义编辑器是后来单独写的，漏了这一段。这里补上，做法与那边一致。
     *
     * 用 SAF（系统文件选择器）而不是申请存储权限：
     * 用户选哪个文件就只有那个文件的读取权，不用暴露整个存储。
     */
    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            // 用户在系统界面里取消了：把字体对话框还给他，别让他以为功能坏了
            if (reopenFontPickerState.value) {
                reopenFontPicker = false
                showFontPicker = true
            }
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val imported = withContext(Dispatchers.IO) { FontRegistry.import(uri) }
            if (imported == null) {
                Toast.makeText(
                    context,
                    "导入失败：请确认文件是 .ttf / .otf / .ttc",
                    Toast.LENGTH_LONG,
                ).show()
            } else {
                /*
                 * 导入后**直接给选中的组件换上**，省掉"导入完还得再点一次"。
                 *
                 * 只改当前选中组件自己的 style.fontId（不是整份配置）——
                 * 与属性面板里选字体走同一条路，于是"改一个组件的外观"
                 * 这件事只有一个入口。
                 */
                selectedForImport.value?.let { target ->
                    draft.replace(target.withTextStyle { it.copy(fontId = imported.id) })
                }
                Toast.makeText(context, "已导入「${imported.displayName}」", Toast.LENGTH_SHORT)
                    .show()
            }

            /*
             * 让字体对话框重读列表（它感知不到外部导入），
             * 然后按用户当初的意图把对话框还给他 —— 两种结果都要还：
             * 成功了他会看到列表里多了一项，失败了他能就地重试。
             */
            fontRevision++
            if (reopenFontPickerState.value) {
                reopenFontPicker = false
                showFontPicker = true
            }
        }
    }

    /*
     * 图片字体的导入。
     *
     * ⚠️ 这一条**不走"先关对话框再重开"那一套**（矢量字体才需要）：
     * 选完文件之后弹的是**我们自己**的命名对话框（同一个 Composable 里），
     * 把选择窗口一起关掉反而让用户看不到"新导入的字体出现在列表里"。
     *
     * 但 `AlertDialog` 是独立窗口，SAF 选择器一起来宿主 Activity 暂停、
     * 对话框窗口失焦，系统会给它一个 dismiss。所以选择器返回时
     * 把 `showBitmapFontPicker` 重新置 true —— 抵消系统那次 dismiss，
     * 视觉上对话框全程都在。
     */
    val bitmapFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            showBitmapFontPicker = true
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            val source = withContext(Dispatchers.IO) {
                BitmapFontImporter.readFrom(context, uri)
            }

            showBitmapFontPicker = true

            if (source is BitmapFontImporter.Source.Failure) {
                Toast.makeText(context, source.reason, Toast.LENGTH_LONG).show()
                return@launch
            }

            pendingBitmapImport.value = source
        }
    }

    PendingBitmapImportDialog(
        source = pendingBitmapImport.value,
        onDismiss = { pendingBitmapImport.value = null },
        onRegistered = { fontId, name ->
            pendingBitmapImport.value = null

            /*
             * ⚠️ 只改 `bitmapFontId`，**不动 `fontId`**。
             *
             * 图片字体是可选的叠加项，常规字体仍然是必选的、要留着给
             * 中文兜底。早先这里写的是 `copy(fontId = fontId)` ——
             * 那会把用户的常规字体**顶掉**：中文失去退路，
             * 而且 `fontId` 存着一个 `bitmap:` id、`FontRegistry` 找不到它，
             * 界面就显示"默认（字体已移除）"。
             *
             * 需求原话正是这两条："既没有立马应用，还顶掉了原本的字体选择"。
             */
            selectedForImport.value?.let { target ->
                draft.replace(target.withTextStyle { it.copy(bitmapFontId = fontId) })
            }
            fontRevision++
            Toast.makeText(context, "已导入「$name」", Toast.LENGTH_SHORT).show()
        },
        onFailed = { reason ->
            pendingBitmapImport.value = null
            Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
        },
    )

    val panelContent: @Composable (Modifier) -> Unit = { panelModifier ->
        PropertyPanel(
            component = selected,
            components = settings.components,
            modifier = panelModifier,
            onStyleChange = { style, asStep ->
                selected?.let { target -> draft.replace(target.withTextStyle(style), asStep) }
            },
            onComponentChange = { updated, asStep -> draft.replace(updated, asStep) },
            onBeginContinuous = { draft.mutateOnce() },
            onEndContinuous = { draft.finishStep() },
            onPickFont = { showFontPicker = true },
            onPickBitmapFont = { showBitmapFontPicker = true },
            onPickKeys = { key -> editingListenFor = key },
            onPickCpsKeys = { text, index -> editingCpsKeysFor = text to index },
            onPickJoystickKey = { joystick, index -> editingJoystickKeyFor = joystick to index },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            /*
             * 键盘弹起时整页上移，否则改文本时输入框会被盖住。
             * 这也是"面板不能放在上方"的原因之一（见 EditorPanelSide 的说明）。
             */
            .imePadding(),
    ) {
        EditorTopBar(
            configName = config.name,
            dirty = draft.dirty,
            canUndo = draft.canUndo,
            canRedo = draft.canRedo,
            side = panelSide,
            autoChosen = autoChosen,
            onBack = { if (draft.dirty) showDiscardDialog = true else onBack() },
            onUndo = { draft.undo() },
            onRedo = { draft.redo() },
            onSideChange = onPanelSideChange,
            onSave = {
                draft.markSaved()
                onSave(draft.current.components)
            },
            onMore = { showMoreMenu = true },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        /*
         * 图层入口（2026-12-13）：整条组件胶囊带被一个图标取代。
         *
         * ⚠️ 位置仍然**固定在顶部**（与原来的组件条同一个位置）：
         * 它是"选哪个组件"的入口，与属性面板在下方/左右无关。
         * 面板也是从**这里**往下展开，而不是底部弹起 ——
         * 底部弹起会盖住画布下半部分，而调图层时最需要看的就是画布的前后关系。
         */
        /*
         * ⚠️⚠️ **图层按钮的容器 = 与屏幕左缘对齐的 `Box`**（2026-12-19 最终版）。
         * ============================================================
         * 试过两种"对齐"写法，都不对：
         *
         * 1. 按钮自己 `.padding(start = 8)` + 面板 `offset.x = 8` →
         *    面板比按钮偏右 8dp；
         * 2. `Box(padding(horizontal = 8))` + 面板 `offset.x = 0` →
         *    **还是空一块**：`Popup` 的 `anchorBounds` 取的是 **Box 的位置**
         *    （`positionInWindow()`，见 Compose `Popup.kt`），而 Box 的 padding
         *    只是把**子项**往里推，Box 自己的 bounds 还在 0 ——
         *    于是"Box 的左上角就是按钮左缘"这个假设不成立。
         *
         * ✅ 现在：**容器 Box 不设 padding**（bounds 在 0），按钮自己
         *    `.padding(start = 8.dp)`、面板 `offset.x = 8dp` ——
         *    两者都从 0 起算，8 对 8，**严格对齐**。
         */
        Box {
            /* ⚠️ 记：面板的 `offset.x` 必须等于下面的 `padding(start = 8.dp)` */
            /*
             * ⚠️ 图层入口从 IconButton 换成**长条按钮**（2026-12-19 用户要求）：
             * > "顶栏只有一个图层按钮，设计个 icon button 太小了不合适，
             * >   我建议换成长 button，icon+text，示例：图层 icon + 图层 text
             * >   + · + 当前选中组件名称"
             *
             * 理由：
             * - 纯图标没有文字，新用户不知道这是什么；
             * - 顶栏下面那一行只有它，右边全是空的 —— 长条能把整行撑起；
             * - `图层 · 当前组件名` 等于给顶栏加了个"你现在在编辑谁"的指示器，
             *   不用看属性面板确认。
             */
            Row(
                /*
                 * ⚠️ **宽度 = 图层面板宽度**（`LAYER_PANEL_WIDTH` = 220dp）。
                 * ============================================================
                 * 迭代过程（用户三次反馈）：
                 * 1. "顶栏只有一个图层按钮，icon button 太小了不合适" → 改成长条按钮
                 * 2. "整行也奇怪，展开的图层并不长，这样多此一举" → 去掉 `fillMaxWidth`
                 * 3. "长度与图层菜单宽度一致，组件名称多的省略号" → **定为 220dp**
                 *
                 * 取面板同宽的好处：展开的浮层正好对着按钮的左右边，视觉上是一体的。
                 *
                 * ⚠️ `background(color, shape)` 自带形状 —— 不需要 `clip`。
                 */
                modifier = Modifier
                    /*
                     * ⚠️⚠️ **顺序：先 `width` 再 `padding(start)`**（2026-12-19）。
                     * ============================================================
                     * Compose 的 modifier 是**链式**的：`padding` 在 `width` 前 →
                     * 宽度从 padding **内层**算起，按钮总宽 = 8 + 220；
                     * `padding` 在 `width` 后 → 按钮总宽 = 220，内容左右各缩 12。
                     *
                     * 我们要求**总宽 220 = 面板宽度**，所以必须 `width` 在前。
                     */
                    .width(LAYER_PANEL_WIDTH)
                    /*
                     * ============================================================
                     * ⚠️⚠️ **`background` 必须在 `padding` 之前**（2026-12-19 找到的真 bug）
                     * ============================================================
                     * 用户："面板左边有缝"。
                     *
                     * 根因不是面板偏移 —— 是**按钮的背景没铺到左边 8dp**：
                     * 原来写成 `.padding(start = 8).background(...)`，
                     * 而 Compose 里 `background` 画在**它的 modifier 所在的那一层**，
                     * 在 padding 之后就只覆盖 padding 内侧 →
                     * **按钮最左边 8dp 是透明的**，看起来像"缝"。
                     *
                     * 正确顺序：`width → background → clickable → padding`：
                     * - `background` 铺满整个 220dp（包括左边那 8）
                     * - `clickable` 也覆盖整个 220dp（点击区完整）
                     * - `padding` 只把**内容**往里缩
                     *
                     * 🔑 **anchor / offset 都不用动**：面板与按钮都是 0..220。
                     */
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { showLayerPanel = true }
                    /* 内容左右留白：12 + 8（左边额外的 8 见上） */
                    .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "图层",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                /*
                 * ⚠️ 只在**有选中组件**时显示 `· 名字`：
                 * 没选中时（组件全删了）只显示"图层"，不要留一个孤零零的 "·"。
                 */
                selected?.let { comp ->
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = comp.displayName(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        /*
                         * ⚠️ 按钮宽度固定成 220 后，文本必须 `weight(1f)` ——
                         * 否则长名字会把 Row 撑破（或 ellipsis 不生效）。
                         * 这是"占满剩余空间"，不是把按钮撑满整行。
                         */
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (showLayerPanel) {
                /*
                 * ⚠️ 从 `DropdownMenu` 换成 `LayerPanelPopup`（2026-12-19）。
                 * ============================================================
                 * `DropdownMenu` 的淡入 + 缩放更像"菜单"，跟"从按钮下方展开
                 * 一块面板"的感觉不搭；而它的高度也被 Item 的 48dp 基准限制。
                 *
                 * 现在是自己画的浮层：高度 0 → 目标高度展开（200ms），
                 * 点外部关闭由 `Popup(onDismissRequest)` 负责。
                 */
                LayerPanelPopup(
                    components = settings.components,
                    selectedId = selectedId,
                    onSelect = { id -> selectedId = id },
                    onToggleHidden = { id ->
                        draft.commit { layout ->
                            layout.copy(
                                components = layout.components.map { c ->
                                    if (c.id == id) c.withHidden(!c.hidden) else c
                                },
                            )
                        }
                    },
                    onReorder = { order ->
                        draft.commit { layout ->
                            /* ⚠️ 按 id 重排：order 是目标顺序，用它重建列表 */
                            val byId = layout.components.associateBy { it.id }
                            layout.copy(components = order.mapNotNull { byId[it] })
                        }
                    },
                    onAdd = { showAddDialog = true },
                    onDuplicate = {
                        selected?.let { source ->
                            val copy = duplicateComponent(source, settings)
                            draft.add(copy)
                            selectedId = copy.id
                        }
                    },
                    /* 删除走确认弹窗，与「恢复默认布局」同一个待遇 */
                    onDelete = { selected?.let { target -> pendingDelete = target } },
                    onDismiss = { showLayerPanel = false },
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (sidePanel) {
            Row(modifier = Modifier.weight(1f)) {
                /*
                 * ⚠️⚠️ **`CanvasPreview` 要 `.fillMaxHeight()`**（2026-12-19 用户报的 bug）。
                 * ============================================================
                 * 用户实测：**操作栏放到左/右时，默认 50% 缩放下画布只占上半部分、
                 * 下半部分是空白**；调到 105% 左右才填满。
                 *
                 * 根因：`Row` 的子项**默认高度是「内容高度」**，不是容器高度。
                 * 之前只给了 `.weight(1f)`（这是宽度权重）—— 高度就由
                 * `BoxWithConstraints` 的内容决定。而内容尺寸又跟缩放有关，
                 * 于是缩小时（`zoom=0.5`）画布就只占上半截。
                 *
                 * 加上 `.fillMaxHeight()` 后，预览区始终撑满 `Row` 的高度，
                 * 画布底色/居中计算都基于完整的预览区尺寸。
                 */
                if (side == EditorPanelSide.LEFT) {
                    SidePanelSlot(side = side, content = panelContent)
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CanvasPreview(
                        settings = settings,
                            overallTextScalePercent = config.customTextScalePercent,
                        selectedId = selectedId,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        showWindowFrame = showWindowFrame,
                        showSelectedFrame = showSelectedFrame,
                        canvasColor = canvasColor,
                    )
                } else {
                    CanvasPreview(
                        settings = settings,
                            overallTextScalePercent = config.customTextScalePercent,
                        selectedId = selectedId,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        showWindowFrame = showWindowFrame,
                        showSelectedFrame = showSelectedFrame,
                        canvasColor = canvasColor,
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SidePanelSlot(side = side, content = panelContent)
                }
            }
        } else {
            CanvasPreview(
                settings = settings,
                    overallTextScalePercent = config.customTextScalePercent,
                selectedId = selectedId,
                showWindowFrame = showWindowFrame,
                showSelectedFrame = showSelectedFrame,
                canvasColor = canvasColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            panelContent(
                Modifier
                    .fillMaxWidth()
                    .weight(1.4f)
                    .navigationBarsPadding(),
            )
        }
    }

    /*
     * ============================================================
     * 对话框
     * ============================================================
     */

    if (showAddDialog) {
        AddComponentDialog(
            onDismiss = { showAddDialog = false },
            onPick = { type ->
                val created = createComponent(type, settings, config)
                draft.add(created)
                selectedId = created.id
                showAddDialog = false
            },
        )
    }

    /*
     * 「摇杆-键盘」的某一个方向键。
     *
     * ⚠️⚠️ 这段代码我上一版**漏了**（只声明了状态、也接了回调，但忘了写这个弹窗）
     * —— 表现是"点了四个方向的按钮**一点反应都没有**"。编译能过、
     * 布局也在，所以从代码上看不出问题，只有真机点一下才发现。
     *
     * ⚠️ 用**单键**选择器 [KeyPickerDialog]，不是多键的 `MultiKeyPickerDialog`
     * —— 一个方向绑多个键没有意义（"上"同时按两个键还是"上"），
     * 而那会让"哪个键是上"变得说不清。
     */
    /*
     * 「摇杆-键盘」的某一个方向键。
     *
     * ============================================================
     * ⚠️ 用**与按键组件完全相同**的 [MultiKeyPickerDialog]
     * ============================================================
     * 用户的原话:
     *
     * > 你不用与别的配置相同的 UI 是不想做多选吗，但是做了多选也没什么影响啊，
     * > 你考虑一堆有的没的干啥
     *
     * ⚠️ 他说得对。我上一版为了"一个方向只该绑一个键"这个洁癖，
     * **专门换成了单键的 [KeyPickerDialog]** —— 结果:
     *
     * | 代价 | 说明 |
     * |---|---|
     * | 多一条**没人走过的路径** | 而它恰好在那次改动的排查里掩盖了真正的问题 |
     * | 用户要面对两套选择器 | 同一个编辑器里"选键"有两种交互 |
     * | 收益 | **只有"能防止用户绑两个键"** |
     *
     * ⚠️ 而"绑两个键"根本不算问题:八段式那边对"这一向绑了哪几个键"
     * 本来就没规定（多了也只是多个键能触发同一向）。
     * **为了一个不是问题的约束去换 UI，是我把简单事做复杂了。**
     */
    editingJoystickKeyFor?.let { (joystick, index) ->
        KeySelectorDialog(
            title = "选择「${
                JoystickDirection.all.getOrNull(index)?.label ?: "第 ${index + 1} 个"
            }」方向监听的键",
            hint = "这一向可以绑**多个**键，任意一个按下都算这一向。" +
                "例如左右 Ctrl 是两个不同的键码，两个都选上才会都触发。",
            initialCodes = joystick.inputKeyCodes.getOrNull(index) ?: emptyList(),
            allowCombos = false,
            allowStickDirections = false,
            onDismiss = { editingJoystickKeyFor = null },
            onConfirm = { codes, _ ->
                /*
                 * ⚠️ 按下标**只替换那一项（那一组键）**，其余三向原样保留 ——
                 * 重建整个列表会把用户配好的另外三向冲掉。
                 *
                 * ⚠️ 列表可能不足四项（老配置/残缺 JSON），先按默认键位补齐长度。
                 * 补的是"一组"（默认那一向的键位），不是单个键。
                 */
                val next = joystick.inputKeyCodes.toMutableList()
                while (next.size < JoystickDirection.all.size) {
                    next += DEFAULT_KEYBOARD_JOYSTICK_KEYS.getOrElse(next.size) {
                        listOf(KeyCodes.KEY_W)
                    }
                }
                /*
                 * ⚠️ **整组替换** —— 不再是"只取第一个"。
                 *
                 * ⚠️ 清空（`codes` 为空）也是合法的:"这一向不绑键"。
                 * 写空列表**不会**让后面几向错位（外层顺序是靠下标定位的），
                 * 只是这一向永远不触发 —— 与按键组件"没绑定就不亮"一致。
                 */
                next[index] = codes
                draft.replace(joystick.copy(inputKeyCodes = next))
                editingJoystickKeyFor = null
            },
        )
    }

    /*
     * 「监听的键」—— 物理键 **+ 手柄摇杆八段式方向**（只对按键组件开放）。
     *
     * ============================================================
     * ⚠️⚠️ 触摸区域**不在这里**（返工后的结论）
     * ============================================================
     * 我第一版把触摸区域挂到**组件**上（`KeyComponent.touchBindings`），
     * 于是这个对话框里要有一项「触屏」去加区域。用户否掉了那个模型:
     *
     * > 算了，我感觉这样**打补丁太难受了**，刚刚的方案漏洞百出，
     * > 我们撤掉吧我重新想一个方案
     *
     * ⚠️ 新模型:**区域是配置级的独立实体**（见 `CustomTouchRegion`），
     * 在**配置编辑页的「触屏设置」**里加、并在那里绑定组件 ——
     * 所以这个对话框回到原来的样子:只管物理键。
     *
     * ⚠️ 2026-11-15 起多了"手柄摇杆八段式方向"（`allowStickDirections = true`）:
     * 它没有 evdev 键码，是采集层从摇杆向量算出来的内部码，只对自定义组件有意义。
     */
    editingListenFor?.let { key ->
        /*
         * 与键位映射统一：添加按键 = 采集；采集里可以手动勾选。
         * 单键是"任意按下"，组合键是"必须同时按下"。
         */
        KeyBindingSetDialog(
            title = "选择「${key.label.ifBlank { "按键" }}」监听的键",
            hint = "单键任一按下即亮；组合键需同时按下。" +
                "例如左右 Shift 各绑一个单键，两个都能亮；Ctrl+A 要两个一起按。",
            initialSingles = key.inputKeyCodes,
            initialCombos = key.inputCombos,
            onDismiss = { editingListenFor = null },
            onConfirm = { singles, combos ->
                draft.replace(key.copy(inputKeyCodes = singles, inputCombos = combos))
                editingListenFor = null
            },
        )
    }

    /*
     * CPS 统计的键：**只有文本组件会走到这里**。
     *
     * 按键组件的 CPS 来源是它自己监听的键（键位映射已经把它映射好了），
     * 所以它不需要这个对话框 —— 需求里点名的就是这个区别。
     */
    /*
     * CPS 键位对话框。
     *
     * ⚠️ 它必须带**第几个占位符**：一个组件可以有多个 `(cps)`，
     * 每个各有一组键位。只存组件本身的话，点第 3 条也会改到第 1 条，
     * 前面配好的就全丢了。
     */
    editingCpsKeysFor?.let { (text, placeholderIndex) ->
        val placeholders = CustomLayout.cpsPlaceholders(text.text)
        val placeholder = placeholders.getOrNull(placeholderIndex)

        /*
         * ⚠️ 回到**通用**的 `MultiKeyPickerDialog` —— 这一处只管物理键。
         *
         * 我第一版给它也接了「触屏」那一项（还加了"这块区域算给第几个
         * 占位符"的 `placeholderIndex`），而那属于**已被否掉**的
         * "区域挂在组件上"模型。用户的原话:
         *
         * > 算了，我感觉这样**打补丁太难受了**，刚刚的方案漏洞百出，
         * > 我们撤掉吧我重新想一个方案
         *
         * ⚠️ 新模型下区域是**配置级的独立实体**（见 `CustomTouchRegion`），
         * 在配置编辑页的「触屏设置」里加与绑定 —— 所以这里不再认识区域。
         *
         * ⚠️ 手柄摇杆方向**可以选**（`allowStickDirections = true`）:
         * 它由采集层按八段式算出来，推方向时对应槽位的 CPS +1。
         */
        KeySelectorDialog(
            title = "第 ${placeholderIndex + 1} 个 CPS 占位符统计的键",
            hint = buildString {
                append("可以选多个键，它们的点击次数会**相加**。")
                append("注意同一个键位映射下的键共享计数，不会重复计算。")
                append("\n\n手柄摇杆方向也能选：推到那个方向时这一处 CPS 会 +1。")
                if (placeholder != null) {
                    append("\n\n对应文字里的第 ${placeholderIndex + 1} 处「")
                    append(if (placeholder.isMode1) "(cps2)" else "(cps)")
                    append("」—— 已用颜色标出。")
                }
            },
            initialCodes = CustomLayout.cpsKeyCodesAt(text, placeholderIndex),
            allowCombos = false,
            allowStickDirections = true,
            onDismiss = { editingCpsKeysFor = null },
            onConfirm = { codes, _ ->
                draft.replace(text.withCpsKeyCodesAt(placeholderIndex, codes))
                editingCpsKeysFor = null
            },
        )
    }

    /*
     * 字体对话框。
     *
     * ============================================================
     * ⚠️ 拉起 SAF 选择器**必须包 try/catch**（这里踩过坑）
     * ============================================================
     * 现象：点「导入字体文件」→ **字体窗口直接没了**，文件选择器也没起来，
     * 看起来就像"这个按钮只是把窗口关掉"。
     *
     * 根因是 `fontPicker.launch(...)` **抛了异常**：
     * 设备/ROM 上没有能处理 `ACTION_OPEN_DOCUMENT` 的应用时，
     * `ActivityResultLauncher.launch` 会抛 `ActivityNotFoundException`。
     * 而这个异常是从**按钮的 onClick 里**抛出去的，被 Compose 吞掉 ——
     * 于是既不弹选择器、也不报错，只剩"窗口关掉了"这一个可见现象，
     * 完全看不出真正的原因。
     *
     * 所以这里必须自己捕获并**把原因显示出来**（见下面 onImport）。
     */
    if (showFontPicker) {
        FontPickerDialog(
            selectedId = selected?.textStyle()?.fontId.orEmpty(),
            onSelect = { fontId ->
                selected?.let { target ->
                    draft.replace(target.withTextStyle { it.copy(fontId = fontId) })
                }
            },
            onDismiss = { showFontPicker = false },
            /*
             * ⚠️ 这里**不能关掉对话框**：字体选择器是"边导入边选"的用法 ——
             * 它自己带一个「完成」按钮，导入后列表会立刻多出那一项，
             * 用户可以接着点它。关掉的话用户得重新打开一次才能选。
             */
            onImport = {
                /*
                 * ⚠️ 先主动关掉字体对话框，再拉选择器。
                 *
                 * ============================================================
                 * 为什么不能"让对话框开着、选择器盖在上面"
                 * ============================================================
                 * 现象（用户实测）：点「导入字体文件」→ **字体窗口直接没了**，
                 * 选择器也没起来，看起来这个按钮就只会关窗口。
                 *
                 * `AlertDialog` 是**独立窗口**。SAF 选择器一起来，宿主 Activity
                 * 被暂停、对话框窗口失去焦点，系统就会给它一个 dismiss ——
                 * 而 `onDismissRequest` 把它映射成了 `showFontPicker = false`。
                 * 于是对话框的存亡取决于"窗口焦点"，完全不可控。
                 *
                 * 现在不依赖那个窗口活着：**由我们自己关掉它**（行为确定），
                 * 选择器拉起来，导入完成后（见 [reopenFontPicker]）再打开它。
                 */
                showFontPicker = false
                reopenFontPicker = true

                /*
                 * 必须捕获：没有文件选择器时 launch 会抛 ActivityNotFoundException，
                 * 而它从 onClick 里抛出去会被 Compose 吞掉 ——
                 * 用户看到的就是"窗口关掉了、什么都没发生"，完全不知道原因。
                 */
                try {
                    fontPicker.launch(
                        arrayOf(
                            "font/ttf",
                            "font/otf",
                            "font/ttc",
                            "application/x-font-ttf",
                            "application/octet-stream",
                        ),
                    )
                } catch (e: Exception) {
                    AppLog.e(
                        "CustomEditor",
                        "拉起字体选择器失败：${e.javaClass.simpleName}: ${e.message}",
                        e,
                    )
                    reopenFontPicker = false
                    showFontPicker = true
                    Toast.makeText(
                        context,
                        "打不开文件选择器（${e.javaClass.simpleName}）：" +
                            "这台设备上没有能选文件的应用",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            refreshKey = fontRevision,
        )
    }

    if (showBitmapFontPicker) {
        BitmapFontPickerDialog(
            selectedId = selected?.textStyle()?.bitmapFontId.orEmpty(),
            onSelect = { fontId ->
                selected?.let { target ->
                    draft.replace(target.withTextStyle { it.copy(bitmapFontId = fontId) })
                }
            },
            onDismiss = { showBitmapFontPicker = false },
            /*
             * ⚠️ 这里**不关**对话框（与矢量字体那条不同）。
             *
             * 图片字体导入后弹的是我们自己的命名对话框，选择窗口留着才能
             * 让用户看到"新导入的字体出现在列表里"。系统那次 dismiss 由
             * `bitmapFontPicker` 回调里那句 `showBitmapFontPicker = true` 抵消。
             */
            onImport = {
                try {
                    bitmapFontPicker.launch(
                        arrayOf(
                            /*
                             * MIME 要同时覆盖"图片"与"压缩包"。
                             *
                             * ⚠️ 这里**不能**把通配符 MIME 原样写进块注释！
                             * Kotlin 的块注释是**可嵌套**的：注释里出现
                             * "斜杠 + 星号"会被当成嵌套注释的开始，而闭合只有
                             * 一层 —— 于是整段注释永不闭合，后面的代码全被吞掉，
                             * 报出来的却是"某个毫不相关的函数未解析 / Unclosed
                             * comment"，极难定位（这个坑我踩了很久）。
                             *
                             * 所以下面用注释逐条说明，不写那两个字符。
                             */
                            "image/*",                // 直接选 ascii.png
                            "application/zip",        // .zip 与 .mcpack（后者就是 zip）
                            "application/x-zip-compressed",
                            "application/octet-stream", // 有些 ROM 只认这个，否则 .mcpack 选不了
                        ),
                    )
                } catch (e: Exception) {
                    AppLog.e(
                        "CustomEditor",
                        "拉起图片字体选择器失败：${e.javaClass.simpleName}: ${e.message}",
                        e,
                    )
                    Toast.makeText(
                        context,
                        "打不开文件选择器（${e.javaClass.simpleName}）：这台设备上没有能选文件的应用",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            refreshKey = fontRevision,
        )
    }

    /*
     * ============================================================
     * 「更多」
     * ============================================================
     * 放"编辑器相关、但**全局生效**"的选项。
     *
     * ⚠️ 它们不是这份配置的专属设置：画布边框这类东西是**看的方式**，
     * 与正在编辑哪份配置无关。所以存在应用级偏好里、由 [MainActivity]
     * 持有（它顺便负责"从别的页面回来时重读"），这里只调回调。
     */
    if (showMoreMenu) {
        AlertDialog(
            onDismissRequest = { showMoreMenu = false },
            title = { Text("编辑器选项") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "以下选项对所有自定义配置生效。\n" +
                            "画布可以单指拖动平移、双指捏合缩放，" +
                            "右下角的百分比点一下即可复位。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    EditorOptionSwitch(
                        title = "悬浮窗尺寸预览",
                        subtitle = "画出内容包围盒（悬浮窗占用范围）。" +
                            "组件贴到线外就会被裁，建议保持开启",
                        checked = showWindowFrame,
                        onCheckedChange = onShowWindowFrameChange,
                    )

                    EditorOptionSwitch(
                        title = "选中组件尺寸预览",
                        subtitle = "框出当前组件",
                        checked = showSelectedFrame,
                        onCheckedChange = onShowSelectedFrameChange,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    /*
                     * ============================================================
                     * 画布底色
                     * ============================================================
                     * 用户的原话:
                     *
                     * > 我想加一个**画布色值调节**（不随配置导出，只是本地选项，
                     * > 存储逻辑与刚刚提到的两个 switch 相同），因为现在画布是
                     * > **白色的**，如果我要**测试白色描边**，就看不出粗细
                     *
                     * 后来他改了口径:
                     *
                     * > 我觉得可以**换个组件**来写，**不搞自定义色值画布**了，
                     * > 只搞那几个预设，但是不是用 button 写，而是**分段按钮**，
                     * > 这样也**更方便存储**吧
                     *
                     * ⚠️ 所以这里用 [SingleChoiceSegmentedButtonRow]，
                     * 与摇杆那几处"平滑/精准""常规/平滑"的分段按钮**同一个写法**
                     * （`SegmentedButtonDefaults.itemShape(index, count)` 那种）。
                     *
                     * ⚠️ 换掉 `HexColorRow` 之后少了一整条路径:
                     * 十六进制输入、合法性校验、失焦提交、错误提示都不需要了，
                     * 而存档也从"色值"变成"预设 id"（见 [CanvasColorPreset]）。
                     */
                    Text(text = "画布底色", style = MaterialTheme.typography.bodyMedium)
                    MarkdownText(
                        text = "只有画布变，悬浮窗与预览不受影响；" +
                            "这个颜色**不跟随系统深色模式**，所以换成深色之后" +
                            "白色描边看得清。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        CanvasColorPreset.entries.forEachIndexed { index, preset ->
                            SegmentedButton(
                                selected = preset == canvasColor,
                                onClick = { onCanvasColorChange(preset) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = CanvasColorPreset.entries.size,
                                ),
                            ) {
                                Text(preset.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoreMenu = false }) { Text("完成") }
            },
        )
    }

    /*
     * 删除单个组件的确认。
     *
     * 与「恢复默认布局」一样要确认：两者都是**一键就毁掉一段成果**。
     * 弹窗里写清删的是哪一个（类型 + 内容摘要），否则用户很容易
     * 在选中项不是自己以为的那个时点下去 —— 而上一个组件的内容就没了。
     */
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这个${target.typeLabel()}组件？") },
            text = {
                Text(
                    "「${target.summary()}」会从画布上移除。\n\n" +
                        "这一步可以撤回。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        draft.remove(target.id)
                        /*
                         * 删完之后把选中项挪到剩下的第一个。
                         *
                         * 不挪的话 `selectedId` 会指向一个已经不存在的组件，
                         * 属性面板变成"没有选中组件"—— 而用户刚删完，
                         * 正想接着改下一个，多一步点击是多余的。
                         */
                        selectedId = draft.current.components.firstOrNull()?.id
                        pendingDelete = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("恢复默认布局？") },
            text = {
                Text(
                    "会把画布上的组件全部替换成默认布局" +
                        "（一个 Q 键 + 一个 CPS 文本）。\n\n" +
                        "这一步可以撤回。注意「重置参数」是另一件事：" +
                        "自定义布局不会跟着参数一起重置 —— " +
                        "它是你的作品，不该被顺手抹掉。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        draft.resetToDefault()
                        selectedId = draft.current.components.firstOrNull()?.id
                        showResetDialog = false
                    },
                ) {
                    Text("恢复默认")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("取消") }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃未保存的改动？") },
            text = { Text("直接返回会丢弃这次编辑的全部改动。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                ) {
                    Text("放弃")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("继续编辑") }
            },
        )
    }
}

/**
 * 侧栏里的面板容器。
 *
 * 宽度用固定值而不是 `weight`：侧栏是"面板"，它该有多宽由内容决定，
 * 而不是由剩下的空间决定 —— 用 weight 的话手机横屏时面板会窄到滑块没法拖。
 */
@Composable
private fun SidePanelSlot(
    side: EditorPanelSide,
    content: @Composable (Modifier) -> Unit,
) {
    content(
        Modifier
            .width(SIDE_PANEL_WIDTH)
            .fillMaxHeight()
            .navigationBarsPadding()
            /*
             * 贴哪一边就把内边距留在那一边：手势条/挖孔屏在竖屏时
             * 通常在某一条边上，贴边的那一侧要给系统留位置。
             */
            .padding(start = if (side == EditorPanelSide.LEFT) 4.dp else 0.dp),
    )
}

/*
 * ============================================================
 * 顶部功能栏
 * ============================================================
 * 两行：第一行是返回 / 标题 / 撤回恢复 / 保存，第二行是"设置栏位置"。
 */

@Composable
private fun EditorTopBar(
    configName: String,
    dirty: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    side: EditorPanelSide,
    autoChosen: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSideChange: (EditorPanelSide) -> Unit,
    onSave: () -> Unit,
    /** 打开「更多」菜单（画布边框那两个开关在里面） */
    onMore: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "自定义编辑",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = configName + if (dirty) " · 有未保存的改动" else " · 已保存",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dirty) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "撤回")
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "恢复")
            }
            /*
             * 「更多」：竖三点。
             *
             * ============================================================
             * 为什么收进菜单而不是直接摆开关
             * ============================================================
             * 顶栏这一行已经有 返回 / 撤回 / 恢复 / 保存 四件东西，
             * 再塞两个 Switch 会挤成一团（而且 Switch 比图标宽得多）。
             *
             * 做成菜单还有个好处：以后要加"编辑器相关"的选项直接往里放，
             * 顶栏永远不会再变宽。
             */
            IconButton(onClick = onMore) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多")
            }
            Button(
                onClick = onSave,
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Text("保存")
            }
        }

        /*
         * 属性面板停在哪一边：**下 / 左 / 右**三个按钮。
         *
         * ============================================================
         * ⚠️ 没有单独的「自动」按钮（这里换过一次做法）
         * ============================================================
         * 早先这里是四个按钮（下/左/右/自动），"自动"自己占一格 ——
         * 但它不是一个**位置**，而是"位置从哪来"，混在一起很别扭：
         * 选了"自动"之后，用户还是不知道面板现在在哪一边。
         *
         * 现在改成：三个位置按钮，**由自动选出来的那个带后缀 `-自动`**
         * （例如 `左-自动`）。这样一眼就能同时看出两件事：
         * 面板现在在左边，而且这是自动定的、不是我选的。
         *
         * 用户点任意一个按钮 = 自己指定，后缀就没了（并且会记住，
         * 见 MainActivity 里 `editorPanelSideChosen` 的说明）。
         */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "设置栏位置",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EditorPanelSide.selectable.forEach { option ->
                val isCurrent = side == option
                OutlinedButton(
                    onClick = { onSideChange(option) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text(
                        text = if (isCurrent && autoChosen) {
                            "${option.label}-自动"
                        } else {
                            option.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/*
 * ============================================================
 * 画布预览（只读）
 * ============================================================
 */

/**
 * 画布预览。
 *
 * ============================================================
 * 只读，不处理任何触摸
 * ============================================================
 * 画布不接收点击：选中组件靠**上方那一条组件条**。
 * 早先还允许"点画布上的组件来选中"，那需要把点击坐标换算回基础坐标，
 * 而画布的缩放倍率是量出来的 —— 换算错一点就会出现"点 A 选中 B"。
 * 组件条是一排成熟的控件，不需要任何坐标换算。
 *
 * 画布固定 600×600，在可用空间里**等比缩放居中**显示，所以任何屏幕都看得全。
 *
 * ============================================================
 * ⚠️ `scale` 是"基础单位 → dp"的倍率，不是像素比值
 * ============================================================
 * 这里踩过一个很显眼的坑：`CustomKeyCanvas` 内部是
 * `.size((600 * scale).dp)`，它的 `scale` 是**dp 倍率**
 * （悬浮窗传的是 `密度系数 × 整体缩放`）。
 * 早先这里传的是 `可用像素宽 / 600` —— 那是个像素比值，
 * 在 2.75 倍密度的机器上等于把组件又放大 2.75 倍，
 * 于是"虚线框很小、键帽很大、位置还对不上"。
 *
 * 现在统一在 **dp** 里算：先定出画布显示边长（dp），再反推出 dp 倍率交给渲染层。
 * 这样编辑器和悬浮窗走的是同一个公式，只剩整体缩放的区别。
 */
@Composable
private fun CanvasPreview(
    settings: CustomLayoutSettings,
    /**
     * 配置级的**整体字符缩放**（百分比）。
     *
     * ⚠️ 编辑器必须跟着它走:"这里摆成什么样"要和"屏幕上实际什么样"一致。
     */
    overallTextScalePercent: Int,
    selectedId: String?,
    modifier: Modifier = Modifier,
    showWindowFrame: Boolean = true,
    showSelectedFrame: Boolean = true,
    /**
     * 画布**底色**（ARGB）。
     *
     * ⚠️ 由「编辑器选项」里的「画布底色」控制，存在应用级偏好里 ——
     * 见 `AppPrefs.editorCanvasColor`（那里解释了为什么它**不跟主题**、
     * 也**不随配置导出**）。
     */
    canvasColor: CanvasColorPreset = CanvasColorPreset.DEFAULT,
) {
    val canvasWidth = CustomLayout.canvasWidth(settings.components)
    val canvasHeight = CustomLayout.canvasHeight(settings.components)
    val bounds = CustomLayout.bounds(settings.components)

    /*
     * ============================================================
     * 视野：平移 + 缩放
     * ============================================================
     * 需求是"去掉虚线定位区，改成能拖能缩的画布" —— 定位区那层坐标系
     * 本来就是给 X/Y 滑块当刻度用的，而滑块自己已经显示了数值，
     * 那圈虚线更多是干扰。
     *
     * ⚠️ 视野**不持久化**：每次进编辑页都重新对准内容。
     * 记住视野的话，用户上次放大到某个角落、这次进来只看到一片空白，
     * 会以为组件丢了 —— 而"自动对准内容"永远能看到全部组件。
     */
    /*
     * ⚠️ key 必须是**稳定**的东西，不能用 `settings`（这里错过一次）。
     *
     * `settings` 是 `draft.current` 派生的，**每次编辑都会换一个新对象**
     * （改一个字段、加一个组件…）。用它当 key 的后果：
     * 用户一改内容，`zoom/panX/panY` 就被重新初始化 ——
     * 表现是"每次编辑后画布都跳回初始视野"，看起来像画布坏了。
     *
     * 这里用空 key：视野在这个页面的生命周期内保持不变，
     * 离开页面（重组销毁）自然重置，正是需求要的"每次打开对准内容"。
     */
    var zoom by remember { mutableStateOf(DEFAULT_ZOOM) }
    var panX by remember { mutableStateOf(0f) }
    var panY by remember { mutableStateOf(0f) }

    /*
     * 预览区的实际尺寸（dp）。
     *
     * ⚠️ `pointerInput` 的 lambda 里**拿不到** `BoxWithConstraints` 的
     * `maxWidth/maxHeight`（那是作用域内的，modifier 在作用域外定义），
     * 所以在这里用 `onSizeChanged` 记一份，供"锚点缩放"计算预览区中心。
     */
    var previewSize by remember { mutableStateOf(Size.Zero) }

    // ⚠️ 不能叫 density：Canvas 的 DrawScope 自带同名属性，会撞上
    val localDensity = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            /* 记录实际尺寸供手势用，见 [previewSize] */
            .onSizeChanged {
                previewSize = Size(it.width / localDensity.density, it.height / localDensity.density)
            }
            /*
             * ============================================================
             * ⚠️⚠️ 画布底色铺在**整个预览区**，不是只铺中间那个方块
             * ============================================================
             * 用户的原话:
             *
             * > 你这变色的地方就**一小块正方形**啊，你应该变**整个画布**吧
             *
             * ⚠️ 我第一版把 `.background(canvasColor)` 加在了中间那个
             * `600×scale` 的 Box 上 —— 于是只有那个方块变色，
             * 周围一圈仍是主题色。**看起来就是"一块补丁"**。
             *
             * ⚠️ 现在改在这一层（[CanvasPreview] 的根，也就是用户眼里的
             * "整个画布区域"），所以底色铺满、无边缝。
             *
             * ⚠️ 顺带把"跟随系统深色模式"这件事也解决了:
             * 原来这里读的是 `MaterialTheme.colorScheme.surfaceContainerLowest`
             * （主题色，深色模式会变暗），现在读的是一个**明确的 ARGB** ——
             * 那正是用户要的"调系统深色模式画布不该跟着变"。
             *
             * ⚠️ 中间那个方块上**不再重复铺一次**底色:
             * 同一块区域铺两层同色是白费，而且两层不一致时会出现
             * 一圈不该有的边（正是这个 bug 的来源）。
             */
            .background(Color(canvasColor.argb))
            /*
             * ⚠️ 必须裁剪到自己的边界。
             *
             * 不裁剪的话，画布被平移到视野之外时**会画到预览区外面**，
             * 盖住上方的组件条、右边的属性面板 —— 看起来就是"层级错了"。
             * `graphicsLayer` 的平移发生在绘制阶段，父容器不裁剪就拦不住它。
             */
            .clipToBounds()
            /*
             * ⚠️ 手势挂在这一层（整个预览区），**不挂在父级**。
             *
             * 之前废弃的可拖动方案出过"别处的滑块和开关点不了"——
             * 根因就是手势检测铺在了比内容更大的范围上，把点击都吃掉了。
             * 挂在这里时，命中范围严格等于预览区，右边的属性面板
             * 与上方的组件条都在它之外，不可能被影响。
             */
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    val oldZoom = zoom
                    val next = (oldZoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val ratio = if (oldZoom <= 0f) 1f else next / oldZoom

                    /*
                     * ============================================================
                     * ⚠️⚠️ **以手势中心为锚点缩放 + 1:1 跟手**（2026-12-12 重写）
                     * ============================================================
                     * 用户："缩放的手感有点奇怪，不像画画软件那样跟手。"
                     *
                     * 旧写法有两个问题：
                     *
                     * | 问题 | 后果 |
                     * |---|---|
                     * | `pan.x * PAN_SENSITIVITY`（0.5） | 手指走 100px、画布只走 50px → **拖不动** |
                     * | `panX * ratio` | 只是等比缩放平移量，**不是以手指为锚点**，捏合时内容会"滑走" |
                     *
                     * 画画软件的手感是：
                     * 1. **平移 1:1 跟手**（手指动多少，画布动多少）；
                     * 2. **缩放时手指下面那个点不动**（锚点在 centroid）。
                     *
                     * 锚点缩放的推导：设平移量为 `t`、缩放为 `s`，
                     * 屏上一点 `p` 对应的内容坐标是 `(p - t) / s`。
                     * 要求缩放后同一个内容坐标仍落在 `p` 上：
                     * ```
                     * (p - t') / s' = (p - t) / s
                     * ⇒ t' = p - (p - t) * s' / s = p - (p - t) * ratio
                     * ```
                     * 于是先算 `t_new = p - (p - t) * ratio`，再叠加本帧的 `pan`。
                     *
                     * ⚠️ `pan` 是**屏幕像素**，而 `panX/panY` 是 **dp** —— 要除以密度。
                     * 漏了这一步在 3x 屏上就是"手指走 3 倍距离画布才动 1 倍"，
                     * 手感同样很怪（而且不同设备表现不一样）。
                     */
                    val density = localDensity.density
                    val panDpX = pan.x / density
                    val panDpY = pan.y / density

                    /*
                     * ⚠️ `centroid` 是**相对这个预览区左上角**的像素坐标；
                     * 而 `panX/panY` 是相对"内容居中位置"的 dp 偏移。
                     * 这里统一在 dp 里算：先把 centroid 换成 dp，
                     * 再以预览区中心为原点。
                     *
                     * ⚠️ 预览区尺寸从 [previewSize] 取 —— `pointerInput` 的 lambda
                     * 拿不到 `BoxWithConstraints` 的 `maxWidth/maxHeight`（那是
                     * 外层作用域），所以用 `onSizeChanged` 记下来。
                     */
                    val pivotX = centroid.x / density - previewSize.width / 2f
                    val pivotY = centroid.y / density - previewSize.height / 2f

                    panX = pivotX - (pivotX - panX) * ratio + panDpX
                    panY = pivotY - (pivotY - panY) * ratio + panDpY
                    zoom = next
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        /*
         * 初始倍率：让**内容包围盒**刚好装进预览区。
         *
         * 早先是让 600×600 的定位区装进预览区（`coerceIn(..., 1f)`），
         * 于是内容只占定位区的一小块时，画面上就是"内容缩在左上角" ——
         * 这正是需求里说的"偏左上"。现在改成对准内容。
         */
        val fitScale = remember(maxWidth, maxHeight, bounds.width, bounds.height) {
            if (bounds.width <= 0f || bounds.height <= 0f) {
                1f
            } else {
                minOf(
                    maxWidth.value / bounds.width,
                    maxHeight.value / bounds.height,
                ).coerceIn(MIN_ZOOM, MAX_ZOOM)
            }
        }

        // 实际用于渲染的 dp 倍率：基础单位 → dp
        val scaleDp = fitScale * zoom

        /*
         * ⚠️⚠️ **居中只在"内容比预览区小"时生效**（2026-12-12，"组件往右下角跑"的修复）
         * ============================================================
         * 用户实测：平板把画布放大到 **300%+** 时，组件开始朝**右下角**跑
         * （实际坐标没动，只是渲染位置跑了）。
         *
         * 旧写法：
         * ```kotlin
         * val offsetX = (previewWidth - contentWidth * scale) / 2f - contentLeft + panX
         * ```
         * `previewWidth` 是**固定的预览区宽度**。内容一旦比预览区宽，
         * `(previewWidth - 内容宽) / 2` 就是**负数**，而且随缩放**线性变大** ——
         * 于是整块画布被越推越往左/上，视觉上组件就是往右/下跑。
         * 触发比例正好是"内容刚好塞满预览区"那一刻，与用户实测对得上。
         *
         * ⚠️ 现在改成**只在放得下时居中，放不下就固定左上角**：
         * ```kotlin
         * val free = previewW - contentW * scale
         * val centerShift = maxOf(free / 2f, 0f)     // ← 关键：负数截成 0
         * ```
         * 放不下时 `centerShift = 0`，画布左上角钉在原点，不会再漂。
         * 用户想看别处就靠 `pan`。
         */
        /*
         * ============================================================
         * ⚠️⚠️ **居中 / 取景要用「容器尺寸」，不能用 `bounds`**（2026-12-19 修）
         * ============================================================
         * 用户实测："每次进入画布自动定位很偏，偏左/偏右/偏上都有"。
         *
         * 根因：容器（下面那个 `Box`）的尺寸是 `canvasExtentX × scale`，
         * 而这里算居中用的是 `bounds.width` ——
         * **两者只在 `canvasLeft == 0` 时才相等**。
         *
         * 当组件在负坐标（这份配置里 `x = -550`）时：
         * - 容器从 `-550` 开始，宽 `1150`
         * - `offsetX` 按 `bounds`（宽 882）凑居中
         * → 差一个 `canvasLeft × scale`，画面就偏了。
         *
         * 现在统一用容器的左边界/尺寸：
         * - `containerLeftDp` = `canvasLeftX × scale`（容器起点）
         * - `containerWidthDp` = `canvasExtentX × scale`
         * 这样无论有没有负坐标，居中都是对的。
         */
        val containerLeftDp = canvasLeftX(bounds) * scaleDp
        val containerTopDp = canvasTopY(bounds) * scaleDp
        val containerWidthDp = canvasExtentX(bounds, canvasWidth) * scaleDp
        val containerHeightDp = canvasExtentY(bounds, canvasHeight) * scaleDp
        val freeWidthDp = maxWidth.value - containerWidthDp
        val freeHeightDp = maxHeight.value - containerHeightDp
        val centerShiftXDp = maxOf(freeWidthDp / 2f, 0f)
        val centerShiftYDp = maxOf(freeHeightDp / 2f, 0f)
        val offsetXDp = centerShiftXDp - containerLeftDp + panX
        val offsetYDp = centerShiftYDp - containerTopDp + panY

        Box(
            modifier = Modifier
                /*
                 * ⚠️⚠️ **必须解除父级的尺寸上限**（2026-12-12，"组件被压缩"的真正根因）
                 * ============================================================
                 * 用户实测：组件在 (0,0)、100×100，手机缩放到 **100%** 就开始压缩，
                 * 平板要 **137%**，而且**先压缩下面、再压缩右边**。
                 *
                 * 这个现象说明**内容根本没超出画布**，是**画布自己**被压小了 ——
                 * 而画布外层是 `BoxWithConstraints` 里的 `Box`，尺寸**恰好等于预览区**
                 * （就是屏幕上能看到的那一块）。
                 *
                 * Compose 的 `Modifier.size()` 只是"**请求**"尺寸：父级给的最大约束
                 * 更小时，子项会被**压到父级上限**。画布一放大就超过预览区，
                 * 于是画布被压扁；先到上限的是高度，所以"先压缩下面"。
                 *
                 * ⚠️ `wrapContentSize(unbounded = true)` 让这个节点**不受父级最大尺寸
                 * 限制**，可以按自己的尺寸伸出去。超出预览区的部分由上面那层
                 * `clipToBounds()` 裁掉（那是**想让**它裁的 —— 画布平移出视野就该看不见）。
                 */
                .wrapContentSize(unbounded = true)
                .graphicsLayer {
                    /*
                     * ⚠️ **不要再在这里扣 `canvasLeft`**（2026-12-19）。
                     * ============================================================
                     * 上面算 `offsetXDp` 时已经扣过一次（`containerLeftDp`）——
                     * 这里再扣就变成**双倍偏移**（负坐标的配置会偏到屏幕外）。
                     *
                     * 所以这里只用已经含了容器偏移的 `offsetXDp/offsetYDp`。
                     */
                    translationX = offsetXDp * localDensity.density
                    translationY = offsetYDp * localDensity.density
                }
                /*
                 * ⚠️⚠️ **容器尺寸 = 定位区 ∪ 内容包围盒**（2026-12-12）
                 * ============================================================
                 * 用户报过两件事，是**同一个几何问题**的两面：
                 * 1. "放大倍率过大时，屏幕右侧的组件会向左压缩，下面的组件会向上压缩"；
                 * 2. "编辑栏放在左/右时，画布渲染不完整"（改成只用包围盒之后出现的）。
                 *
                 * 根因：这个画布的坐标系原点固定是 **(0, 0)** ——
                 * 组件的 `offset` 用的是**绝对基础坐标**（见 `CustomKeyGrid` 里的
                 * `.offset(x = component.x * scale, …)`），`drawCanvasFrame` 画窗口框
                 * 也用 `bounds.offsetX * pxPerBase`。所以容器必须覆盖
                 * **从原点起**、直到"内容与定位区里更远的那个"。
                 *
                 * | 之前的写法 | 后果 |
                 * |---|---|
                 * | 只用 `BASE_CANVAS`（600） | 组件超出 600 时被父 Box 挤压 → 右/下压缩 |
                 * | 只用 `bounds.width` | 内容左上角不在原点时**原点之前的区域没了** → 画布不完整 |
                 *
                 * ⚠️ 所以取**两者较大值**：
                 * - `BASE_CANVAS` 保证定位区（滑块刻度范围）始终完整可见；
                 * - `bounds` 保证超出定位区的组件不被挤。
                 */
                .size(
                    safeDp(canvasExtentX(bounds, canvasWidth) * scaleDp).dp,
                    safeDp(canvasExtentY(bounds, canvasHeight) * scaleDp).dp,
                )
                /*
                 * ⚠️ 这一层**不铺底色** —— 底色由预览区根那一层铺满
                 * （见 [CanvasPreview] 里 `.background(Color(canvasColor.argb))` 的说明）。
                 *
                 * ⚠️ 我第一版在这里铺过一次，结果是"只有中间那个方块变色、
                 * 周围一圈还是主题色"（用户的原话:"你这变色的地方就
                 * **一小块正方形**啊"）。**同一块区域铺两层同色是白费**，
                 * 两层不一致时反而会出现一圈不该有的边。
                 *
                 * ⚠️ 这里只负责画**网格与窗口边框**（`drawBehind`），
                 * 它们画在父层的底色**之上**。
                 */
                .drawBehind {
                    drawCanvasFrame(
                        scale = scaleDp,
                        bounds = bounds,
                        showWindowFrame = showWindowFrame,
                    )
                },
        ) {
            /*
             * 组件：与悬浮窗**同一段渲染**。
             *
             * ⚠️ 编辑器**不能**让画布自适应容器（`fitToContainer` 保持默认的
             * false）：这里画的是固定 600×600 的定位区，内容尺寸必须与
             * 滑块刻度严格对应 —— 跟着容器伸缩的话，拖动组件时
             * "看到的位移"和"坐标变化"就对不上了。
             */
            CustomKeyCanvas(
                settings = settings,
                pressedCodes = emptySet(),
                scale = scaleDp,
                /*
                 * ⚠️ 必须与上面 `.size()` 的容器尺寸**完全一致** ——
                 * 见 [canvasExtentX] 的说明（定位区 ∪ 包围盒）。
                 *
                 * ⚠️ 曾经这里改成只用 `bounds.width`，结果"编辑栏放在左/右时
                 * 画布渲染不完整"：`CustomKeyCanvas` 内部按**绝对坐标**摆放组件，
                 * 容器一缩小，原点附近的区域就没了。
                 */
                baseWidth = canvasExtentX(bounds, canvasWidth),
                baseHeight = canvasExtentY(bounds, canvasHeight),
                /*
                 * ⚠️ 把配置级的**整体字符缩放**也带上:
                 * 用户在配置编辑页把它调到 120% 之后，进这个编辑器看到的
                 * 必须也是 120% —— 否则"这里摆好的样子"和"屏幕上实际的样子"
                 * 对不上，而这个编辑器的全部意义就是所见即所得。
                 */
                overallTextScalePercent = overallTextScalePercent,
                /* ⚠️ 媒体静态预览（用户要求:预览静态就好，不要动态） */
                staticMedia = true,
                /* ⚠️ 预览固定 120（与 (cps) 预览显示 0 同理:动态值会让画布每秒重排） */
                fps = 120.0,
                /*
                 * ⚠️ 时间占位符在预览里也是**静态**的，固定 12:34:56。
                 * 与 `fps = 120.0` 同一个思路：预览静态、实际动态。
                 */
                clockPreviewMillis = CLOCK_PREVIEW_MILLIS,
            )

            if (showSelectedFrame) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val selected = settings.components.firstOrNull { it.id == selectedId }
                    if (selected != null) {
                        drawRect(
                            color = Color(0xFF3380FF),
                            topLeft = Offset(
                                selected.x * scaleDp * localDensity.density,
                                selected.y * scaleDp * localDensity.density,
                            ),
                            size = Size(
                                selected.width * scaleDp * localDensity.density,
                                selected.height * scaleDp * localDensity.density,
                            ),
                            style = Stroke(width = SELECTION_STROKE_DP * localDensity.density),
                        )
                    }
                }
            }
        }

        /*
         * 缩放百分比：**固定在预览区右下角**。
         *
         * ⚠️ 必须放在这一层（`BoxWithConstraints` 的直接子级），
         * **不能**放进上面那个会被平移的 Box 里 —— 放进去它就会
         * 跟着画布一起动，"数字跟着手跑"，看起来像坏了。
         *
         * 需求是"角落显示百分比"而不是放一个滑块 —— 它只是个读数，
         * 调节靠双指捏合，所以做成一小块半透明标签，不占操作面积。
         */
        ZoomBadge(
            zoom = zoom,
            onReset = {
                zoom = DEFAULT_ZOOM
                panX = 0f
                panY = 0f
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp),
            /* ⚠️ 画布底色可调，角标要按它换深浅才看得见 */
            canvasColor = canvasColor,
        )
    }
}

/**
 * 「更多」里的一行开关。
 *
 * 与项目里 [SwitchItem] 的区别：这个是给**对话框内部**用的，
 * 不带卡片分割线、左边距也更小（弹窗本身已经很窄）。
 */
@Composable
private fun EditorOptionSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    /*
     * ⚠️ 副标题受「显示设置项说明」控制（2026-12-12）。
     *
     * 弹窗里连着好几个选项，每个都带一段说明，关掉说明之后会清爽很多
     * （用户原话："不然确实看起来太多字了"）。
     */
    val showDescriptions = SettingSubtitlesVisibility.enabled

    Row(
        modifier = Modifier
            .fillMaxWidth()
            /*
             * 整行可点：只点那个 Switch 太小，而这是弹窗里唯一要点的东西。
             * 与设置页里那些 SettingItem 的做法一致。
             */
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (showDescriptions) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 进入编辑页时的初始缩放（相对"内容刚好装下"那个倍率）。
 *
 * 取 0.5 而不是 1：装满预览区时组件显得很大、看得到的关系少，
 * 而编辑时更需要"一眼看清整块布局"。
 */
private const val DEFAULT_ZOOM = 0.5f

/*
 * ⚠️ `PAN_SENSITIVITY` 已删除（2026-12-12）。
 *
 * 原来是 0.5 的阻尼 —— 手指走两格、画布只走一格，
 * 与画画软件的手感完全相反（用户："不像画画软件那样跟手"）。
 * 现在改成 **1:1 跟手**，见手势那段说明。
 */

/** 缩放倍率的可调范围 */
private const val MIN_ZOOM = 0.25f
private const val MAX_ZOOM = 6f

/**
 * 角落的缩放读数。
 *
 * 点一下复位（回到"对准内容"的初始视野）——
 * 拖乱之后想回到原样是常见需求，而为它单独放个按钮不值当。
 */
@Composable
private fun ZoomBadge(
    zoom: Float,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    /** 画布底色 —— 角标要按它的明暗自适应（见下面那段说明） */
    canvasColor: CanvasColorPreset = CanvasColorPreset.DEFAULT,
) {
    Surface(
        onClick = onReset,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        /*
         * ============================================================
         * ⚠️ 角标颜色**按画布底色的明暗自适应**
         * ============================================================
         * 它原来是半透明的主题色（`surfaceContainerHigh`）—— 那在
         * "画布跟着主题走"的年代是对的。
         *
         * ⚠️ 但画布底色现在是**用户随便调的**（见 [CanvasPreview]）:
         * 把画布调成浅色后，浅色的角标就**糊在浅底上看不见了**。
         *
         * ⚠️ 所以改成按底色的**感知亮度**二选一:
         *
         * | 画布 | 角标 |
         * |---|---|
         * | 亮（白/浅灰） | **深色**底 + 白字 |
         * | 暗（深灰/黑） | **浅色**底 + 黑字 |
         *
         * ⚠️ 用**固定的深浅两套**而不是继续跟主题:角标要对比的是
         * **画布**，不是应用主题 —— 跟着主题走正是它现在会看不见的原因。
         */
        color = if (canvasColor.argb.isLightCanvas()) {
            Color(0xCC202020)
        } else {
            Color(0xCCF0F0F0)
        },
    ) {
        Text(
            text = "${(zoom * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = if (canvasColor.argb.isLightCanvas()) Color.White else Color.Black,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * 这个画布底色算不算"亮色" —— 决定角标该用深色还是浅色。
 *
 * ⚠️ 用**感知亮度**（`0.299R + 0.587G + 0.114B`）而不是简单的
 * `(r+g+b)/3`:人眼对绿最敏感、对蓝最不敏感，等权平均会把
 * 纯蓝（`#0000FF`，看起来很深）算成中等亮度，于是给它配浅色角标、
 * 结果在深蓝上看不清。
 *
 * ⚠️ 阈值取 `0.6` 而不是 `0.5`:偏保守一点，宁可给亮底配深角标 ——
 * 白底上出现浅角标是最常见的难看情况（默认底色就是白的）。
 */
private fun Int.isLightCanvas(): Boolean {
    val r = (this shr 16) and 0xFF
    val g = (this shr 8) and 0xFF
    val b = this and 0xFF
    /* 0..255 → 0..1 */
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 > 0.6
}

/**
 * 画布底板：淡网格 + **悬浮窗范围**（内容包围盒）。
 *
 * ============================================================
 * ⚠️ 定位区那圈虚线已经去掉了
 * ============================================================
 * 它原来标的是"X/Y 滑块能取到的范围"（固定 600×600）。但滑块自己
 * 就把数值写在那儿了，这圈虚线除了占视觉、让人以为"画布就这么大"
 * 之外没有别的作用；而且内容缩在定位区一角时，画面看起来就是
 * "内容偏左上"。
 *
 * 现在改成：视野**对准内容**（见 [CanvasPreview]），虚线不再需要。
 * 定位区依然是 600×600、滑块范围也没变 —— 变的只是"画不画那圈线"。
 *
 * `DrawScope` 里的长度都是**像素**，而 [scale] 是 dp 倍率，
 * 所以要乘 `density` 才能把基础单位换算成像素。
 * 网格间距随缩放走，并吸附到 20 的整数倍 —— 否则小倍率下网格会糊成一片。
 *
 * @param bounds 内容包围盒 = 窗口范围；`visible = false` 时说明没有组件，
 *   这时不画框（画一个 1×1 的框只会让人困惑），由界面上的文字提示代替。
 * @param showWindowFrame 是否画出窗口范围（可在设置里关掉）
 */
private fun DrawScope.drawCanvasFrame(
    scale: Float,
    bounds: CustomLayout.Bounds,
    showWindowFrame: Boolean,
) {
    val pxPerBase = scale * density

    /*
     * ⚠️ **网格已删**（2026-12-19 用户要求）。
     * ============================================================
     * 用户原话：
     * > "一个无限大的画布里有个 600×600 的网格，还啥都没用，不是很奇怪吗"
     *
     * 网格原本是"定位区刻度"的可视化 —— 但定位区已经不再是 600×600 的框
     * （容器现在按内容包围盒 ∪ 定位区算），网格跟着容器铺满只是干扰。
     *
     * 现在只画**窗口范围框**（下面那段），它标的是真正的悬浮窗大小。
     */

    /*
     * 窗口范围：**真正的悬浮窗大小**（内容包围盒）。实线 + 主题色。
     *
     * ⚠️ 这条线是"摆出来的东西在屏幕上占多大"的**唯一**提示 ——
     * 所以默认开着，只在用户主动关掉时才不画。
     */
    if (showWindowFrame && bounds.visible) {
        drawRect(
            color = Color(0xCC3380FF),
            topLeft = Offset(bounds.offsetX * pxPerBase, bounds.offsetY * pxPerBase),
            size = Size(bounds.width * pxPerBase, bounds.height * pxPerBase),
            style = Stroke(width = 1.5f * density),
        )
    }
}

/**
 * 画布一边的 dp 值，**夹到 Compose 能表示的范围**内（2026-12-12 崩溃修复）。
 *
 * Compose 的 `Constraints` 用 `Short` 存尺寸，上限 **32767**，超过就抛：
 * `IllegalArgumentException: Can't represent a width of 32767 and height of 32767 in Constraints`
 *
 * ⚠️ `scaleDp = fitScale × zoom` 两者各自最大 6 倍、**乘积 36 倍**，
 * 内容包围盒一大就突破。这里夹的是**最终的 dp 值**（上限取决于画布绝对尺寸）。
 *
 * ⚠️ 取 8000 而不是 32767：那个上限是**像素**，而 `size()` 收 dp ——
 * 高密度屏（density 3+）下 10000dp × 3 = 30000px 已逼近上限。
 *
 * ⚠️ 非有限值也要挡：`size(NaN.dp)` 同样会崩。
 */
private fun safeDp(value: Float): Float {
    if (!value.isFinite()) return 0f
    return value.coerceIn(0f, COMPOSE_MAX_CANVAS_DP)
}

/** 画布单边的保守上限（dp）。见 [safeDp] 的推导 */
private const val COMPOSE_MAX_CANVAS_DP = 8_000f
/**
 * 画布**容器**在某个方向要多大（基础单位）。
 *
 * ============================================================
 * ⚠️ 为什么是"定位区 ∪ 包围盒"，而不是二者之一
 * ============================================================
 * 这个画布的坐标系原点是固定的 **(0, 0)**：
 * - 组件的 `offset` 用**绝对基础坐标**（`component.x * scale`）；
 * - `drawCanvasFrame` 画窗口框也用 `bounds.offsetX * pxPerBase`。
 *
 * 于是容器必须覆盖 **从原点起** 到"内容与定位区里更远的那个"：
 *
 * | 只用其中一边 | 后果 |
 * |---|---|
 * | 只有 `BASE_CANVAS`（600） | 组件超出 600 时被父 Box 挤压 → 右侧/下方组件"压缩" |
 * | 只有 `bounds.width` | 内容不在原点时，原点附近区域没了 → 画布渲染不完整 |
 *
 * ⚠️ 左边/上边为负的组件（坐标 < 0）**不扩大**容器：
 * 负坐标本来就画在容器外，那是"贴边/出界"的正常表现，
 * 靠 `panX/panY` 平移去看。扩大容器到负数方向需要改坐标系原点，
 * 牵动组件摆放与边框绘制两处，风险远大于收益。
 */
/**
 * 画布**容器**在某一个方向上要多大（基础单位）。
 *
 * ============================================================
 * ⚠️ 为什么是"定位区 ∪ 包围盒"，而不是二者之一
 * ============================================================
 * 这个画布的坐标系原点是固定的 **(0, 0)**：
 * - 组件的 `offset` 用**绝对基础坐标**（`component.x * scale`）；
 * - `drawCanvasFrame` 画窗口框也用 `bounds.offsetX * pxPerBase`。
 *
 * 于是容器必须覆盖 **从原点起** 到"内容与定位区里更远的那个"：
 *
 * | 只用其中一边 | 后果 |
 * |---|---|
 * | 只有 `BASE_CANVAS`（600） | 组件超出 600 时被父 Box 挤压 → 右侧/下方组件"压缩" |
 * | 只有 `bounds.width` | 内容不在原点时，原点附近区域没了 → 画布渲染不完整 |
 *
 * ⚠️ 左边/上边为负的组件（坐标 < 0）**不扩大**容器：
 * 负坐标本来就画在容器外，那是"贴边/出界"的正常表现，
 * 靠 `panX/panY` 平移去看。扩大容器到负数方向需要改坐标系原点，
 * 牵动组件摆放与边框绘制两处，风险远大于收益。
 */
private fun canvasExtentX(bounds: CustomLayout.Bounds, baseCanvas: Float): Float =
    /*
     * ⚠️⚠️ **要把负坐标也包进来**（2026-12-19，用户报的 "宽 882 的组件只画到 600"）。
     * ============================================================
     * 之前是 `maxOf(600, offsetX + width)` —— 只考虑**从 0 起**到右端。
     * 一旦组件的 x 为负（这份配置里最大的那个是 x = -550、宽 882），
     * 容器取的是 600，而组件从 -550 开始画 → **-550..0 那段在容器外、被裁掉**，
     * 屏幕上看起来"组件被截成 600"。
     *
     * 但蓝框（`drawCanvasFrame` 的 `drawRect`）是 `drawBehind` 画的，
     * `DrawScope` 不裁剪 → 它画得出负坐标那段。
     * 这就是用户说的"多余部分能被选中蓝框识别但渲染不出来"。
     *
     * 现在容器覆盖 `min(0, offsetX) .. max(600, offsetX + width)`，
     * 宽度是右端减左端；内容再整体右移 `-left`（见下面的 `translationX`）。
     */
    maxOf(baseCanvas, bounds.offsetX + bounds.width) - canvasLeftX(bounds)

/** 竖向，见 [canvasExtentX] 的说明 */
private fun canvasExtentY(bounds: CustomLayout.Bounds, baseCanvas: Float): Float =
    maxOf(baseCanvas, bounds.offsetY + bounds.height) - canvasTopY(bounds)

/**
 * 画布容器的**左边界**（基础单位）：负坐标的组件要求容器往左扩。
 *
 * ⚠️ 正常情况下 `bounds.offsetX >= 0` → 返回 0（容器从 0 开始，与以前一样）。
 */
private fun canvasLeftX(bounds: CustomLayout.Bounds): Float = minOf(0f, bounds.offsetX)

/** 画布容器的**上边界**，见 [canvasLeftX] */
private fun canvasTopY(bounds: CustomLayout.Bounds): Float = minOf(0f, bounds.offsetY)
/**
 * 复制一份组件、改掉 [CustomComponent.hidden]（2026-12-13 图层功能）。
 *
 * ⚠️ 为什么用扩展 + `when` 而不是给接口加一个 `withHidden` 方法：
 * 接口是 `sealed`，加方法就得 4 个 data class 各实现一遍；
 * 这里集中一处，加新组件类型时编译器会在这里报错提醒。
 */
private fun CustomComponent.withHidden(hidden: Boolean): CustomComponent = when (this) {
    is com.something.sthkey.domain.custom.KeyComponent -> copy(hidden = hidden)
    is com.something.sthkey.domain.custom.TextComponent -> copy(hidden = hidden)
    is com.something.sthkey.domain.custom.JoystickComponent -> copy(hidden = hidden)
    is com.something.sthkey.domain.custom.MediaComponent -> copy(hidden = hidden)
}
