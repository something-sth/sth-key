package com.something.sthkey.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.something.sthkey.domain.keys.KeyCodes

/**
 * 通用的"绑定一组按键"对话框（单键 + 组合键）。
 *
 * ```
 * 列表 --「添加按键」--> [KeySelectorDialog]
 *                         ├─ 存为单键   → 逐个加进 singles
 *                         ├─ 存为组合键 → 整组加进 combos
 *                         └─ 取消       → 回列表
 * ```
 *
 * ⚠️ 手动选择与采集**已经合并进 [KeySelectorDialog]**，这里不再有独立的分支，
 * 旧的手动选择对话框（大类选择 / 按键列表 / 组合选择）已全部删除。
 *
 * @param initialSingles 旧的单键绑定（`inputKeyCodes`），保持"或"的语义
 * @param initialCombos  组合键（`inputCombos`），内层"同时按下"
 */
@Composable
fun KeyBindingSetDialog(
    title: String,
    hint: String,
    initialSingles: List<Int>,
    initialCombos: List<List<Int>>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>, List<List<Int>>) -> Unit,
) {
    var selecting by remember { mutableStateOf(false) }
    var singles by remember { mutableStateOf(initialSingles) }
    var combos by remember { mutableStateOf(initialCombos) }

    if (selecting) {
        KeySelectorDialog(
            title = title,
            initialCodes = emptyList(),
            /*
             * ⚠️ 不再传 `hint`（2026-12-12，用户要求）。
             *
             * 原来是"按键、扳机、摇杆方向都可以直接按/推；也可以从下面的列表里勾选。"——
             * 纯废话：采集框已经把"这里能按"说清楚了，列表就摆在下面，
             * 用户看到的不是"能不能"，而是"怎么用"。
             *
             * 采集区域自己的占位文案已经改成「采集区域」，
             * 说明这块区域是干嘛的就够了。
             */
            allowCombos = true,
            allowStickDirections = true,
            onDismiss = { selecting = false },
            onConfirm = { picked, asCombo ->
                if (picked.isNotEmpty()) {
                    /*
                     * ⚠️ 摇杆方向是**单键**语义（一个方向就是一个输入），
                     * 即使选了"组合键"也不能进 combos —— 否则会被当成
                     * "多个方向同时按下"，永远触发不了。
                     */
                    val directions = picked.filter { KeyCodes.isStickDirection(it) }
                    val rest = picked.filterNot { KeyCodes.isStickDirection(it) }
                    if (directions.isNotEmpty()) {
                        singles = (singles + directions).distinct()
                    }
                    if (rest.isNotEmpty()) {
                        if (asCombo) {
                            combos = combos + listOf(rest)
                        } else {
                            singles = (singles + rest).distinct()
                        }
                    }
                }
                selecting = false
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = hint,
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
