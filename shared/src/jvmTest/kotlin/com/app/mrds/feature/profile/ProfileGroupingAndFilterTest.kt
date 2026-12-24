package com.app.mrds.feature.profile

import com.app.mrds.core.model.LibraryPost
import com.app.mrds.feature.profile.presentation.epochDayToCivil
import com.app.mrds.feature.profile.presentation.groupHistoryByDay
import com.app.mrds.feature.profile.presentation.libraryFilterMatches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProfileGroupingAndFilterTest {
    private fun item(id: String, lastOpenedMillis: Long?, title: String = id, author: String? = null, categories: List<String> = emptyList()) =
        LibraryPost(
            postId = id,
            title = title,
            author = author,
            coverUrl = null,
            categories = categories,
            favoriteAt = null,
            watchLaterAt = null,
            lastOpenedAt = lastOpenedMillis?.let { Instant.fromEpochMilliseconds(it) },
            updatedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
        )

    @Test
    fun utcPlusEightGroupsTodayYesterdayDayBeforeAndSpecificDate() {
        val items = listOf(
            item("t", 1_798_045_200_000L),       // 2026-12-23 17:00Z -> 12-24 01:00 local (+8)
            item("y", 1_798_041_540_000L),       // 2026-12-23 15:59Z -> 12-23 23:59 local (+8)
            item("d", 1_797_868_800_000L),       // 2026-12-21 16:00Z -> 12-22 00:00 local (+8)
            item("o", 1_797_768_000_000L),       // 2026-12-20 12:00Z -> 12-20 20:00 local (+8)
            item("none", null),
        )
        val groups = groupHistoryByDay(
            items = items,
            nowMillis = 1_798_113_600_000L, // 2026-12-24 12:00Z -> 20:00 local (+8)
            offsetMillis = 8 * 3_600_000,
        )
        assertEquals(listOf("今天", "昨天", "前天", "12月20日"), groups.map { it.first })
        assertEquals(listOf("t"), groups[0].second.map { it.postId })
        assertEquals(listOf("y"), groups[1].second.map { it.postId })
        assertEquals(listOf("d"), groups[2].second.map { it.postId })
        assertEquals(listOf("o"), groups[3].second.map { it.postId })
    }

    @Test
    fun negativeUtcOffsetUsesFloorDivAtMidnightBoundaries() {
        // now = 2026-12-24T05:30Z -> 2026-12-24 00:30 at UTC-5.
        val now = 1_798_090_200_000L
        val groups = groupHistoryByDay(
            items = listOf(
                item("a", 1_798_088_400_000L), // 05:00Z -> local 00:00 -> today
                item("b", 1_798_088_399_000L), // 04:59:59Z -> local 23:59:59 yesterday
            ),
            nowMillis = now,
            offsetMillis = -5 * 3_600_000,
        )
        assertEquals(listOf("今天", "昨天"), groups.map { it.first })
        assertEquals(listOf("a"), groups[0].second.map { it.postId })
        assertEquals(listOf("b"), groups[1].second.map { it.postId })
    }

    @Test
    fun epochDayConversionHandlesEpochPreEpochAndLeapDay() {
        assertEquals(Triple(1970, 1, 1), epochDayToCivil(0L))
        assertEquals(Triple(1969, 12, 31), epochDayToCivil(-1L))
        assertEquals(Triple(2024, 2, 29), epochDayToCivil(19782L))
        assertEquals(Triple(2026, 12, 24), epochDayToCivil(20_811L))
    }

    @Test
    fun libraryFilterMatchesTitleAuthorCategoryAndTrimmedCaseInsensitive() {
        val post = item("p1", 100L, title = "镰仓海岸散步", author = "Chen Studio", categories = listOf("旅行日记", "摄影"))
        assertTrue(libraryFilterMatches(post, ""))
        assertTrue(libraryFilterMatches(post, "   "))
        assertTrue(libraryFilterMatches(post, "  镰仓  "))
        assertTrue(libraryFilterMatches(post, "chen"))
        assertTrue(libraryFilterMatches(post, "旅行"))
        assertFalse(libraryFilterMatches(post, "京都"))
    }
}
