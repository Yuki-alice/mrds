package com.app.mrds.feature.feed

import com.app.mrds.core.ui.component.PostRowStyle
import com.app.mrds.core.ui.component.PostTileStyle
import com.app.mrds.core.ui.component.spec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PostListItemAnatomyTest {
    @Test
    fun allTileStylesUseThreeToTwoCoverRatio() {
        PostTileStyle.entries.forEach { style ->
            assertEquals(1.5f, style.spec().aspectRatio, "Aspect ratio for $style")
        }
    }

    @Test
    fun phoneGridAllowsThreeLinesAndHidesSubCardCategory() {
        assertEquals(3, PostTileStyle.PHONE_FEATURED.spec().titleMaxLines)
        assertEquals(3, PostTileStyle.PHONE.spec().titleMaxLines)
        assertTrue(PostTileStyle.PHONE.spec().hideCategory)
        assertEquals(false, PostTileStyle.PHONE_FEATURED.spec().hideCategory)
        assertEquals(2, PostTileStyle.WIDE.spec().titleMaxLines)
        assertEquals(2, PostTileStyle.DUO.spec().titleMaxLines)
    }

    @Test
    fun wideListRowsAreCompactWithThreeToTwoThumbnailsAndPaneInsetContainer() {
        val wide = PostRowStyle.WIDE.spec()
        assertTrue(wide.verticalPadding.value in 12f..14f)
        val thumbRatio = wide.imageWidth.value / wide.imageHeight.value
        assertTrue(thumbRatio in 1.42f..1.58f, "Wide list thumbnail ratio $thumbRatio")
        assertEquals(0f, PostRowStyle.WIDE_PAGE.spec().horizontalPadding.value)
        assertTrue(PostRowStyle.PANE.spec().outerHorizontalPadding.value >= 4f, "Pane selected surface inset")
    }
}
