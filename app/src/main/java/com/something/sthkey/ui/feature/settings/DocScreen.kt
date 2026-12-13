package com.something.sthkey.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.something.sthkey.ui.component.ScreenScaffold

/**
 * 「疑难杂症」里的一份说明文档，**全屏页**（2026-12-13）。
 *
 * ============================================================
 * 为什么是全屏页而不是对话框
 * ============================================================
 * 这些文档是**长文**（权限说明有十几个小节）。
 * 对话框里读长文要在一个小窗口里来回滚，很难受；
 * 全屏页滚动自然、字号也够。
 *
 * ============================================================
 * ⚠️⚠️ 用 `Column + verticalScroll` 而**不是 `LazyColumn`**
 * ============================================================
 * 目的是**支持长按选中复制**（用户要求：像备忘录那样调系统光标选择）。
 *
 * `SelectionContainer` 只能在**同一个组合节点树内**连续选择。
 * `LazyColumn` 的每个 item 是独立的组合节点，套在外面的
 * `SelectionContainer` 无法跨 item 选中 —— 表现是"选到段落末尾就停住，
 * 想从这一段选到下一段做不到"。
 *
 * 文档只有几 KB，一次性组合的开销可以忽略，换来跨段连续选择。
 *
 * ⚠️ 系统选择是**原生**的（拖手柄、放大镜、复制/全选菜单），
 * 不是自绘 —— 与备忘录、输入框是同一套控件，行为一致。
 *
 * @param doc 文档内容（Markdown 子集，见 [DocsMarkdown]）
 */
@Composable
fun DocScreen(
    title: String,
    doc: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        title = title,
        onBack = onBack,
        modifier = modifier,
    ) { innerPadding ->
        /*
         * ⚠️ `SelectionContainer` 必须**包住全部文字**：
         * 只包其中几段的话，选择范围就被限制在容器内。
         */
        SelectionContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            DocsMarkdown(
                text = doc,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
