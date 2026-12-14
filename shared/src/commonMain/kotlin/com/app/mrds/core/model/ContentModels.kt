package com.app.mrds.core.model

import kotlin.time.Instant

data class Category(
    val slug: String,
    val name: String,
)

data class PostLink(
    val text: String,
    val url: String,
)

data class PostSummary(
    val id: String,
    val url: String,
    val title: String,
    val author: String?,
    val publishedAt: Instant?,
    val publishedLabel: String?,
    val categories: List<String>,
    val coverUrl: String?,
    val hot: Boolean,
)

data class Pagination(
    val current: Int?,
    val total: Int?,
    val nextUrl: String?,
)

data class PostPage(
    val items: List<PostSummary>,
    val pagination: Pagination,
)

enum class VideoQuality {
    H264,
    H265,
    UNKNOWN,
}

enum class VideoFormat {
    HLS,
    MP4,
    UNKNOWN,
}

data class VideoSource(
    val quality: VideoQuality,
    val format: VideoFormat,
    val url: String,
)

sealed interface PostBlock {
    val blockId: String

    data class Text(
        override val blockId: String,
        val value: String,
        val kind: String,
    ) : PostBlock

    data class Hyperlink(
        override val blockId: String,
        val label: String,
        val url: String,
    ) : PostBlock

    data class Image(
        override val blockId: String,
        val mediaId: String,
        val url: String,
        val alt: String,
    ) : PostBlock

    data class Video(
        override val blockId: String,
        val mediaId: String,
        val sources: List<VideoSource>,
    ) : PostBlock

    data class Missing(
        override val blockId: String,
        val kind: String,
    ) : PostBlock
}

data class PostDetail(
    val id: String,
    val title: String,
    val author: String?,
    val authorId: String?,
    val publishedAt: Instant?,
    val publishedLabel: String?,
    val categories: List<Category>,
    val tags: List<PostLink>,
    val blocks: List<PostBlock>,
    val filteredNodes: Int,
)

data class PostComment(
    val id: String,
    val parentId: String,
    val text: String,
    val createdAt: Instant?,
    val createdLabel: String?,
    val author: String?,
    val avatarUrl: String?,
    val isTop: Boolean,
    val isSystem: Boolean,
    val isOfficial: Boolean,
    val isGod: Boolean,
    val children: List<PostComment>,
)

data class CommentList(
    val count: Int,
    val topLevel: Int,
    val items: List<PostComment>,
)

data class ArchiveIndexItem(
    val id: String,
    val url: String,
    val dateLabel: String?,
    val title: String,
)

data class ArchiveIndexGroup(
    val month: String?,
    val label: String,
    val items: List<ArchiveIndexItem>,
)

data class ArchiveIndexPage(
    val groups: List<ArchiveIndexGroup>,
    val total: Int,
    val pagination: Pagination,
)
