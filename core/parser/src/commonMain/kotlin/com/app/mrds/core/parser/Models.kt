package com.app.mrds.core.parser

data class PostSummary(
    val id: String,
    val url: String,
    val title: String,
    val author: String?,
    val publishedAt: String?,
    val categories: List<String>,
    val cover: String?,
    val hot: Boolean,
)

data class Pagination(
    val current: Int?,
    val total: Int?,
    val next: String?,
)

data class ListResult(
    val items: List<PostSummary>,
    val pagination: Pagination,
)

data class Category(val slug: String, val name: String)

data class VideoSource(
    val quality: String, // h264 / h265
    val type: String,    // hls / mp4
    val url: String,
)

/** Source order includes repeated images and unreadable media. */
sealed interface ContentBlock {
    data class Text(val value: String, val kind: String) : ContentBlock
    data class Hyperlink(val label: String, val url: String) : ContentBlock
    data class Image(val url: String, val alt: String) : ContentBlock
    data class Video(val id: String?, val sources: List<VideoSource>) : ContentBlock
    data class Missing(val kind: String) : ContentBlock
}

data class PostDetail(
    val id: String,
    val title: String,
    val author: String?,
    val authorId: String?,
    val publishedAt: String?,
    val categories: List<Category>,
    val tags: List<Link>,
    val blocks: List<ContentBlock>,
    val filteredNodes: Int,
)

data class ArchiveItem(val id: String, val url: String, val date: String?, val title: String)
data class ArchiveGroup(val month: String?, val label: String, val items: List<ArchiveItem>)
data class ArchivesResult(val groups: List<ArchiveGroup>, val total: Int, val pagination: Pagination)

data class Comment(
    val coid: String,
    val parent: String,
    val text: String,
    val date: String?,
    val author: String?,
    val avatar: String?,
    val isTop: Boolean,
    val isSystem: Boolean,
    val isOfficial: Boolean,
    val isGod: Boolean,
    val children: List<Comment>,
)

data class CommentsResult(val count: Int, val topLevel: Int, val items: List<Comment>)

data class Link(val text: String, val url: String)
data class StaticPage(
    val title: String,
    val url: String,
    val images: List<String>,
    val links: List<Link>,
    val downloads: List<Link>,
    val contentText: String,
)
