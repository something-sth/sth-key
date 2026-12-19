package com.something.sthkey.ui.feature.config

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.something.sthkey.core.prefs.AppPrefs
import com.something.sthkey.data.config.ConfigPackageCodec
import com.something.sthkey.data.config.ConfigPackageManager
import com.something.sthkey.data.config.ExportMethod
import com.something.sthkey.data.config.GroupPackageCodec
import com.something.sthkey.data.config.GroupPackageManager
import com.something.sthkey.data.config.JsonConfigCodec
import com.something.sthkey.domain.config.ConfigGroup
import com.something.sthkey.domain.config.KeyStrokesConfig
import com.something.sthkey.domain.style.OverlayStyleDescriptor
import com.something.sthkey.domain.style.OverlayStyleRegistry
import com.something.sthkey.domain.style.StyleCategory
import com.something.sthkey.ui.component.AppDropdownMenu
import com.something.sthkey.ui.component.AppMenuItem
import com.something.sthkey.ui.component.ScrollableScreen
import com.something.sthkey.ui.component.SectionHint
import com.something.sthkey.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext



/**
 * 空描述的占位串。
 *
 * ⚠️ 不能画空格，也不能不画 —— 不画的话卡片会矮一截（高度不统一），
 * 画空格的话看起来像渲染坏了。
 *
 * 四个字，简短，而且**告诉用户这里本该是描述**，不是废话。
 */
private const val DESCRIPTION_PLACEHOLDER = "暂无描述"

/**
 * 配置列表页（配置 Tab 的首页）。
 *
 * ============================================================
 * 这一版：只做增删改，"当前配置"的概念已经删除
 * ============================================================
 * 旧版本点一下卡片 = 把它设为"当前生效的配置"，悬浮窗就显示它。
 * 多悬浮窗之后**每一份开着的配置都有自己的窗口**（开关在主页），
 * "当前是哪一份"不再对应任何真实状态，所以：
 *
 * - 卡片不再有"使用中"的高亮；
 * - 点卡片 = 编辑它（最常用的动作，省掉一次瞄准小按钮）；
 * - 悬浮窗开关统一在主页，这里不重复放一份（同一个设置出现在两个地方，
 *   迟早出现"这里关了那里还亮着"）。
 *
 * 关于"拖动排序"：这一版**没有做**。之前那版实现质量太差（拖动过程与列表重排
 * 互相干扰，手感很糟），与其留着一个难用的功能，不如先去掉，
 * 等有精力时再单独做一版（配置顺序本身已经按列表顺序保存，接口还在）。
 */
@Composable
fun ConfigListScreen(
    viewModel: MainViewModel,
    onEditConfig: (String) -> Unit,
    onEditGroup: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // 每次重组都从仓库取最新列表：配置只有个位数，复制开销可忽略，
    // 换来的是"增删/改名后列表一定是最新的"，不需要手动维护刷新令牌
    val configs = viewModel.allConfigs()

    /*
     * ============================================================
     * ⚠️ 配置组合:成员从配置列表里**隐藏**，只留没被分组的配置
     * ============================================================
     * 用户的原话:
     *
     * > 创建后，如有选择添加的配置，则原有配置页选择的那几个配置会消失
     *
     * ⚠️ "消失"不是删除，只是**不在这一页显示** —— 解散组合后会回来。
     * 判断依据是 `viewModel.groupedConfigIds()`（所有组合的成员并集），
     * 而不是"当前组合"，因为一个配置最多属于一个组合，所以并集就够了。
     */
    val groups = viewModel.groups
    val groupedIds = remember(groups) { groups.flatMap { it.memberIds }.toSet() }
    val ungrouped = configs.filterNot { it.id in groupedIds }

    /*
     * ⚠️ 组合排在**前面**:它们是容器，先看到"有哪些组"，再看零散的配置，
     * 比"零散配置里夹着几个组"更好找。组与组的顺序 = 创建顺序。
     */
    val items: List<ConfigListItem> = buildList {
        groups.forEach { add(ConfigListItem.GroupItem(it)) }
        ungrouped.forEach { add(ConfigListItem.ConfigItem(it)) }
    }

    // 重命名不改变列表长度，靠版本号保证列表刷新
    val listRevision = viewModel.configVersion + viewModel.groupsVersion

    /*
     * ============================================================
     * 列表排版：由**设置页**决定（这里的入口不提供切换）
     * ============================================================
     * ⚠️ 刻意**不在这一页放排版切换**。
     *
     * 这一页是"挑配置、编辑配置"的地方，排版是"一次性偏好"——
     * 混在一起会让每次操作都要面对一堆与当前任务无关的开关。
     * 而且顶部已经有「导入配置」按钮，再塞切换控件会越来越挤。
     *
     * 偏好从 `AppPrefs` 读：它是**应用级**的，不属于任何一份配置，
     * 所以导出配置时不会把"你的列表长什么样"带给别人。
     */
    val prefs = remember { AppPrefs.get(context) }
    var showDescription by remember { mutableStateOf(prefs.configListShowDescription) }
    var compactActions by remember { mutableStateOf(prefs.configListCompactActions) }
    var columns by remember { mutableStateOf(prefs.configListColumns) }

    /*
     * 每次回到这一页（ON_RESUME）重新读一次偏好。
     *
     * ============================================================
     * ⚠️ 为什么不能只在 `remember` 里读一次
     * ============================================================
     * 用户去设置页改完再回来时，这个页面在导航栈里可能**没有被销毁重建**，
     * 于是看到的还是旧排版 —— 表现为"设置里改了没生效，要重启应用才行"。
     *
     * 也**不能用 `LaunchedEffect(某个 key)`**：那个 key 在一次组合里是
     * 常量，`LaunchedEffect` 只在首次组合时跑一次，返回这一页时并不会重跑
     * （这一点很容易写错，而且症状和"完全没写"一模一样）。
     * 必须真正监听生命周期事件。
     */
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showDescription = prefs.configListShowDescription
                compactActions = prefs.configListCompactActions
                columns = prefs.configListColumns
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val rows = items.chunked(columns)

    var deleting by remember { mutableStateOf<KeyStrokesConfig?>(null) }
    var dissolving by remember { mutableStateOf<ConfigGroup?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    /** 正在导出哪个组合；非 null 时说明"选保存位置"已经发起过了 */
    /** 待选择导出方式的组合；非 null 时说明弹窗开着 */
    var choosingExportGroupFor by remember { mutableStateOf<ConfigGroup?>(null) }

    /*
     * FAB 展开状态。
     *
     * ⚠️ 用户否掉了"顶部放两个按钮"（太挤），选了 **FAB 展开**:
     * 点 `+` 向上冒出两个**带文字的**扩展 FAB（新建配置 / 新建组合），
     * 再点一次收起。带文字是为了不让两个入口被搞混。
     */
    var fabExpanded by remember { mutableStateOf(false) }

    /** 导入失败的原因，用于弹错误框 */
    var importError by remember { mutableStateOf<String?>(null) }

    /*
     * ============================================================
     * 一次性提示改用 **Toast**
     * ============================================================
     * 以前这些提示画在页面**最下面**一行小字（`notice` + `SectionHint`）——
     * 而配置一多，那一行就在屏幕之外。用户点了导出、什么都没看见，
     * 只能怀疑是不是没成功。
     *
     * Toast 浮在界面上方，与页面滚到哪无关，而且这个项目里
     * 编辑器/调试页早就这么做了。
     */
    /* `context` 在本函数开头已经取过（导入那段也要用），这里不重复声明 */
    val showToast: (String) -> Unit = remember(context) {
        { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    /** 待选择导出方式的配置；非 null 时说明弹窗开着 */
    var choosingExportFor by remember { mutableStateOf<KeyStrokesConfig?>(null) }

    val exportFlow = rememberExportFlow(onMessage = showToast)

    /**
     * 点「导出」：按已设的默认方式走，没设过（`ASK`）就弹选择窗口。
     *
     * ⚠️ 每次点击都**重新读一次偏好**，而不是用组合期的快照：
     * 用户可能刚去设置页改了默认方式再回来。
     */
    /*
     * 把一份配置包装成"导出目标"。
     *
     * ⚠️ 这只是给 `ExportFlow` 一个统一的入参形状 —— 真正的写入仍然是
     * 原来的 `ConfigPackageManager.export`，一行都没变。
     */
    /*
     * 导出/导入的**进度文案**（null = 没在忙）。
     *
     * ⚠️ 用户实测:导出带 100+MB 资源的配置要等十来秒才有反馈，
     * 中途没有任何提示。这里在**阶段边界**更新一句文案，
     * 弹一个不可关闭的进度框（写盘是阻塞的，中途关掉会留半份文件）。
     */
    var progressText by remember { mutableStateOf<String?>(null) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun reportProgress(text: String) {
        mainHandler.post { ExportProgress.update(text) }
    }
    fun clearProgress() {
        mainHandler.post { ExportProgress.clear() }
    }

    fun pendingExportOf(config: KeyStrokesConfig): PendingExport = PendingExport(
        displayName = config.name,
        fileName = config.name + ConfigPackageCodec.EXTENSION,
        write = { uri ->
            val ok = try {
            ConfigPackageManager.export(
                context = context,
                config = config,
                target = uri,
                requestedName = config.name + ConfigPackageCodec.EXTENSION,
                onState = { reportProgress(it) },
            )
            } finally {
                clearProgress()
            }
            ok
        },
    )

    /**
     * 导出**配置组合**。
     *
     * ⚠️ 走的是**和配置完全一样**的那条导出流程（默认方式 / 选择位置 / 分享），
     * 区别只是 `ExportFlow` 里"往 Uri 里写什么"是 `GroupPackageManager.export`。
     * 所以不会出现"组合只能用某一种方式导出"这种分叉。
     */
    fun exportGroup(group: ConfigGroup) {
        val members = group.memberIds.mapNotNull { id ->
            configs.firstOrNull { it.id == id }
        }
        when (val method = prefs.exportMethod) {
            ExportMethod.ASK -> choosingExportGroupFor = group
            else -> exportFlow.startGroup(group, members, method, false)
        }
    }

    fun startExport(config: KeyStrokesConfig) {
        when (val method = prefs.exportMethod) {
            ExportMethod.ASK -> choosingExportFor = config
            else -> exportFlow.start(pendingExportOf(config), method, false)
        }
    }

    /** 导入结果（成功），用于弹报告 */

    var importReport by remember { mutableStateOf<ConfigPackageManager.ImportResult?>(null) }

    /** 导入是磁盘操作，放协程里 */
    val scope = rememberCoroutineScope()

    /*
     * 导入：让用户挑一个配置包。
     *
     * MIME 传通配符而不是具体类型：sthkey 是自定义后缀，
     * 系统不认识它，用具体 MIME 会导致文件在选择器里灰掉选不中。
     * 选完之后我们自己校验 manifest，不是我们的包会明确报错。
     *
     * 注意这里不能把通配符原样写进注释 —— 它的字符序列里含有块注释的
     * 结束标记，会让注释提前闭合，后面的文字变成裸代码而报一堆语法错。
     */
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        scope.launch {
            /*
             * ⚠️ 先嗅探包类型:同一个入口要能吃 `.sthkey` 与 `.sthgroup`。
             * 判断依据是**包里的 manifest**，不是文件后缀（后缀会被系统/用户改名）。
             */
            val kind = withContext(Dispatchers.IO) {
                GroupPackageManager.detectKind(context, uri)
            }

            if (kind == GroupPackageManager.PackageKind.GROUP) {
                val groupResult = withContext(Dispatchers.IO) { GroupPackageManager.import(context, uri) }
                groupResult
                    .onSuccess { outcome ->
                        viewModel.reloadConfigs()
                        /*
                         * ⚠️ 组合是 GroupStore 建的，ViewModel 不知道 ——
                         * 必须让它重读一次，否则配置页看不到新组合。
                         */
                        viewModel.reloadGroups()
                        val failureNote = if (outcome.failures.isEmpty()) {
                            ""
                        } else {
                            "\n\n以下配置没能导入:\n" + outcome.failures.joinToString("\n") { "· $it" }
                        }
                        showToast(
                            "已导入组合「${outcome.group.name}」" +
                                "(${outcome.importedNames.size} 个配置)" + failureNote,
                        )
                    }
                    .onFailure { error ->
                        importError = error.message ?: error.javaClass.simpleName
                    }
                return@launch
            }

            reportProgress("正在识别配置包…")
            val result = try {
                withContext(Dispatchers.IO) {
                    ConfigPackageManager.import(context, uri) { reportProgress(it) }
                }
            } finally {
                clearProgress()
            }
            result
                .onSuccess { report ->
                    viewModel.reloadConfigs()
                    importReport = report
                }
                .onFailure { error ->
                    importError = when (val reason = (error as? ConfigPackageManager.ImportException)?.error) {
                        ConfigPackageManager.ImportError.NotAPackage ->
                            "这不是 sth key 的配置包（manifest 格式标识不匹配）"

                        ConfigPackageManager.ImportError.MissingManifest ->
                            "配置包缺少 manifest.json，文件可能不完整"

                        ConfigPackageManager.ImportError.MissingParams ->
                            "配置包缺少 params.json，文件可能不完整"

                        is ConfigPackageManager.ImportError.Broken -> reason.message
                        null -> error.message ?: "导入失败"
                    }
                }
        }
    }

    ScrollableScreen(
        title = "配置",
        subtitle = "点卡片编辑",
        modifier = modifier,
        actions = {
            /*
             * 导入入口做成带文字的按钮，而不是一个孤零零的图标。
             *
             * "下载/上传"这类图标本身没有公认语义，单独放一个用户得猜；
             * 配上「导入配置」字样就一目了然，也顺便和"导出"在视觉上配对。
             */
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Icon(
                    Icons.Default.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("导入配置")
            }
        },
        floatingActionButton = {
            /*
             * ⚠️ 展开后两个都是 `ExtendedFloatingActionButton`（带文字）:
             * 两个圆形 `+` 图标用户分不清哪个是哪个。
             */
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (fabExpanded) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabExpanded = false
                            showCreateGroupDialog = true
                        },
                        icon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        text = { Text("新建组合") },
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabExpanded = false
                            showCreateDialog = true
                        },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("新建配置") },
                    )
                }

                FloatingActionButton(onClick = { fabExpanded = !fabExpanded }) {
                    Icon(
                        imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (fabExpanded) "收起" else "新建",
                    )
                }
            }
        },
    ) {
        /*
         * ⚠️ 空状态:所有配置都被装进组合时，`ungrouped` 会是空的。
         * 不提示的话用户会以为"配置全丢了"。
         */
        if (items.isEmpty()) {
            item {
                SectionHint(
                    text = "还没有配置。点右下角的「+」新建一个。",
                )
            }
        }

        rows.forEachIndexed { rowIndex, rowItems ->
            /*
             * ⚠️ key 里要同时兼容"配置"和"组合"两种项 ——
             * 直接用 `firstOrNull()?.id` 不行（`ConfigListItem` 没有 id 字段）。
             */
            val firstKey = when (val first = rowItems.firstOrNull()) {
                is ConfigListItem.ConfigItem -> first.config.id
                is ConfigListItem.GroupItem -> "group_${first.group.id}"
                null -> "row_$rowIndex"
            }
            item(key = "row_${listRevision}_${columns}_$firstKey") {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    /*
                     * 卡片宽度 = (可用宽 − 间隙总和) / 列数。
                     *
                     * `columns - 1` 段间隙：n 张卡片之间有 n-1 个缝。
                     * 用 `coerceAtLeast(1)` 只是防除零（列数由 AppPrefs
                     * 夹在 1..6，正常不会为 0）。
                     */
                    val gap = 12.dp
                    val gaps = gap * (columns - 1).coerceAtLeast(0)
                    val cardWidth = (maxWidth - gaps) / columns.coerceAtLeast(1)

                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        rowItems.forEach { item ->
                            when (item) {
                                is ConfigListItem.ConfigItem -> ConfigCard(
                                    config = item.config,
                                    width = cardWidth,
                                    showDescription = showDescription,
                                    compactActions = compactActions,
                                    // 点卡片即编辑：这是这一页最常用的动作。
                                    // 悬浮窗开关在主页，这里不重复放一份。
                                    onClick = { onEditConfig(item.config.id) },
                                    onExport = { startExport(item.config) },
                                    onDuplicate = {
                                        val created = viewModel.duplicateConfig(item.config.id)
                                        showToast("已复制为「${created.name}」")
                                    },
                                    onDelete = { deleting = item.config },
                                )

                                /*
                                 * ⚠️ 组合卡片:**点整张卡进详情页**（用户要求
                                 * 「点击配置组合卡片会进入一个二级页面」）。
                                 * 菜单里只有「解散」，没有删除 —— 解散更安全，
                                 * 而且天然不用处理 `default` 的特殊情况。
                                 */
                                is ConfigListItem.GroupItem -> GroupCard(
                                    group = item.group,
                                    memberCount = item.group.memberIds.size,
                                    showDescription = showDescription,
                                    compactActions = compactActions,
                                    width = cardWidth,
                                    onClick = { onEditGroup(item.group.id) },
                                    onDissolve = { dissolving = item.group },
                                    onExport = { exportGroup(item.group) },
                                )
                            }
                        }

                        /*
                         * 末行不满时补空位，避免最后几张卡片被拉伸。
                         *
                         * ⚠️ 换成 `columns` 列之后这里不能再用"只有 1 张就补"：
                         * 一行 3 列但只剩 2 张时，那 2 张会因为
                         * `spacedBy` + 固定宽度而**左对齐留白**（本来就是这样），
                         * 所以补齐只是为了不让 `Row` 把它们拉宽 —— 而宽度是
                         * 显式给的，不会被拉伸。因此**不需要补位**。
                         */
                        repeat((columns - rowItems.size).coerceAtLeast(0)) {
                            // 占位：保证这一行的卡片宽度与其它行一致（不参与布局宽度计算）
                            Spacer(modifier = Modifier.width(cardWidth))
                        }
                    }
                }
            }
        }

        item {
            SectionHint(
                text = "「Default」为内置配置，不可删除或改名。" +
                    "复制任意配置后可以在编辑页里随意调整。",
            )
        }

        item {
            SectionHint(
                text = "到主页打开配置开关即可显示悬浮窗，可同时多开。",
            )
        }
    }

    /*
     * ============================================================
     * 新建配置
     * ============================================================
     */

    if (showCreateDialog) {
        CreateConfigDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, description, styleId ->
                val created = viewModel.createConfig(name, description, styleId)
                showCreateDialog = false
                showToast("已新建「${created.name}」（${created.style.label}）")
            },
        )
    }

    /*
     * ============================================================
     * 新建配置组合
     * ============================================================
     * ⚠️ 与新建配置同一个"形状"（名称 + 描述 + 多选），只是把"样式"换成"配置"。
     */
    if (showCreateGroupDialog) {
        CreateGroupDialog(
            allConfigs = configs,
            ownerOf = { viewModel.groupOf(it) },
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name, description, memberIds ->
                viewModel.createGroup(name, description, memberIds)
                showCreateGroupDialog = false
                showToast(
                    if (memberIds.isEmpty()) {
                        "已新建组合「$name」（还没有配置）"
                    } else {
                        "已新建组合「$name」，加入 ${memberIds.size} 个配置"
                    },
                )
            },
        )
    }

    /* ---------------- 解散组合 ---------------- */
    dissolving?.let { target ->
        DissolveGroupDialog(
            group = target,
            onDismiss = { dissolving = null },
            onConfirm = {
                viewModel.dissolveGroup(target.id)
                dissolving = null
                showToast("已解散「${target.name}」，配置已回到列表")
            },
        )
    }

    /*
     * ============================================================
     * 导入结果
     *
     * 这两个弹窗必须真的渲染出来 —— 之前只给 importReport / importError
     * 赋值却没有对应的 UI，导致"导入成功"和"导入失败"都毫无反应，
     * 看起来像按钮坏了。
     * ============================================================
     */

    importReport?.let { report ->
    /*
     * 进度对话框:导出/导入期间显示**阶段文案**。
     *
     * ⚠️ 不可关闭 —— 写盘是阻塞的，中途关掉会留半份文件;
     * 出错时上层会把 [progressText] 清空，所以不会卡死。
     */
    progressText?.let { text ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { },
            title = { androidx.compose.material3.Text("请稍候") },
            text = {
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = androidx.compose.ui.Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                    androidx.compose.foundation.layout.Spacer(
                        modifier = androidx.compose.ui.Modifier.width(12.dp),
                    )
                    androidx.compose.material3.Text(text)
                }
            },
            confirmButton = { },
        )
    }

        ImportReportDialog(report = report, onDismiss = { importReport = null })
    }

    /*
     * ============================================================
     * 导出方式选择
     * ============================================================
     * 只在"没有默认导出方式"时出现（或用户主动来改时）。
     * 勾了「设为默认」之后下次点导出直接按那个方式走，不再弹这个窗口。
     */
    choosingExportFor?.let { target ->
        ExportMethodDialog(
            configName = target.name,
            onPick = { method, remember ->
                choosingExportFor = null
                exportFlow.start(pendingExportOf(target), method, remember)
            },
            onDismiss = { choosingExportFor = null },
        )
    }

    /* ⚠️ 组合的导出方式选择：同一个窗口，只是换成组合的名字 */
    choosingExportGroupFor?.let { target ->
        val members = target.memberIds.mapNotNull { id ->
            configs.firstOrNull { it.id == id }
        }
        ExportMethodDialog(
            configName = target.name,
            onPick = { method, remember ->
                choosingExportGroupFor = null
                exportFlow.startGroup(target, members, method, remember)
            },
            onDismiss = { choosingExportGroupFor = null },
        )
    }

    importError?.let { message ->
        AlertDialog(
            onDismissRequest = { importError = null },
            title = { Text("导入失败") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { importError = null }) { Text("知道了") }
            },
        )
    }

    /*
     * ============================================================
     * 删除
     * ============================================================
     */

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除配置？") },
            text = {
                Text(
                    if (target.builtIn) {
                        "「${target.name}」是内置配置，不能删除。"
                    } else {
                        "将删除「${target.name}」，此操作不可撤销。"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ok = viewModel.deleteConfig(target.id)
                        showToast(if (ok) "已删除「${target.name}」" else "内置配置无法删除")
                        deleting = null
                    },
                    enabled = !target.builtIn,
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}

/**
 * 单个配置卡片。
 *
 * 卡片本身 = "编辑这一份"；导出 / 复制 / 删除是卡片内部的小按钮，
 * 点它们不会触发编辑（按钮自带点击处理，不会冒泡到卡片的 clickable）。
 */
@Composable
internal fun ConfigCard(
    config: KeyStrokesConfig,
    width: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    /** 是否显示描述文字（设置页可关，关掉后卡片更紧凑） */
    showDescription: Boolean = true,
    /** 是否把导出/复制/删除收进「更多」菜单 */
    compactActions: Boolean = false,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    /**
     * 是否渲染右下角的操作区（导出 / 复制 / 删除）。
     *
     * ⚠️ 组合详情页要传 `false`:那一页管的是"分组关系"，
     * 删配置属于配置页的事。给了空实现的话菜单里会出现一堆点了没反应的项，
     * 比"没有这些按钮"更糟。
     */
    actionsEnabled: Boolean = true,
) {
    Card(
        modifier = modifier
            .width(width)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            /*
             * ⚠️ 必须是 `surface`（白）而不是 `surfaceContainer`:
             * 后者现在**就是页面底色**，卡片会和背景同色而「消失」
             * （用户报的「配置卡片的背景没了，全糊背景上了」）。
             */
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            /*
             * 名称：独占一整行。
             *
             * ⚠️ 紧凑模式下**不能**把「更多」按钮放进这一行 ——
             * 卡片可能只有 1/6 屏宽，一个 36dp 的按钮就能把标题挤没
             * （用户实测：配置名字直接消失）。按钮改到右下角，见下。
             */
            Text(
                text = config.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            /*
             * ============================================================
             * 描述：**永远占一行**，卡片高度才统一（2026-12-12）
             * ============================================================
             * 遗留很久的 bug：描述短的配置卡片比描述长的矮一截。
             *
             * 原因有两个，**都修了**：
             * 1. `maxLines = 2` —— 长描述占两行、短描述一行，
             *    所以改成 **`maxLines = 1`**（超出用省略号）；
             * 2. 原来 `if (isNotBlank())` 包着整块，**空描述时连 `Spacer` 都不画** ——
             *    现在 `Spacer` 和 `Text` 都在外面，空描述时显示占位串，
             *    保证每个卡片**必然**占同样多的高度。
             *
             * ⚠️⚠️ 删掉了 `config.style.description` 回退（用户要求）。
             * 以前配置没写描述时，卡片会显示**样式自带的说明**
             * （"按键显示：可自定义键位、颜色…"）。那是两层错：
             * - 它是**样式**的说明，不是**用户配置**的描述；
             * - 用户会以为"我写过这句话"。
             * 而且这类"这个功能是干嘛的"文案本身就是废话（skill 规则 1）。
             *
             * 所以空描述就显示 **`暂无描述`** —— 简短说明"这里本该有描述，但没填"。
             * 换成真占位串而不是画空格，见用户要求："空描述时画一个空格会看起来很突兀"。
             *
             * ⚠️ 关闭描述（设置页的 `showDescription`）时**整块不渲染**：
             * 那个开关的目的就是让卡片变矮；所有卡片一起矮，仍然统一。
             */
            if (showDescription) {
                Spacer(modifier = Modifier.height(2.dp))

                val description = config.description
                val isBlank = description.isBlank()
                Text(
                    text = if (isBlank) DESCRIPTION_PLACEHOLDER else description,
                    style = MaterialTheme.typography.bodyMedium,
                    /* ⚠️ 占位串用更淡的颜色，和"用户真写了描述"区分开 */
                    color = if (isBlank) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    /* ⚠️ 1 行：长描述占两行就会让卡片变高 */
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = config.style.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            /*
             * ============================================================
             * 操作区 —— 两种排布，都在卡片的**右下角**
             * ============================================================
             * - **平铺**（默认）：三个独立图标。编辑已经等于"点整张卡片"，
             *   所以不再重复放一个编辑按钮。
             * - **紧凑**：收进一个「更多」菜单，**右对齐**放在同一位置。
             *
             * ⚠️ 紧凑模式下的按钮**不能挤进标题那一行**：
             * 卡片可能只有 1/6 屏宽，一个 36dp 的按钮足以把标题挤没 ——
             * 用户实测的现象是"配置名字直接消失"。
             * 放到右下角之后标题独占一行，多窄都不会被挤掉。
             *
             * ⚠️ 平铺时的宽度是另一个麻烦：卡片可能只有 1/6 屏宽，
             * 扣掉内边距后在窄屏上只剩几十 dp。所以**按权重均分**而不是
             * 固定宽度：无论多窄都刚好排满、不会溢出，图标始终居中。
             * 触摸高度保持 36dp 不缩，手感不受影响。
             *
             * ⚠️ 两种模式**占同样的高度**（都靠 `CompactIconButton` 的
             * 36dp 固定高度）：否则切换排版会让整行卡片高度跳动，
             * 看着像列表在闪。
             *
             * 这里不画缩略预览：卡片太窄，按键文字会挤错位 ——
             * 预览只在编辑页里看（那里的尺寸足够）。
             */
            if (!actionsEnabled) {
                /* ⚠️ 组合详情页不要操作区，见参数说明 */
            } else if (compactActions) {
                /*
                 * 紧凑模式：占满整行、内容靠右 —— 于是按钮落在**右下角**，
                 * 与平铺模式那把图标的右端对齐。
                 */
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    ConfigActionsMenu(
                        builtIn = config.builtIn,
                        onExport = onExport,
                        onDuplicate = onDuplicate,
                        onDelete = onDelete,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompactIconButton(
                        icon = Icons.Default.SaveAlt,
                        description = "导出",
                        onClick = onExport,
                        modifier = Modifier.weight(1f),
                    )
                    CompactIconButton(
                        icon = Icons.Default.ContentCopy,
                        description = "复制",
                        onClick = onDuplicate,
                        modifier = Modifier.weight(1f),
                    )
                    CompactIconButton(
                        icon = Icons.Default.Delete,
                        description = "删除",
                        onClick = onDelete,
                        enabled = !config.builtIn,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 配置卡片**右下角**的「更多」菜单（竖排三点）。
 *
 * ============================================================
 * 为什么用 `DropdownMenu` 而不是自己画一个
 * ============================================================
 * 它是 Material 的标准做法：位置自动贴着锚点、点外面自动关、
 * 有系统一致的进入动画与阴影。自己画的话这三点都得手动处理，
 * 而"看起来像原生但行为不一致"比"朴素一点"更糟。
 *
 * ⚠️ 菜单项**带图标 + 文字**，而不是纯文字：纯文字的菜单
 * 在多语言/长词下会变得很高，而图标能让用户扫一眼就找到目标。
 *
 * ⚠️ 内置配置（Default）的「删除」要禁用而不是隐藏：
 * 隐藏会让用户以为"这个菜单里没有删除"，禁用则明确告诉他
 * "有，但这一项不能删"（卡片平铺模式下也是同样的规矩）。
 */
@Composable
private fun ConfigActionsMenu(
    builtIn: Boolean,
    onExport: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        CompactIconButton(
            icon = Icons.Default.MoreVert,
            description = "更多操作",
            onClick = { expanded = true },
            /*
             * ⚠️ 必须**给定宽度并关掉 `fillWidth`** ——
             * 这个按钮是单独一个放在右下角的，撑满整行的话
             * 看起来是一条可点的长条，而不是一个"更多"按钮。
             *
             * 48dp 是 Material 的最小触摸目标尺寸，够大也够收敛。
             */
            modifier = Modifier.width(48.dp),
            fillWidth = false,
        )

        /*
         * ⚠️ SukiSU 风格的 M3 Expressive 菜单（2026-12-19）。
         */
        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            AppMenuItem(
                text = "导出",
                index = 0,
                count = 3,
                leadingIcon = { Icon(Icons.Default.SaveAlt, contentDescription = null) },
                onClick = {
                    expanded = false
                    onExport()
                },
            )
            AppMenuItem(
                text = "复制",
                index = 1,
                count = 3,
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDuplicate()
                },
            )
            AppMenuItem(
                text = "删除",
                index = 2,
                count = 3,
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                enabled = !builtIn,
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

/**
 * 紧凑图标按钮。
 *
 * 宽度交给调用方（通常传 `weight(1f)`），这里只管高度与点击区：
 * 高度固定 36dp，既满足"可点击区域不小于 36dp"的可用性要求，
 * 又不会像默认 IconButton 的 48dp 那样把半屏卡片撑爆。
 *
 * ⚠️ 默认**占满可用宽度**（`fillMaxWidth`）——平铺模式下由 `weight`
 * 决定实际宽度，所以这个默认值不影响它。
 * 但"只放一个按钮"的场景（右下角的「更多」）要显式传窄宽度，
 * 否则它会撑满整行、看着像一个长条热区而不是一个按钮。
 */
@Composable
internal fun CompactIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.outline
            },
        )
    }
}

/**
 * 新建配置对话框。
 *
 * 与旧项目一致：先把名称、描述、**样式**选好再创建。
 * 不做"直接复制当前配置" —— 新建是从零开始，复制是继承来源，两件事分开。
 *
 * 样式以卡片形式横排展示：每个样式给图标 + 名称 + 一句话说明。
 * 未实现的样式（LIVE 2D）置灰不可选，但**仍然显示**，
 * 这样用户知道后面会有什么，而不是觉得功能缺失。
 */
@Composable
internal fun CreateConfigDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, styleId: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var styleId by remember { mutableStateOf(OverlayStyleRegistry.defaultStyleId) }

    val styles = remember { OverlayStyleRegistry.all() }
    /*
     * ⚠️ 名称**不再是必要条件**（用户要求）:留空时由 `ConfigStore.create`
     * 兜底成「新建配置」并自动去重，所以这里只校验"样式可用"。
     * 名称框也**不再爆红** —— 那个提示很突兀。
     */
    val valid = OverlayStyleRegistry.find(styleId)?.enabled == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建配置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("名称") },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("描述（可选）") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "样式",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                /*
                 * ============================================================
                 * ⚠️ 样式按**分类**分组，而且整块可滚动
                 * ============================================================
                 * 第一版是把 5 个样式塞进**一个 `Row` + `weight(1f)`** ——
                 * 于是每个只有屏幕的五分之一宽，"手柄"、"标准" 这些
                 * 两三个字的标签全被挤成竖排或者省略号。
                 *
                 * 现在:
                 *
                 * - 按 `style.category` 分组（键盘 / 手柄 / 通用），每组一个
                 *   小标题 —— 分组是**样式自己的属性**，UI 不写 `when`；
                 * - 每组内**两列网格**（一行放得下两个，不至于挤）；
                 * - 外层 `verticalScroll` + 高度上限 —— 以后样式更多时
                 *   不会把"创建"按钮顶出屏幕（那个坑在快捷方式弹窗里踩过）。
                 */
                val stylesByCategory = remember(styles) {
                    styles.groupBy { it.category }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = STYLE_LIST_MAX_HEIGHT)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    /* 按枚举顺序显示，而不是 Map 的迭代顺序（那是不保证的） */
                    StyleCategory.entries.forEach { category ->
                        val items = stylesByCategory[category].orEmpty()
                        if (items.isEmpty()) return@forEach

                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )

                        /* 两列一行；奇数个时最后一行左边一个，右边留空 */
                        items.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { style ->
                                    StyleOption(
                                        style = style,
                                        selected = styleId == style.id,
                                        modifier = Modifier.weight(1f),
                                        onSelect = { if (style.enabled) styleId = style.id },
                                    )
                                }
                                /*
                                 * 奇数个时补一个空位，否则最后那个会**撑满整行**
                                 * （`weight(1f)` 只有一个时它就是全部宽度）——
                                 * 卡片尺寸与上面那行不一致，看起来像坏了。
                                 */
                                if (row.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "不同样式互不通用，创建后不能切换。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), description.trim(), styleId) },
                enabled = valid,
            ) {
                Text("创建")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 新建对话框里样式列表的高度上限。
 *
 * ⚠️ 与"外层整块可滚动"配套：样式多起来（以后还会加预设）时，
 * 不加限高会把「创建」按钮顶出屏幕 —— 那个坑在快捷方式弹窗里踩过一次。
 */
private val STYLE_LIST_MAX_HEIGHT = 260.dp

/** 新建对话框里的样式选项卡片 */
@Composable
private fun StyleOption(
    style: OverlayStyleDescriptor,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        !style.enabled -> MaterialTheme.colorScheme.surfaceContainerLow
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    Card(
        modifier = modifier.then(
            if (style.enabled) Modifier.clickable(onClick = onSelect) else Modifier,
        ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = style.icon(),
                contentDescription = null,
                tint = if (style.enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.outline
                },
                modifier = Modifier.size(24.dp),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = style.label,
                style = MaterialTheme.typography.titleMedium,
                color = if (style.enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline
                },
                maxLines = 1,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = if (style.enabled) "可用" else "敬请期待",
                style = MaterialTheme.typography.labelSmall,
                color = if (style.enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
            )
        }
    }
}

/** 样式 → 图标：样式层只给标识，映射放在 UI 层 */
private fun OverlayStyleDescriptor.icon(): ImageVector = when (iconKey) {
    OverlayStyleRegistry.ICON_KEYBOARD -> Icons.Default.Keyboard
    OverlayStyleRegistry.ICON_LIVE2D -> Icons.Default.Person
    OverlayStyleRegistry.ICON_CUSTOM -> Icons.Default.DashboardCustomize
    /*
     * 手柄样式。
     *
     * ⚠️ 两个手柄样式**共用同一个图标**（`ICON_GAMEPAD`）——
     * 它们只是布局不同，用两个不同图标反而会让用户以为
     * "这是两种不同的东西"。分组标题（"手柄"）已经说明了归属。
     */
    OverlayStyleRegistry.ICON_GAMEPAD -> Icons.Default.SportsEsports
    /*
     * 触屏样式。
     *
     * ⚠️ 用「触摸」概念的图标，**不与手柄共用** ——
     * 见 `ICON_TOUCH` 的说明（两者运行原理不同，共图标会误导）。
     */
    OverlayStyleRegistry.ICON_TOUCH -> Icons.Default.TouchApp
    else -> Icons.Default.Tune
}

/**
 * 导入结果报告。
 *
 * ============================================================
 * 为什么要有这个弹窗
 * ============================================================
 * 配置结构会随版本演进，导入一份"来自其它版本"的配置时，
 * 双方字段不可能完全对齐。如果不说明，用户只会看到
 * "有些设置没生效/有些设置丢了"却不知道为什么。
 *
 * 因此这里**双向都报**：
 * - **未识别字段**：配置里有、本版本没有 —— 通常是新版功能，已跳过；
 * - **缺失字段**：本版本有、配置里没写 —— 已使用默认值。
 *
 * 只报"缺失"会漏掉一半信息（导入新版配置到旧版时，用户看不到设置被丢了）。
 * 默认折叠，避免一次刷出几十行；需要细节时再展开。
 */
