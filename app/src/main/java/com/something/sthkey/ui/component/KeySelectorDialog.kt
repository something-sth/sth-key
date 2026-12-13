package com.something.sthkey.ui.component

import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import android.view.KeyEvent as AndroidKeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.something.sthkey.capture.gamepad.GamepadBit
import com.something.sthkey.capture.gamepad.GamepadButtonResolver
import com.something.sthkey.domain.custom.StickDirectionCodes
import com.something.sthkey.domain.custom.StickSide
import com.something.sthkey.domain.custom.TouchDirection
import com.something.sthkey.domain.keys.KeyCodes
import kotlin.math.hypot
import kotlinx.coroutines.launch

/**
 * **统一的按键选择对话框**（采集 + 手动选择二合一）。
 *
 * ============================================================
 * 为什么重写成这一个（2026-11-29）
 * ============================================================
 * 以前有 4 个选择器（采集对话框 / 大类选择 / 按键列表 / 组合选择 /
 * 九宫格摇杆方向），有的地方接旧的、有的地方接新的，交互也不一样。
 * 用户的原话：
 *
 * > 旧的手动选择对话框删干净，别残留，也要让新的手动选择对话框接到每个地方
 *
 * 现在只有这一个：
 *
 * ```
 * ┌──────────────────────────────┐
 * │ 标题                          │
 * │ [采集区：点一下再按键/扳机/推杆] │
 * │ [全部] [键盘] [手柄] [摇杆]     │ ← 切分页会重置列表（搜索+滚动）
 * │ 搜索框                        │
 * │ 列表（多选，勾选）              │
 * │ 已选：A、B                     │
 * │        取消  存为单键  存为组合键 │
 * └──────────────────────────────┘
 * ```
 *
 * 关键交互约定：
 * - **存为单键**：始终可点；选中的每个键都作为**独立的单键**（"任意一个按下"）。
 * - **存为组合键**：只有 `allowCombos = true` **且选中 ≥2 个键**时才亮；
 *   把选中的键**作为一个组合**（"必须同时按下"）。
 * - **摇杆分区**：左右摇杆各 8 个方向（共 16 项），列表形式，不再用九宫格。
 * - 切分页时**清空搜索并回到列表顶部** —— 否则"切了跟没切一样"（用户反馈）。
 */
@Composable
fun KeySelectorDialog(
    title: String,
    initialCodes: List<Int> = emptyList(),
    /** 说明文字；空则不显示 */
    hint: String = "",
    /** 是否提供"存为组合键"（不支持组合的调用方传 false，按钮会隐藏） */
    allowCombos: Boolean = false,
    /** 是否提供「摇杆」分区（推方向绑伪码） */
    allowStickDirections: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (codes: List<Int>, asCombo: Boolean) -> Unit,
) {
    /** 选中的键码（保持选择顺序，方便用户核对）。**手动与采集共用** */
    var selected by remember { mutableStateOf(initialCodes.toList()) }
    /** 列表分类（全部/键盘/手柄/摇杆） */
    var tab by remember { mutableStateOf(SelectorTab.ALL) }
    /** 绑定方式（手动 / 采集），见 [BindingMode] */
    var mode by remember { mutableStateOf(BindingMode.MANUAL) }
    var query by remember { mutableStateOf("") }

    /**
     * 采集区最近听到的键（`null` = 还没听到任何东西）。
     *
     * ⚠️ 只存**一个**键：采集区是"刚才按了什么"的临时反馈，
     * 累计结果看底部「已选 N 个」。
     * ⚠️ 切 tab / 切分类 / 点采集区都会重置它。
     */
    var lastCaptured by remember { mutableStateOf<Int?>(null) }

    fun toggle(code: Int) {
        selected = if (code in selected) selected - code else selected + code
    }

    fun add(code: Int) {
        if (code !in selected) selected = selected + code
        /* 采集到的键同时成为采集区的临时显示 */
        lastCaptured = code
    }

    val listState = rememberLazyListState()

    /* 切分页：清搜索 + 列表回到顶部（用户反馈"切换跟没切换一样"） */
    LaunchedEffect(tab) {
        query = ""
        runCatching { listState.scrollToItem(0) }
    }

    val entries = remember(tab, query, allowStickDirections) {
        buildSelectorEntries(tab, query, allowStickDirections)
    }

    /*
     * ============================================================
     * ⚠️⚠️ 采集**不再依赖焦点**（2026-12-12，参考 Axon Input）
     * ============================================================
     * 原做法是让采集区拿焦点、用 `onPreviewKeyEvent` 收按键。这条路的坑：
     *
     * | 场景 | 结果 |
     * |---|---|
     * | 对话框刚弹出，焦点树没稳定 | 收不到 |
     * | 用户点过搜索框 | 焦点跑了，收不回来 |
     * | 用户点一下空白处 | 同上 |
     *
     * 表现就是用户报的"**采集没反应**"。
     *
     * 现在改用 [KeyCaptureEffect]：它替换 `Window.Callback`，
     * 在**按键进入视图层的第一站**拦截，与焦点完全无关。
     * Axon Input 用的也是这一层（`MainActivity.dispatchKeyEvent`）。
     */

    /* ---------- 采集：手柄轴（扳机 / 摇杆方向） ---------- */
    val stickArmed = remember { mutableStateOf(true) }

    fun handleGamepadMotion(event: MotionEvent) {
        if ((event.source and (InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_GAMEPAD)) == 0) return
        val device = event.device ?: return

        val hasTriggerAxes = device.getMotionRange(MotionEvent.AXIS_LTRIGGER) != null
        val lt = if (hasTriggerAxes) {
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER)
        } else {
            event.getAxisValue(MotionEvent.AXIS_Z)
        }
        val rt = if (hasTriggerAxes) {
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
        } else {
            event.getAxisValue(MotionEvent.AXIS_RZ)
        }
        if (lt > AXIS_ENTER) add(KeyCodes.PSEUDO_KEY_TRIGGER_LEFT)
        if (rt > AXIS_ENTER) add(KeyCodes.PSEUDO_KEY_TRIGGER_RIGHT)

        if (!allowStickDirections) return

        val lx = event.getAxisValue(MotionEvent.AXIS_X)
        val ly = event.getAxisValue(MotionEvent.AXIS_Y)
        val rx = event.getAxisValue(MotionEvent.AXIS_RX)
        val ry = event.getAxisValue(MotionEvent.AXIS_RY)
        val leftMagnitude = hypot(lx, ly)
        val rightMagnitude = hypot(rx, ry)
        if (leftMagnitude < AXIS_RELEASE && rightMagnitude < AXIS_RELEASE) {
            stickArmed.value = true
            return
        }
        if (!stickArmed.value) return
        val useLeft = leftMagnitude >= rightMagnitude
        val magnitude = if (useLeft) leftMagnitude else rightMagnitude
        if (magnitude < AXIS_ENTER) return
        val side = if (useLeft) StickSide.LEFT else StickSide.RIGHT
        val x = if (useLeft) lx else rx
        val y = if (useLeft) ly else ry
        val direction = TouchDirection.resolve(x, y) ?: return
        add(StickDirectionCodes.codeOf(side, direction))
        stickArmed.value = false
    }

    /**
     * 采集区收到一个按键事件时调用。
     *
     * ⚠️⚠️ **过滤掉不该绑的系统键**（2026-12-12）。
     *
     * 之前是"任何 KeyDown 都 `add()`"，后果：
     * - 音量键、Home、最近任务键被绑上（它们在游戏里是系统行为）
     * - 用户误触就绑定了一个莫名其妙的键
     *
     * 现在只接受**真的能当游戏输入**的键。
     * ⚠️ 手柄键（GAMEPAD/JOYSTICK 来源）**全部接受** —— 它们没有"系统键"的概念。
     */
    fun handleKeyDown(event: AndroidKeyEvent) {
        /* ⚠️ 诊断日志：确认事件真的到了（采集无反应时第一眼看这里） */
        com.something.sthkey.core.log.AppLog.d(
            "KeyCapture",
            "按键到达：keyCode=${event.keyCode} action=${event.action} " +
                "repeat=${event.repeatCount} source=${event.source}",
        )
        if (event.action != AndroidKeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        val source = event.source
        val gamepadSource =
            (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

        if (!gamepadSource) {
            /*
             * ============================================================
             * 键盘来源：只挡**真正的系统键**
             * ============================================================
             * ⚠️⚠️ **ESC / Back 必须能绑**（2026-12-12，用户明确要求）。
             *
             * 我最初把它们也挡了，理由是"它们在这里是关闭对话框的语义"。
             * 用户否掉了这个判断：
             *
             * > 我的软件本身就是 Android 上运行的，用户肯定有手，有键盘大概也有鼠标，
             * > 我觉得不会被困住，esc 也是需要绑定的，我群里都有人编辑出全键盘配置了。
             *
             * 对 —— **ESC/Back 在 Minecraft 等游戏里是真实按键**
             * （打开菜单/返回），"全键盘配置"就是要把它们也绑上。
             * 关对话框点「取消」就行，用户有手有鼠标，不会被困住。
             *
             * ⚠️ 留下的是那些**按下会离开 App / 操作系统级行为**的键 ——
             * 它们绑上也触发不了（事件到不了悬浮窗），绑了只会让人困惑。
             */
            val systemKeys = setOf(
                AndroidKeyEvent.KEYCODE_VOLUME_UP,
                AndroidKeyEvent.KEYCODE_VOLUME_DOWN,
                AndroidKeyEvent.KEYCODE_VOLUME_MUTE,
                AndroidKeyEvent.KEYCODE_HOME,
                AndroidKeyEvent.KEYCODE_APP_SWITCH,
                AndroidKeyEvent.KEYCODE_POWER,
                AndroidKeyEvent.KEYCODE_CAMERA,
            )
            if (event.keyCode in systemKeys) return
        }

        val code = if (gamepadSource) {
            val bit = GamepadButtonResolver.resolveAndroidEvent(
                event.keyCode,
                event.scanCode,
            )
            if (bit != 0) GamepadBit.toAppCode(bit) else null
        } else {
            AndroidKeyCodes.toAppCode(event.keyCode, source)
        }
        if (code != null) add(code)
    }

    val localView = LocalView.current
    DisposableEffect(localView, mode) {
        val root = localView.rootView
        root.setOnGenericMotionListener { _, event ->
            /* ⚠️ 手柄轴只在采集模式生效 —— 手动模式下推摇杆不该绑键 */
            if (mode == BindingMode.CAPTURE) handleGamepadMotion(event)
            false
        }
        onDispose { root.setOnGenericMotionListener(null) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (hint.isNotBlank()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                /*
                 * ---------- 绑定方式（手动 / 采集） ----------
                 *
                 * ⚠️ 这是解决"采集区无效"与"语义重复"的关键：
                 * 两种意图**显式分开**，不用靠焦点去猜。
                 * 切到「手动」就不渲染采集区 —— 搜索框自然能正常输入。
                 */
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BindingMode.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = mode == item,
                            onClick = {
                                mode = item
                                /* 切模式时重置采集区的临时显示 */
                                lastCaptured = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = BindingMode.entries.size,
                            ),
                            label = { Text(item.label) },
                        )
                    }
                }

                /* ---------- 采集区（仅采集模式） ---------- */
                if (mode == BindingMode.CAPTURE) {
                    /*
                     * ⚠️⚠️ **按键走 Activity 级拦截，不走 Compose 的 onPreviewKeyEvent**
                     * （2026-12-12，参考 Axon Input 的 `MainActivity.dispatchKeyEvent`）。
                     *
                     * 原因：`onPreviewKeyEvent` 只在**持焦点**时收到事件，
                     * 而焦点在对话框里很容易丢（点搜索框、点空白处、刚弹出时没稳定），
                     * 表现就是"采集没反应"。
                     *
                     * `KeyCaptureEffect` 换掉 `Window.Callback`，
                     * 那是按键进入视图层的第一站，**与焦点无关**。
                     */
                    KeyCaptureEffect(
                        enabled = true,
                        onKeyEvent = { event ->
                            handleKeyDown(event)
                            /* 采集期间吞掉所有按键：ESC/Back 也不会把对话框关掉 */
                            true
                        },
                    )

                    Spacer(Modifier.height(10.dp))
                    CaptureArea(
                        lastCaptured = lastCaptured,
                        onReset = { lastCaptured = null },
                        onMouseButton = { code -> add(code) },
                    )
                }

                /*
                 * ============================================================
                 * 手动选择区：**只在「手动绑定」模式下显示**（2026-12-12）
                 * ============================================================
                 * 既然有了模式分段按钮，两个模式的界面就必须**真的不同**。
                 * 之前采集模式下分类 tab / 搜索框 / 列表还在，
                 * 等于"两套 UI 叠在一起"（用户："都有分段按钮了，
                 * 切换到采集模式怎么手动选择的区域还在呢"）。
                 *
                 * ⚠️ 采集模式下这些控件**完全不渲染** —— 不只是隐藏，
                 * 连组合都不做：那样焦点树里就不会有搜索框，
                 * 采集区才能稳定拿到焦点（这是"采集区失效"的另一半原因）。
                 */
                if (mode == BindingMode.MANUAL) {
                    /* ---------- 分页 ---------- */
                    SelectorTabRow(
                        tabs = SelectorTab.entries.filter { it != SelectorTab.STICK || allowStickDirections },
                        selected = tab,
                        onSelect = { tab = it },
                    )

                    Spacer(Modifier.height(8.dp))

                    /* ---------- 搜索 ---------- */
                    KeySearchField(
                        query = query,
                        onQueryChange = { query = it },
                    )

                    Spacer(Modifier.height(6.dp))

                    /* 当前分区与条目数：切页后用户能一眼看出"确实换了" */
                    Text(
                        text = "${tab.label} · ${entries.size} 项",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    /* ---------- 列表（切分页会重置滚动位置） ---------- */
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                    ) {
                        items(entries) { entry ->
                            val checked = entry.code in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggle(entry.code) }
                                    .padding(horizontal = 4.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "code=${entry.code}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(8.dp))
                                if (checked) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "已选",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (entries.isEmpty()) {
                            item {
                                Text(
                                    text = if (query.isBlank()) "这个分区没有可选的键" else "没有匹配「$query」的键",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (selected.isEmpty()) {
                            "未选择任何键"
                        } else {
                            "已选 ${selected.size} 个：" +
                                selected.joinToString("、") { KeyCodes.displayName(it) }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = { selected = emptyList() }) {
                            Text("清空")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onConfirm(selected, false) }) {
                    Text("存为单键")
                }
                if (allowCombos) {
                    TextButton(
                        onClick = { onConfirm(selected, true) },
                        enabled = selected.size >= 2,
                    ) {
                        Text("存为组合键")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/* ============================================================
 * 分页与列表数据
 * ============================================================ */

internal enum class SelectorTab(val label: String) {
    ALL("全部"),
    KEYBOARD("键盘"),
    GAMEPAD("手柄"),
    STICK("摇杆"),
}

/**
 * 绑定方式（对话框顶部的分段按钮）。
 *
 * ⚠️ 存在的意义：把"要采集"和"要打字搜索"这两种**互斥的意图**显式分开。
 * 靠焦点自动判断不可靠 —— 用户点一下空白处焦点就丢了。
 */
internal enum class BindingMode(val label: String) {
    MANUAL("手动绑定"),
    CAPTURE("采集绑定"),
}

@Composable
private fun CaptureArea(
    /** 刚采集到的键；`null` = 还没采到 */
    lastCaptured: Int?,
    onReset: () -> Unit,
    onMouseButton: (Int) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            /*
             * ⚠️ 采集模式下手动区（分类/搜索/列表）整个不渲染，
             * 这块区域就是对话框主体 —— 所以给得比原来高（72 → 140dp），
             * 否则下方一大片空白，看着像没加载出来。
             */
            .height(140.dp)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                RoundedCornerShape(14.dp),
            )
            /* ⚠️ 点一下重置显示（不需要聚焦，采集靠 Activity 拦截） */
            .clickable(onClick = onReset),
        contentAlignment = Alignment.Center,
    ) {
        MouseButtonCatcher(
            modifier = Modifier.matchParentSize(),
            onButton = onMouseButton,
        )

        /*
         * ⚠️⚠️ 这里显示的是**刚监听到的那一个键**，不是已选列表（2026-12-12）。
         *
         * 原来这里显示 `selected` 的全部内容 —— 和底部「已选 N 个」**完全重复**，
         * 用户看到两处一样的东西只会困惑。
         *
         * 现在语义分离：
         * | 位置 | 内容 | 什么性质 |
         * |---|---|---|
         * | 采集区 | 刚听到的那一个键 | **输入反馈**（临时） |
         * | 底部 已选 N 个 | 累计结果 | **最终状态**（持久） |
         */
        Text(
            text = lastCaptured?.let { KeyCodes.displayName(it) } ?: "监听中…",
            style = if (lastCaptured == null) {
                MaterialTheme.typography.bodySmall
            } else {
                MaterialTheme.typography.titleMedium
            },
            fontWeight = if (lastCaptured == null) FontWeight.Normal else FontWeight.SemiBold,
            color = if (lastCaptured == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun SelectorTabRow(
    tabs: List<SelectorTab>,
    selected: SelectorTab,
    onSelect: (SelectorTab) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tabs.forEach { tab ->
            val active = tab == selected
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .background(
                        if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** 一行可选键 */
internal data class SelectorEntry(val code: Int, val label: String)

internal fun buildSelectorEntries(
    tab: SelectorTab,
    query: String,
    allowStickDirections: Boolean,
): List<SelectorEntry> {
    val base: List<SelectorEntry> = when (tab) {
        SelectorTab.ALL -> buildList {
            /*
             * ⚠️ 「全部」里**必须带分类前缀**。
             *
             * 否则从「全部」切到「键盘」时，列表开头都是同一批键盘键，
             * 看起来"切了跟没切一样"（用户反馈）。
             */
            KeyCodes.ALL.forEach { key ->
                add(SelectorEntry(key.keyCode, "${groupPrefix(KeyCodes.groupOf(key.keyCode))} · ${key.name}"))
            }
            if (allowStickDirections) {
                addAll(stickEntries().map { SelectorEntry(it.code, "摇杆 · ${it.label}") })
            }
        }

        SelectorTab.KEYBOARD -> KeyCodes.ALL
            .filter { KeyCodes.groupOf(it.keyCode) == KeyCodes.PickerGroup.KEYBOARD }
            .map { SelectorEntry(it.keyCode, it.name) }

        SelectorTab.GAMEPAD -> KeyCodes.ALL
            .filter { KeyCodes.groupOf(it.keyCode) == KeyCodes.PickerGroup.GAMEPAD }
            .map { SelectorEntry(it.keyCode, it.name) }

        SelectorTab.STICK -> if (allowStickDirections) stickEntries() else emptyList()
    }

    val keyword = query.trim().lowercase()
    if (keyword.isEmpty()) return base
    return base.filter { entry ->
        entry.code.toString() == keyword ||
            entry.label.lowercase().contains(keyword)
    }
}

/**
 * 摇杆 16 项（左右各 8 方向），按"上 → 右上 → 右 → 右下 → 下 → 左下 → 左 → 左上"
 * 的顺时针顺序排列，方便用户从上往下找。
 */
private fun stickEntries(): List<SelectorEntry> {
    val directions = listOf(
        TouchDirection.FRONT,
        TouchDirection.FRONT_RIGHT,
        TouchDirection.RIGHT,
        TouchDirection.BACK_RIGHT,
        TouchDirection.BACK,
        TouchDirection.BACK_LEFT,
        TouchDirection.LEFT,
        TouchDirection.FRONT_LEFT,
    )
    return buildList {
        listOf(StickSide.LEFT, StickSide.RIGHT).forEach { side ->
            directions.forEach { direction ->
                val code = StickDirectionCodes.codeOf(side, direction)
                add(SelectorEntry(code, KeyCodes.displayName(code)))
            }
        }
    }
}

/** 「全部」分区里给每一行加的分类前缀（否则切页看不出变化） */
private fun groupPrefix(group: KeyCodes.PickerGroup): String = when (group) {
    KeyCodes.PickerGroup.KEYBOARD -> "键盘"
    KeyCodes.PickerGroup.GAMEPAD -> "手柄"
    KeyCodes.PickerGroup.TOUCH -> "触屏"
    KeyCodes.PickerGroup.ALL -> "全部"
}

/* ============================================================
 * 搜索框（自己画，避免引入 Material 的完整 TextField 状态）
 * ============================================================ */

@Composable
private fun KeySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    androidx.compose.material3.OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = {
            Text(
                text = "搜索：名字或键码",
                style = MaterialTheme.typography.bodySmall,
            )
        },
    )
}

/* ============================================================
 * 采集用的小工具（原 KeyCaptureDialog 里的实现，搬到这里）
 * ============================================================ */

/** 轴类输入（扳机 / 摇杆）的**进入**阈值（Android 已归一化到 0..1 / -1..1） */
private const val AXIS_ENTER = 0.5f

/** 轴类输入的**回中**阈值（滞回，见旧采集对话框的说明） */
private const val AXIS_RELEASE = 0.25f

/**
 * 只负责**鼠标按键**的采集视图。
 *
 * Compose 当前版本的 `PointerButtons.packedValue` 是 internal，分不出左右中，
 * 所以借 Android `MotionEvent` 的 `buttonState` / `actionButton`。
 */
@Composable
private fun MouseButtonCatcher(
    modifier: Modifier = Modifier,
    onButton: (Int) -> Unit,
) {
    val callback = rememberUpdatedState(onButton)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            object : View(context) {
                override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                    /*
                     * ⚠️ 只处理真实鼠标；触摸/手写笔直接放行（返回 false），
                     * 所以手指点采集区什么都不会发生。
                     */
                    if (event.source and InputDevice.SOURCE_MOUSE != InputDevice.SOURCE_MOUSE) {
                        return false
                    }
                    val isDown = event.actionMasked == MotionEvent.ACTION_DOWN ||
                        event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS
                    if (isDown) {
                        val state = if (event.buttonState != 0) {
                            event.buttonState
                        } else {
                            event.actionButton
                        }
                        when {
                            state and MotionEvent.BUTTON_SECONDARY != 0 ->
                                callback.value(KeyCodes.BTN_RIGHT)

                            state and MotionEvent.BUTTON_TERTIARY != 0 ->
                                callback.value(KeyCodes.BTN_MIDDLE)

                            state and MotionEvent.BUTTON_PRIMARY != 0 ->
                                callback.value(KeyCodes.BTN_LEFT)
                        }
                    }
                    return true
                }
            }
        },
    )
}

/** Android `KeyEvent.keyCode` → 项目内部 evdev 键码（键盘专用） */
object AndroidKeyCodes {

    private const val KEY_DPAD_UP = 19
    private const val KEY_DPAD_DOWN = 20
    private const val KEY_DPAD_LEFT = 21
    private const val KEY_DPAD_RIGHT = 22

    private val MAP: Map<Int, Int> = buildMap {
        /* 字母 A..Z（Android 29..54 → evdev 散列顺序） */
        put(AndroidKeyEvent.KEYCODE_A, 30)
        put(AndroidKeyEvent.KEYCODE_B, 48)
        put(AndroidKeyEvent.KEYCODE_C, 46)
        put(AndroidKeyEvent.KEYCODE_D, 32)
        put(AndroidKeyEvent.KEYCODE_E, 18)
        put(AndroidKeyEvent.KEYCODE_F, 33)
        put(AndroidKeyEvent.KEYCODE_G, 34)
        put(AndroidKeyEvent.KEYCODE_H, 35)
        put(AndroidKeyEvent.KEYCODE_I, 23)
        put(AndroidKeyEvent.KEYCODE_J, 36)
        put(AndroidKeyEvent.KEYCODE_K, 37)
        put(AndroidKeyEvent.KEYCODE_L, 38)
        put(AndroidKeyEvent.KEYCODE_M, 50)
        put(AndroidKeyEvent.KEYCODE_N, 49)
        put(AndroidKeyEvent.KEYCODE_O, 24)
        put(AndroidKeyEvent.KEYCODE_P, 25)
        put(AndroidKeyEvent.KEYCODE_Q, 16)
        put(AndroidKeyEvent.KEYCODE_R, 19)
        put(AndroidKeyEvent.KEYCODE_S, 31)
        put(AndroidKeyEvent.KEYCODE_T, 20)
        put(AndroidKeyEvent.KEYCODE_U, 22)
        put(AndroidKeyEvent.KEYCODE_V, 47)
        put(AndroidKeyEvent.KEYCODE_W, 17)
        put(AndroidKeyEvent.KEYCODE_X, 45)
        put(AndroidKeyEvent.KEYCODE_Y, 21)
        put(AndroidKeyEvent.KEYCODE_Z, 44)

        /* 数字行 */
        put(AndroidKeyEvent.KEYCODE_1, 2)
        put(AndroidKeyEvent.KEYCODE_2, 3)
        put(AndroidKeyEvent.KEYCODE_3, 4)
        put(AndroidKeyEvent.KEYCODE_4, 5)
        put(AndroidKeyEvent.KEYCODE_5, 6)
        put(AndroidKeyEvent.KEYCODE_6, 7)
        put(AndroidKeyEvent.KEYCODE_7, 8)
        put(AndroidKeyEvent.KEYCODE_8, 9)
        put(AndroidKeyEvent.KEYCODE_9, 10)
        put(AndroidKeyEvent.KEYCODE_0, 11)

        /* 符号 */
        put(AndroidKeyEvent.KEYCODE_GRAVE, 41)
        put(AndroidKeyEvent.KEYCODE_MINUS, 12)
        put(AndroidKeyEvent.KEYCODE_EQUALS, 13)
        put(AndroidKeyEvent.KEYCODE_LEFT_BRACKET, 26)
        put(AndroidKeyEvent.KEYCODE_RIGHT_BRACKET, 27)
        put(AndroidKeyEvent.KEYCODE_BACKSLASH, 43)
        put(AndroidKeyEvent.KEYCODE_SEMICOLON, 39)
        put(AndroidKeyEvent.KEYCODE_APOSTROPHE, 40)
        put(AndroidKeyEvent.KEYCODE_COMMA, 51)
        put(AndroidKeyEvent.KEYCODE_PERIOD, 52)
        put(AndroidKeyEvent.KEYCODE_SLASH, 53)

        /* 功能键 */
        put(AndroidKeyEvent.KEYCODE_ESCAPE, 1)
        put(AndroidKeyEvent.KEYCODE_TAB, 15)
        put(AndroidKeyEvent.KEYCODE_ENTER, 28)
        /*
         * ⚠️ `KEYCODE_DEL` 在 Android 上是**退格键**（不是 Delete），
         * 对应 evdev `KEY_BACKSPACE` = 14。
         * 真正的 Delete 是 `KEYCODE_FORWARD_DEL` → evdev 111。
         */
        put(AndroidKeyEvent.KEYCODE_DEL, 14)
        put(AndroidKeyEvent.KEYCODE_FORWARD_DEL, 111)
        /*
         * ⚠️⚠️ **ESC 必须能绑**（2026-12-12，用户要求）。
         *
         * 原先 MAP 里没有 ESC —— 即使把它从"系统键黑名单"里移出来，
         * `toAppCode()` 也返回 null，等于**根本绑不上**。
         * 用户群里有人做全键盘配置，ESC/Back 都是要绑的真实按键。
         *
         * evdev `KEY_ESC` = 1，与 `KeyCodes` 里的 `AvailableKey(1, "ESC")` 一致。
         */
        put(AndroidKeyEvent.KEYCODE_ESCAPE, 1)
        /*
         * ⚠️ `KEYCODE_BACK` **不映射**。
         *
         * 物理键盘上的退格/返回走 `KEYCODE_DEL` / `KEYCODE_BACK`，
         * 而系统返回手势没有 evdev 码 —— 采集层（`/dev/input`）根本看不到它。
         * 硬映射成 ESC(1) 的话，会给用户一个"绑上了但永远不触发"的键，
         * 比不绑更糟。所以这里就不提供。
         */
        put(AndroidKeyEvent.KEYCODE_SPACE, 57)
        put(AndroidKeyEvent.KEYCODE_CAPS_LOCK, 58)
        put(AndroidKeyEvent.KEYCODE_SCROLL_LOCK, 70)
        put(AndroidKeyEvent.KEYCODE_SYSRQ, 99)
        put(AndroidKeyEvent.KEYCODE_F1, 59)
        put(AndroidKeyEvent.KEYCODE_F2, 60)
        put(AndroidKeyEvent.KEYCODE_F3, 61)
        put(AndroidKeyEvent.KEYCODE_F4, 62)
        put(AndroidKeyEvent.KEYCODE_F5, 63)
        put(AndroidKeyEvent.KEYCODE_F6, 64)
        put(AndroidKeyEvent.KEYCODE_F7, 65)
        put(AndroidKeyEvent.KEYCODE_F8, 66)
        put(AndroidKeyEvent.KEYCODE_F9, 67)
        put(AndroidKeyEvent.KEYCODE_F10, 68)
        put(AndroidKeyEvent.KEYCODE_F11, 87)
        put(AndroidKeyEvent.KEYCODE_F12, 88)

        /* 修饰键 */
        put(AndroidKeyEvent.KEYCODE_SHIFT_LEFT, 42)
        put(AndroidKeyEvent.KEYCODE_SHIFT_RIGHT, 54)
        put(AndroidKeyEvent.KEYCODE_CTRL_LEFT, 29)
        put(AndroidKeyEvent.KEYCODE_CTRL_RIGHT, 97)
        put(AndroidKeyEvent.KEYCODE_ALT_LEFT, 56)
        put(AndroidKeyEvent.KEYCODE_ALT_RIGHT, 100)
        put(AndroidKeyEvent.KEYCODE_META_LEFT, 125)
        put(AndroidKeyEvent.KEYCODE_META_RIGHT, 126)

        /* 编辑/导航 */
        put(AndroidKeyEvent.KEYCODE_INSERT, 110)
        put(AndroidKeyEvent.KEYCODE_MOVE_HOME, 102)
        put(AndroidKeyEvent.KEYCODE_PAGE_UP, 104)
        put(AndroidKeyEvent.KEYCODE_FORWARD_DEL, 111)
        put(AndroidKeyEvent.KEYCODE_MOVE_END, 107)
        put(AndroidKeyEvent.KEYCODE_PAGE_DOWN, 109)
        put(AndroidKeyEvent.KEYCODE_DPAD_UP, 103)
        put(AndroidKeyEvent.KEYCODE_DPAD_DOWN, 108)
        put(AndroidKeyEvent.KEYCODE_DPAD_LEFT, 105)
        put(AndroidKeyEvent.KEYCODE_DPAD_RIGHT, 106)

        /* 小键盘 */
        put(AndroidKeyEvent.KEYCODE_NUMPAD_0, 82)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_1, 79)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_2, 80)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_3, 81)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_4, 75)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_5, 76)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_6, 77)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_7, 71)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_8, 72)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_9, 73)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_DOT, 83)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_ENTER, 96)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_ADD, 78)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_SUBTRACT, 74)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_MULTIPLY, 55)
        put(AndroidKeyEvent.KEYCODE_NUMPAD_DIVIDE, 98)
    }

    fun toAppCode(androidKeyCode: Int, source: Int): Int? {
        /* 手柄方向键在 Android 上复用 DPAD_* 的 keyCode */
        val fromGamepad = (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (fromGamepad) {
            when (androidKeyCode) {
                KEY_DPAD_UP -> return KeyCodes.BTN_DPAD_UP
                KEY_DPAD_DOWN -> return KeyCodes.BTN_DPAD_DOWN
                KEY_DPAD_LEFT -> return KeyCodes.BTN_DPAD_LEFT
                KEY_DPAD_RIGHT -> return KeyCodes.BTN_DPAD_RIGHT
            }
        }
        return MAP[androidKeyCode]
    }
}
