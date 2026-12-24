package com.app.mrds.core.ui.component

import kotlin.test.Test
import kotlin.test.assertEquals

class PostCardMetaTest {
    @Test
    fun cardTimeLabelCompactsIsoAndChineseDatesAndKeepsRelativeLabels() {
        assertEquals("2026-12-10", formatCardTimeLabel("2026-12-10T19:50:00+07:00"))
        assertEquals("2026-12-21", formatCardTimeLabel("2026 年 12 月 21 日"))
        assertEquals("2026-01-05", formatCardTimeLabel("2026年1月5日 • "))
        assertEquals("今天", formatCardTimeLabel("今天"))
        assertEquals("12 分钟前", formatCardTimeLabel("12 分钟前"))
        assertEquals(null, formatCardTimeLabel("  "))
        assertEquals("12-10", formatCompactCardTimeLabel("2026-12-10T19:50:00+07:00"))
        assertEquals("今天", formatCompactCardTimeLabel("今天"))
    }
}
