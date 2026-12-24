package com.app.mrds.feature.feed

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.ui.component.postMetaAnnotatedString
import com.app.mrds.core.ui.component.postMetaSegments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PostMetaFormatTest {
    private val full = PostSummary(
        id = "p1",
        url = "/archives/p1/",
        title = "标题",
        author = "林屿",
        publishedAt = null,
        publishedLabel = "12 分钟前",
        categories = listOf("旅行"),
        coverUrl = null,
        hot = false,
    )

    @Test
    fun segmentsFollowAuthorTimeCategoryOrderAndSkipMissingFields() {
        assertEquals(listOf("林屿", "12 分钟前", "旅行"), postMetaSegments(full))
        assertEquals("林屿 · 12 分钟前 · 旅行", postMetaSegments(full).joinToString(" · "))
        assertEquals(listOf("12 分钟前", "旅行"), postMetaSegments(full.copy(author = "  ")))
        assertEquals(listOf("旅行"), postMetaSegments(full.copy(author = null, publishedLabel = null)))
        assertEquals(emptyList(), postMetaSegments(full.copy(author = null, publishedLabel = null, categories = emptyList())))
    }

    @Test
    fun hideCategoryAndCompactDateAreRespected() {
        assertEquals(listOf("林屿", "12 分钟前"), postMetaSegments(full, hideCategory = true))
        val iso = full.copy(publishedLabel = "2026-12-10T19:50:00+07:00")
        assertEquals(listOf("林屿", "2026-12-10", "旅行"), postMetaSegments(iso))
        assertEquals(listOf("林屿", "12-10", "旅行"), postMetaSegments(iso, shortDate = true))
        val siteBrand = full.copy(categories = listOf("每日大赛", "摄影"))
        assertEquals("摄影", postMetaSegments(siteBrand).last())
    }

    @Test
    fun annotatedMetaIsSingleTextWithCategorySpanOnlyOnCategory() {
        val primary = Color(0xFF006956)
        val base = Color(0xFF646D69)
        val annotated = postMetaAnnotatedString(full, hideCategory = false, shortDate = false, primaryColor = primary, baseColor = base)
        assertEquals("林屿 · 12 分钟前 · 旅行", annotated?.text)
        val spans = annotated!!.spanStyles
        assertEquals(base, spans.first().item.color)
        assertEquals(primary, spans.last().item.color)
        assertEquals(FontWeight.Medium, spans.last().item.fontWeight)
        assertEquals("旅行", annotated.text.substring(spans.last().start, spans.last().end))
        assertEquals(null, postMetaAnnotatedString(full.copy(author = null, publishedLabel = null, categories = emptyList()), false, false, primary, base))
    }
}
