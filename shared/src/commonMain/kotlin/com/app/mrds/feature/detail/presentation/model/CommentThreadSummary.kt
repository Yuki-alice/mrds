package com.app.mrds.feature.detail.presentation.model

import com.app.mrds.core.model.PostComment

/** Counts every nested descendant reply, not only direct children. */
internal fun countDescendantReplies(comment: PostComment): Int =
    comment.children.size + comment.children.sumOf(::countDescendantReplies)

/** Root comments stay collapsed to a short preview until the reader asks for the rest. */
internal fun previewRootComments(
    items: List<PostComment>,
    expanded: Boolean,
    limit: Int = 3,
): List<PostComment> = if (expanded) items else items.take(limit.coerceAtLeast(0))

internal enum class CommentBadge {
    AUTHOR,
    OFFICIAL,
    TOP,
    GOD,
    SYSTEM,
}

/** Highest-value badges only, capped at two so metadata never crowds out timestamps. */
internal fun commentBadges(comment: PostComment, postAuthor: String?): List<CommentBadge> {
    val author = comment.author?.trim().orEmpty()
    val authorName = postAuthor?.trim().orEmpty()
    val isAuthor = author.isNotEmpty() && authorName.isNotEmpty() &&
        authorName != "匿名" && author == authorName
    return buildList {
        if (isAuthor) add(CommentBadge.AUTHOR)
        if (comment.isOfficial) add(CommentBadge.OFFICIAL)
        if (comment.isTop) add(CommentBadge.TOP)
        if (comment.isGod) add(CommentBadge.GOD)
        if (comment.isSystem) add(CommentBadge.SYSTEM)
    }.take(2)
}

internal fun commentBadgeLabel(badge: CommentBadge): String = when (badge) {
    CommentBadge.AUTHOR -> "作者"
    CommentBadge.OFFICIAL -> "官方"
    CommentBadge.TOP -> "置顶"
    CommentBadge.GOD -> "神评"
    CommentBadge.SYSTEM -> "系统"
}
