package com.something.sthkey.ui.overlay

import android.graphics.Typeface
import com.something.sthkey.core.log.AppLog
import com.something.sthkey.domain.font.FontKind
import com.something.sthkey.domain.font.FontRegistry

/**
 * 字体 id → `android.graphics.Typeface`（**给原生绘制用**）。
 *
 * ============================================================
 * 为什么需要它，而不是复用 `composeFontFamily`
 * ============================================================
 * Compose 的 `FontFamily` 只能在 Compose 的 `Text` 里用；
 * 而**文字描边必须走原生 Canvas**（`Paint.Style.STROKE`），
 * 那里要的是 `android.graphics.Typeface`。两者不能互转。
 *
 * ⚠️ 但**解析规则必须一致**：`composeFontFamily` 与这里读的是
 * **同一份** `FontRegistry`（系统字体按族名、其余按文件），
 * 否则会出现"预览里的字体和悬浮窗里的字体不一样"——那种错很难解释。
 *
 * ⚠️ `Typeface.createFromFile` 每次调用都会重新解析字体文件（几十毫秒），
 * 而悬浮窗**每帧**都在画。所以这里按"文件路径 + 修改时间"缓存：
 * 用户重新导入同名字体（文件被替换）时也能自然失效。
 */
object TypefaceResolver {

    private const val TAG = "Typeface"

    /** 系统通用族：id 形如 `system:serif` */
    private const val SYSTEM_PREFIX = "system:"

    private val cache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry>()

    private data class CacheEntry(val stamp: Long, val typeface: Typeface)

    /**
     * 解析字体；解析不出来时返回 **null**（调用方回落到 `Typeface.DEFAULT`）。
     *
     * 返回 null 而不是直接给默认值：调用方能据此决定要不要记日志，
     * 也方便在预览里区分"真的用了默认字体"和"解析失败"。
     */
    fun of(fontId: String?): Typeface? {
        if (fontId.isNullOrBlank()) return null

        /* 系统字体：按族名走，没有文件 */
        if (fontId.startsWith(SYSTEM_PREFIX)) {
            val family = fontId.removePrefix(SYSTEM_PREFIX)
            val name = when (family) {
                "serif" -> "serif"
                "monospace" -> "monospace"
                else -> "sans-serif"
            }
            return runCatching { Typeface.create(name, Typeface.NORMAL) }.getOrNull()
        }

        val entry = runCatching { FontRegistry.find(fontId) }.getOrNull() ?: return null
        if (entry.kind == FontKind.SYSTEM) return null

        val file = runCatching { FontRegistry.resolveFile(fontId) }.getOrNull() ?: return null
        val stamp = file.lastModified()

        cache[fontId]?.let { cached ->
            if (cached.stamp == stamp) return cached.typeface
        }

        val typeface = runCatching { Typeface.createFromFile(file) }
            .onFailure { AppLog.w(TAG, "字体文件解析失败：${file.name}（${it.javaClass.simpleName}）") }
            .getOrNull()
            ?: return null

        cache[fontId] = CacheEntry(stamp, typeface)
        return typeface
    }

    /** 清缓存（切换配置、字体被删除时调用；纯防御，非必需） */
    fun invalidate() {
        cache.clear()
    }
}
