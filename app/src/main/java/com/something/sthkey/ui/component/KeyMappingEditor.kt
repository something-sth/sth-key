package com.something.sthkey.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.something.sthkey.domain.config.KeyMapping
import com.something.sthkey.domain.keys.KeyCodes

/**
 * 键位映射编辑器。
 *
 * ============================================================
 * 这一版的范围（刻意收窄）
 * ============================================================
 * 悬浮窗上显示哪些按键是**固定的**（W / A / S / D / 空格 / Shift / LMB / RMB），
 * 用户能改的只有两件事：
 * 1. 显示文字（飘窗上写什么，例如把 SPACE 改成 ————）；
 * 2. 这个位置绑定哪些物理键（**支持多个**，例如 Shift 同时绑左右 Shift）。
 *
 * 因此这里**没有**"添加键位映射"和"删除键位映射"：
 * 那两件事在这个模式下没有意义——键位集合由样式决定，
 * 加一个进来渲染层也不知道该画在哪。
 *
 * 注意：数据模型仍然支持任意数量的映射（[KeyMapping] 是个普通列表），
 * 只是 UI 暂不提供增删入口。以后要放开（例如允许自定义新增一个键位），
 * 只需要在这里补回按钮，不需要动任何其它文件。
 */
@Composable
fun KeyMappingEditor(
    mappings: List<KeyMapping>,
    onChange: (List<KeyMapping>) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 要**隐藏**的槽位 id。
     *
     * ⚠️ 给"摇杆"这类**不绑键码**的槽位用。
     *
     * 摇杆位置在布局里占一个 `KeyBox`（好让它参与尺寸计算），
     * 但它没有"按下的键码"这个概念 —— 让它出现在键位映射列表里，
     * 用户会去绑一个键，然后发现绑了没反应。
     *
     * 用户的原话:"摇杆有些功能或许需要单独配置"。
     */
    hiddenSlotIds: Set<String> = emptySet(),
    /**
     * 要不要显示「绑定按键」那一行（默认显示）。
     *
     * ============================================================
     * ⚠️ 触屏样式**只改显示文字、不绑按键**
     * ============================================================
     * 用户的原话:
     *
     * > 键位映射栏在触屏中**还是有用的**，键位映射栏原本即可以改显示文字
     * > 也可以改读取按键，我们可以**保留键位文字，读取按键删掉**
     *
     * ⚠️ 他说得对 —— 我原以为触屏那一栏整个没用，其实**"显示什么字"
     * 照样需要**（悬浮窗上那个位置写 LT 还是别的内容，是这一栏管的）。
     *
     * ⚠️ 而"绑定哪些物理键"对触屏**确实**没意义:触屏不产出键码，
     * 输入来自坐标。留着它用户会去绑一个键、然后发现绑了没反应。
     *
     * ⚠️ 所以界面文案也要跟着换（见调用方）:
     * 这里只剩"显示文字"，那一栏就叫**「键位文字」**。
     */
    showKeyBinding: Boolean = true,
) {
    /** 正在编辑绑定键的映射 id；null 表示没有打开对话框 */
    var editingId by remember { mutableStateOf<String?>(null) }

    val visible = mappings.filter { it.id !in hiddenSlotIds }

    Column(modifier = modifier) {
        visible.forEachIndexed { index, mapping ->
            if (index > 0) {
                CardDivider()
            }
            KeyMappingRow(
                mapping = mapping,
                onEditKeys = { editingId = mapping.id },
                onChangeDisplayText = { text ->
                    onChange(
                        mappings.map { if (it.id == mapping.id) it.copy(displayText = text) else it },
                    )
                },
                /*
                 * ⚠️ 不显示绑定时**根本不打开那个对话框** ——
                 * 只藏按钮、留着 `editingId` 的话，一个不该出现的对话框
                 * 会挂在某个不可达的状态上（以后加别的入口时会莫名其妙地弹出来）。
                 */
                showKeyBinding = showKeyBinding,
            )
        }
    }

    val editing = visible.firstOrNull { it.id == editingId }
    if (editing != null && showKeyBinding) {
        KeyBindingDialog(
            mapping = editing,
            onDismiss = { editingId = null },
            onConfirm = { codes, combos ->
                onChange(
                    mappings.map {
                        if (it.id == editing.id) {
                            it.copy(inputKeyCodes = codes, inputCombos = combos)
                        } else {
                            it
                        }
                    },
                )
                editingId = null
            },
        )
    }
}

/**
 * 一行映射。
 *
 * 只有两样东西：可直接编辑的**显示文字**，和"绑定哪些键"的入口。
 * 不显示内部标识、不提供"新增/删除映射"——
 * 悬浮窗显示哪些位置是样式决定的，用户只需要调这两项。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyMappingRow(
    mapping: KeyMapping,
    onEditKeys: () -> Unit,
    onChangeDisplayText: (String) -> Unit,
    /** 见 [KeyMappingEditor.showKeyBinding] 的说明 */
    showKeyBinding: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val focusManager = LocalFocusManager.current

        OutlinedTextField(
            value = mapping.displayText,
            onValueChange = onChangeDisplayText,
            singleLine = true,
            label = { Text("显示文字") },
            /*
             * "完成"要真的**结束编辑**。
             *
             * 软键盘上点「完成」（或外接键盘按 Enter）默认只是收起键盘，
             * 焦点仍留在输入框里 —— 表现是"编辑完了还在编辑中"：
             * 光标一直闪，得再点一下别处才退出。
             */
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        /*
         * ⚠️ 不显示绑定时**整段跳过**（连那个 `Spacer` 也不要）——
         * 只藏里面的控件会留一段莫名的空白。
         */
        if (!showKeyBinding) return@Column

        Spacer(modifier = Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "绑定按键",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))

                /*
                 * 外显统一：不管底层存的是单键还是组合键，这里只列"这一行绑了哪些按键"，
                 * 组合键用 ` + ` 连接；不再标注"单键/组合键"（用户明确说那套很反人类）。
                 */
                val bindings = buildList {
                    mapping.inputKeyCodes.forEach { add(KeyCodes.labelWithCode(it)) }
                    mapping.inputCombos.forEach { combo ->
                        if (combo.isNotEmpty()) {
                            add(combo.joinToString(" + ") { KeyCodes.displayName(it) })
                        }
                    }
                }

                if (bindings.isEmpty()) {
                    Text(
                        text = "未绑定（该按键不会亮起）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // 一个位置可以绑多个物理键/组合，用流式布局换行展示
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        bindings.forEach { label ->
                            AssistChip(
                                onClick = {},
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            IconButton(onClick = onEditKeys) {
                Icon(Icons.Default.Edit, contentDescription = "编辑绑定按键")
            }
        }
    }
}

/**
 * 绑定按键对话框：增删这个位置绑定的物理键。
 *
 * 这里保留了"一个位置绑多个键"的能力 —— 例如 Shift 需要同时接受
 * 左 Shift(42) 与右 Shift(54)，只绑一个的话另一边按下去不亮。
 */
@Composable
private fun KeyBindingDialog(
    mapping: KeyMapping,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>, List<List<Int>>) -> Unit,
) {
    var selecting by remember { mutableStateOf(false) }
    var singles by remember { mutableStateOf(mapping.inputKeyCodes) }
    var combos by remember { mutableStateOf(mapping.inputCombos) }
    val label = "绑定按键 · ${mapping.displayText.ifBlank { mapping.id }}"

    if (selecting) {
        /*
         * ⚠️ 采集与手动选择**已经合并**成 [KeySelectorDialog]：
         * 一个对话框里既能按一下绑定，也能从列表里勾选；
         * 底部两个按钮分别"存为单键"与"存为组合键"。
         */
        KeySelectorDialog(
            title = label,
            initialCodes = emptyList(),
            hint = "单键之间是「或」（任意一个按下即亮）；" +
                "组合键需要同时按下。可先按一下，也可在列表里勾选多个。",
            allowCombos = true,
            allowStickDirections = false,
            onDismiss = { selecting = false },
            onConfirm = { picked, asCombo ->
                if (picked.isNotEmpty()) {
                    if (asCombo) {
                        combos = combos + listOf(picked)
                    } else {
                        singles = (singles + picked).distinct()
                    }
                }
                selecting = false
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "组合键需同时按下；单键之间是「或」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                combos.forEachIndexed { index, combo ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = combo.joinToString(" + ") { KeyCodes.displayName(it) },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { combos = combos.filterIndexed { i, _ -> i != index } }) {
                            Icon(Icons.Default.Close, contentDescription = "移除")
                        }
                    }
                }

                singles.forEach { code ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = KeyCodes.displayName(code),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { singles = singles - code }) {
                            Icon(Icons.Default.Close, contentDescription = "移除")
                        }
                    }
                }

                if (combos.isEmpty() && singles.isEmpty()) {
                    Text("当前未绑定任何按键", style = MaterialTheme.typography.bodyMedium)
                }

                TextButton(
                    onClick = { selecting = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("添加按键")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    /* 单键归一化：只有一个键的组合折回单键列表 */
                    val singleFromCombos = combos.filter { it.size == 1 }.map { it.first() }
                    val realCombos = combos.filter { it.size > 1 }
                    onConfirm((singles + singleFromCombos).distinct(), realCombos)
                },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
