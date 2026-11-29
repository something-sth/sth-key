package com.something.sthkey.ui.component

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
    /** 选中的键码（保持选择顺序，方便用户核对） */
    var selected by remember { mutableStateOf(initialCodes.toList()) }
    var tab by remember { mutableStateOf(SelectorTab.ALL) }
    var query by remember { mutableStateOf("") }

    fun toggle(code: Int) {
        selected = if (code in selected) selected - code else selected + code
    }

    fun add(code: Int) {
        if (code !in selected) selected = selected + code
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

    /* ---------- 采集：键盘/鼠标/手柄按键 ---------- */
    var captureFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { captureFocusRequester.requestFocus() }
    }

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

    val localView = LocalView.current
    DisposableEffect(localView) {
        val root = localView.rootView
        root.setOnGenericMotionListener { _, event ->
            handleGamepadMotion(event)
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

                /* ---------- 采集区 ---------- */
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            RoundedCornerShape(14.dp),
                        )
                        .focusRequester(captureFocusRequester)
                        .focusable()
                        .clickable { runCatching { captureFocusRequester.requestFocus() } }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                val native = event.nativeKeyEvent
                                val source = native.source
                                val gamepadSource =
                                    (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                                        (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                                val code = if (gamepadSource) {
                                    val bit = GamepadButtonResolver.resolveAndroidEvent(
                                        native.keyCode,
                                        native.scanCode,
                                    )
                                    if (bit != 0) GamepadBit.toAppCode(bit) else null
                                } else {
                                    AndroidKeyCodes.toAppCode(native.keyCode, source)
                                }
                                if (code != null) add(code)
                            }
                            /* 采集区持有焦点时吞掉按键：ESC/Back 也不会把对话框关掉 */
                            true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MouseButtonCatcher(
                        modifier = Modifier.matchParentSize(),
                        onButton = { code -> add(code) },
                    )
                    Text(
                        text = if (selected.isEmpty()) {
                            "点这里，再按下要绑定的键（键盘/鼠标/手柄/扳机都行）"
                        } else {
                            selected.joinToString(" + ") { KeyCodes.displayName(it) }
                        },
                        style = if (selected.isEmpty()) {
                            MaterialTheme.typography.bodySmall
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = if (selected.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (selected.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))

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
        put(AndroidKeyEvent.KEYCODE_DEL, 14)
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
