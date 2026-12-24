package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.model.PostComment
import com.app.mrds.feature.detail.presentation.model.CommentBadge
import com.app.mrds.feature.detail.presentation.model.commentBadgeLabel
import com.app.mrds.feature.detail.presentation.model.commentBadges
import com.app.mrds.feature.detail.presentation.model.countDescendantReplies
import com.app.mrds.feature.detail.presentation.model.previewRootComments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommentDensityModelTest {
    @Test
    fun descendantReplyCountIncludesGrandchildrenAndGreatGrandchildren() {
        val leaf = comment("leaf-1", author = "乙")
        val grandchild = comment("grand-1", author = "丙", children = listOf(leaf))
        val childA = comment("child-a", author = "丁", children = listOf(grandchild))
        val childB = comment("child-b", author = "戊")
        val root = comment("root", author = "甲", children = listOf(childA, childB))

        assertEquals(4, countDescendantReplies(root))
        assertEquals(1, countDescendantReplies(grandchild))
        assertEquals(0, countDescendantReplies(leaf))
    }

    @Test
    fun rootPreviewDefaultsToThreeItemsAndExpandsToAll() {
        val items = (1..7).map { comment("c$it", author = "用户$it") }

        assertEquals(listOf("c1", "c2", "c3"), previewRootComments(items, expanded = false).map { it.id })
        assertEquals(items.map { it.id }, previewRootComments(items, expanded = true).map { it.id })
        assertEquals(
            listOf("c1"),
            previewRootComments(items.take(1), expanded = false).map { it.id },
        )
        assertTrue(previewRootComments(emptyList(), expanded = false).isEmpty())
    }

    @Test
    fun badgesFollowPriorityAndNeverExceedTwo() {
        val allFlags = comment(
            "full",
            author = "作者君",
            isTop = true,
            isOfficial = true,
            isGod = true,
            isSystem = true,
        )
        assertEquals(
            listOf(CommentBadge.AUTHOR, CommentBadge.OFFICIAL),
            commentBadges(allFlags, postAuthor = "作者君"),
        )
        assertEquals(
            listOf(CommentBadge.OFFICIAL, CommentBadge.TOP),
            commentBadges(allFlags, postAuthor = "其他人"),
        )

        val godAndSystem = comment("gs", author = "某", isGod = true, isSystem = true, isTop = false)
        assertEquals(listOf(CommentBadge.GOD, CommentBadge.SYSTEM), commentBadges(godAndSystem, null))
        assertEquals(emptyList(), commentBadges(comment("plain", author = "甲"), "匿名"))
        assertEquals("神评", commentBadgeLabel(CommentBadge.GOD))
        assertEquals("官方", commentBadgeLabel(CommentBadge.OFFICIAL))
        assertEquals("作者", commentBadgeLabel(CommentBadge.AUTHOR))
    }

    private fun comment(
        id: String,
        author: String,
        children: List<PostComment> = emptyList(),
        isTop: Boolean = false,
        isOfficial: Boolean = false,
        isGod: Boolean = false,
        isSystem: Boolean = false,
    ) = PostComment(
        id = id,
        parentId = "",
        text = "短评$id",
        createdAt = null,
        createdLabel = "1 分钟前",
        author = author,
        avatarUrl = null,
        isTop = isTop,
        isSystem = isSystem,
        isOfficial = isOfficial,
        isGod = isGod,
        children = children,
    )
}
