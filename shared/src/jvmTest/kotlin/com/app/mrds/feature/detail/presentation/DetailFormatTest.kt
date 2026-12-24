package com.app.mrds.feature.detail.presentation

import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.PostBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DetailFormatTest {
    @Test
    fun formatsIsoDatesAndDetectsInternalPostUrls() {
        assertEquals("2026-12-10 19:50", formatPublishedLabel("2026-12-10T19:50:00+07:00"))
        assertEquals("2026-12-10 19:50", formatPublishedLabel(" 2026-12-10 19:50:00 "))
        assertEquals("今天", formatPublishedLabel("今天"))
        assertEquals(null, formatPublishedLabel(" "))

        assertEquals("165681", articlePostIdFromUrl("https://mrds.com/archives/165681/"))
        assertEquals("165681", articlePostIdFromUrl("/archives/165681/?from=list"))
        assertEquals(null, articlePostIdFromUrl("https://t.me/mrds_fun77"))
        assertEquals(null, articlePostIdFromUrl("https://mrds.com/tag/abc/"))
    }

    @Test
    fun listAndLinkSpacingStaysCompact() {
        val li1 = PostBlock.Text("b1", "甲", "li")
        val li2 = PostBlock.Text("b2", "乙", "li")
        val link = PostBlock.Hyperlink("b3", "链接", "https://mrds.com/archives/1/")
        assertEquals(6.dp, detailBlockTopGap(li1, li2, false, true, false))
        assertEquals(8.dp, detailBlockTopGap(link, li1, false, true, false))
        assertEquals(8.dp, detailBlockTopGap(li1, link, false, true, false))
    }

    @Test
    fun tagSlugExtractsSegmentDecodesPercentEncodingAndFallsBackOnBadUrls() {
        assertEquals("travel", tagSlugFromLink(PostLink("旅行", "https://mrds.com/tag/travel/")))
        assertEquals("旅行", tagSlugFromLink(PostLink("兜底标签", "/tag/%E6%97%85%E8%A1%8C/?page=2#top")))
        assertEquals("日本旅行", tagSlugFromLink(PostLink("日本旅行", "https://mrds.com/tag/%E6%97%A5%E6%9C%AC%E6%97%85%E8%A1%8C")))
        assertEquals("兜底标签", tagSlugFromLink(PostLink("  兜底标签  ", "https://mrds.com/tag/%ZZ/")))
        assertEquals("兜底标签", tagSlugFromLink(PostLink("兜底标签", "https://mrds.com/archives/123/")))
        assertEquals("兜底标签", tagSlugFromLink(PostLink("兜底标签", "https://mrds.com/tag/")))
    }

    @Test
    fun imageAspectRatioRejectsInvalidSizesAndClampsExtremes() {
        assertEquals(1.5f, coerceImageAspectRatio(1200, 800))
        assertNull(coerceImageAspectRatio(0, 100))
        assertNull(coerceImageAspectRatio(100, 0))
        assertNull(coerceImageAspectRatio(-10, 100))
        assertEquals(4f, coerceImageAspectRatio(10_000, 100))
        assertEquals(0.2f, coerceImageAspectRatio(100, 10_000))
    }

    @Test
    fun imageAspectRatioCacheKeepsLastValidRatioOnInvalidUpdate() {
        val key = "unit-test-aspect-ratio-key"
        try {
            assertNull(ArticleImageAspectRatioCache.ratioFor(key))
            assertEquals(1.5f, ArticleImageAspectRatioCache.record(key, 600, 400))
            assertNull(ArticleImageAspectRatioCache.record(key, 0, 400))
            assertEquals(1.5f, ArticleImageAspectRatioCache.ratioFor(key))
        } finally {
            ArticleImageAspectRatioCache.remove(key)
        }
    }
}
