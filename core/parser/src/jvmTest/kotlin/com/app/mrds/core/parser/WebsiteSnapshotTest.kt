package com.app.mrds.core.parser

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WebsiteSnapshotTest {
    @Test
    fun replayLocalPages() {
        val root = requireNotNull(System.getProperty("mrds.snapshots"))
        fun read(file: String) = File(root, file).readText()
        val base = "https://mrds.com/"
        val home = read("list-home.html")
        val list = ListParser.parse(home, base)
        assertEquals(30, list.items.size)
        assertEquals(3, list.items.count { it.title.isBlank() })
        assertEquals(30, list.items.count { !it.cover.isNullOrBlank() })
        assertEquals(17, list.items.count { it.hot })
        assertEquals(2132, list.pagination.total)
        assertEquals(base + "page/2/", list.pagination.next)
        assertEquals(20, PageParsers.parseCategories(home).size)
        for (name in listOf("author-87", "tag-mrds")) {
            assertEquals(30, ListParser.parse(read("$name.html"), base).items.size)
        }
        val archives = PageParsers.parseArchives(read("archives.html"), base + "archives.html")
        assertEquals(296, archives.total)
        assertEquals("2026-12", archives.groups.single().month)
        val comments = CommentsParser.parse(read("comments-205386.json"))
        assertEquals(1469, comments.count)
        assertEquals(458, comments.topLevel)
        for (name in listOf("about", "app", "ai")) {
            assertTrue(PageParsers.parseStaticPage(read("page-$name.html"), base).title.isNotBlank())
        }
        val one = DetailParser.parse(read("detail-205386.html"), base + "archives/205386/")
        assertEquals("87", one.authorId)
        assertEquals(9, one.blocks.filterIsInstance<ContentBlock.Image>().size)
        assertEquals(2, one.blocks.filterIsInstance<ContentBlock.Video>().single().sources.size)
        assertTrue(one.blocks.filterIsInstance<ContentBlock.Text>().any { "常见问题" in it.value })
        val two = DetailParser.parse(read("detail-205205-multivideo.html"), base + "archives/205205/")
        assertEquals(listOf("205205001", "205205002"), two.blocks.filterIsInstance<ContentBlock.Video>().map { it.id })
        assertEquals(15, two.blocks.filterIsInstance<ContentBlock.Image>().size)
        for (post in listOf(one, two)) {
            assertTrue(post.filteredNodes > 0)
            assertTrue(post.blocks.none { it is ContentBlock.Missing })
            val text = post.blocks.filterIsInstance<ContentBlock.Text>().joinToString { it.value }
            assertTrue(listOf("推荐浏览器", "关键词：", "热门大赛", "点击可下载").none { it in text })
        }
    }
}
