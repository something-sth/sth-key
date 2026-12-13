package com.something.sthkey.ui.feature.announcement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 公告搜索的过滤逻辑（2026-12-13）。
 *
 * ⚠️ 为什么这几条值得单测：
 * "搜不到"和"搜出一堆无关版本"都只能靠用户反馈发现，
 * 而过滤本身是纯函数，测起来几乎零成本。
 */
class AnnouncementSearchTest {

    private fun release(
        version: String,
        intro: String = "",
        sections: List<AppAnnouncement.Section> = emptyList(),
    ) = AppAnnouncement.Release(
        version = version,
        scale = AppAnnouncement.Scale.MINOR,
        date = "2026-01-01",
        intro = intro,
        sections = sections,
    )

    private val sample = listOf(
        release("3.0.0", intro = "重做了手柄输入"),
        release(
            "2.9.0",
            intro = "这一版加了图层管理",
            sections = listOf(
                AppAnnouncement.Section(
                    title = "图层管理",
                    lines = listOf("可以隐藏组件", "可以拖动排序"),
                ),
            ),
        ),
        release(
            "2.8.0",
            intro = "小改动",
            sections = listOf(
                AppAnnouncement.Section(
                    title = "修复",
                    lines = listOf("修好了 Shizuku 下的摇杆"),
                ),
            ),
        ),
    )

    @Test
    fun `空关键词返回全部`() {
        assertEquals(sample.size, sample.search("").size)
        assertEquals(sample.size, sample.search("   ").size)
    }

    @Test
    fun `命中 intro`() {
        val hit = sample.search("手柄")
        assertEquals(listOf("3.0.0"), hit.map { it.version })
    }

    @Test
    fun `命中小节标题`() {
        /*
         * ⚠️ 这条是重点：用户记的往往是**小节标题**（"图层管理"），
         * 不记得正文原话。只搜正文会漏掉合理查询。
         */
        val hit = sample.search("图层")
        assertEquals(listOf("2.9.0"), hit.map { it.version })
    }

    @Test
    fun `命中小节正文`() {
        val hit = sample.search("拖动排序")
        assertEquals(listOf("2.9.0"), hit.map { it.version })
    }

    @Test
    fun `大小写不敏感`() {
        assertEquals(
            listOf("2.8.0"),
            sample.search("shizuku").map { it.version },
        )
        assertEquals(
            listOf("2.8.0"),
            sample.search("SHIZUKU").map { it.version },
        )
    }

    @Test
    fun `前后空格不影响结果`() {
        assertEquals(
            listOf("2.8.0"),
            sample.search("  Shizuku  ").map { it.version },
        )
    }

    @Test
    fun `搜不到时返回空列表`() {
        assertTrue(sample.search("完全不存在的词").isEmpty())
    }

    @Test
    fun `命中多个版本时保持原有顺序`() {
        /*
         * "组件" 同时出现在 2.9.0（可以隐藏组件）。
         * 用能命中两版的词验证顺序：sample 里让两版都含 "修" 字。
         */
        val multi = listOf(
            release("3.0.0", intro = "修复 A"),
            release("2.9.0", intro = "修复 B"),
        )
        assertEquals(listOf("3.0.0", "2.9.0"), multi.search("修复").map { it.version })
    }

    @Test
    fun `搜索结果不改变原列表`() {
        val before = sample.map { it.version }
        sample.search("手柄")
        assertEquals(before, sample.map { it.version })
    }

    @Test
    fun `真实公告里能搜到已知关键词`() {
        /*
         * ⚠️ 用真实数据兜一道：防止将来改文案时把某个大家都搜的词弄丢
         * （比如有人把 "Shizuku" 全改成 "shizuku 模式" 之类）。
         */
        assertTrue(AppAnnouncement.releases.search("Shizuku").isNotEmpty())
        assertTrue(AppAnnouncement.releases.search("自定义 Key").isNotEmpty())
    }

    @Test
    fun `每一版都有体量标记`() {
        /* scale 是必填参数，这里只是把"别忘了语义"钉在测试里 */
        assertTrue(AppAnnouncement.releases.all { it.scale.label.isNotBlank() })
        assertTrue(AppAnnouncement.releases.all { it.scale.label.length == 1 })
    }

    @Test
    fun `版本号不重复`() {
        val versions = AppAnnouncement.releases.map { it.version }
        assertEquals(versions.size, versions.toSet().size)
    }

    @Test
    fun `摘要只取命中的行`() {
        val hit = sample.first { it.version == "2.9.0" }
        val lines = hit.matchingLines("拖动排序")
        assertEquals(listOf("可以拖动排序"), lines)
    }

    @Test
    fun `命中小节标题时摘要带上标题`() {
        /*
         * 只放在**标题**里、intro 里没有的词（"图层管理" 在 intro 里也有，
         * 用它测会先命中 intro，反而测不到标题分支）。
         */
        val onlyInTitle = release(
            "9.9.8",
            intro = "无关的一句话",
            sections = listOf(
                AppAnnouncement.Section(title = "关节设置", lines = listOf("一行正文")),
            ),
        )
        /* "# " 前缀标记这是标题行，渲染时会用主色 */
        assertEquals(listOf("# 关节设置"), onlyInTitle.matchingLines("关节"))
    }

    @Test
    fun `intro 命中时排在标题之前`() {
        val hit = sample.first { it.version == "2.9.0" }
        val lines = hit.matchingLines("图层管理")
        assertTrue(lines.first().contains("这一版加了图层管理"))
    }

    @Test
    fun `摘要最多三条`() {
        val many = release(
            "9.9.9",
            intro = "命中",
            sections = (1..5).map {
                AppAnnouncement.Section(title = "节$it", lines = listOf("命中$it"))
            },
        )
        assertEquals(3, many.matchingLines("命中", limit = 3).size)
    }

    @Test
    fun `空关键词没有摘要`() {
        assertTrue(sample.first().matchingLines("").isEmpty())
    }

    @Test
    fun `不命中的版本没有摘要`() {
        val miss = sample.first { it.version == "3.0.0" }
        assertTrue(miss.matchingLines("图层管理").isEmpty())
    }
}
