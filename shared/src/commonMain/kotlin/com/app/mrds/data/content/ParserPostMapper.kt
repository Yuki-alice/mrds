package com.app.mrds.data.content

import com.app.mrds.core.model.ArchiveIndexGroup
import com.app.mrds.core.model.ArchiveIndexItem
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.Pagination
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import com.app.mrds.core.parser.ArchivesResult
import com.app.mrds.core.parser.CommentsResult
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.ListResult
import kotlin.time.Instant
import com.app.mrds.core.parser.ArchiveGroup as ParserArchiveGroup
import com.app.mrds.core.parser.ArchiveItem as ParserArchiveItem
import com.app.mrds.core.parser.Category as ParserCategory
import com.app.mrds.core.parser.Comment as ParserComment
import com.app.mrds.core.parser.Link as ParserLink
import com.app.mrds.core.parser.Pagination as ParserPagination
import com.app.mrds.core.parser.PostDetail as ParserPostDetail
import com.app.mrds.core.parser.PostSummary as ParserPostSummary
import com.app.mrds.core.parser.VideoSource as ParserVideoSource

internal fun ListResult.toDomain(): PostPage = PostPage(
    items = items.map { it.toDomain() },
    pagination = pagination.toDomain(),
)

internal fun ParserPagination.toDomain(): Pagination = Pagination(
    current = current,
    total = total,
    nextUrl = next?.trim()?.ifBlank { null },
)

internal fun ParserCategory.toDomain(): Category = Category(
    slug = slug.trim(),
    name = name.trim(),
)

internal fun ParserLink.toDomain(): PostLink = PostLink(
    text = text.trim(),
    url = url.trim(),
)

internal fun ParserPostSummary.toDomain(): PostSummary {
    val label = publishedAt?.trim()?.ifBlank { null }
    return PostSummary(
        id = id.trim(),
        url = url.trim(),
        title = title.trim(),
        author = author?.trim()?.ifBlank { null },
        publishedAt = parseOptionalInstant(label),
        publishedLabel = label,
        categories = categories.mapNotNull { it.trim().ifBlank { null } },
        coverUrl = cover?.trim()?.ifBlank { null },
        hot = hot,
    )
}

internal fun ParserPostDetail.toDomain(): PostDetail {
    val label = publishedAt?.trim()?.ifBlank { null }
    return PostDetail(
        id = id.trim(),
        title = title.trim(),
        author = author?.trim()?.ifBlank { null },
        authorId = authorId?.trim()?.ifBlank { null },
        publishedAt = parseOptionalInstant(label),
        publishedLabel = label,
        categories = categories.map { it.toDomain() },
        tags = tags.map { it.toDomain() },
        blocks = blocks.toDomainBlocks(),
        filteredNodes = filteredNodes,
    )
}

internal fun List<ContentBlock>.toDomainBlocks(): List<PostBlock> {
    val seenMediaIds = HashSet<String>()
    val sourceIdCounts = HashMap<String, Int>()
    this.forEach { block ->
        if (block is ContentBlock.Video) {
            val raw = block.id?.trim()
            if (raw != null && SAFE_ID_REGEX.matches(raw)) {
                sourceIdCounts[raw] = (sourceIdCounts[raw] ?: 0) + 1
            }
        }
    }
    val normalizedMaterials = mapIndexed { blockIndex, block -> ContentIdentity.materialFor(block, blockIndex) }
    val blockOccurrences = ContentIdentity.occurrences(normalizedMaterials)
    val mediaOccurrences = ContentIdentity.mediaOccurrences(normalizedMaterials)
    var mediaCursor = 0
    return mapIndexed { blockIndex, block ->
        val blockMaterial = normalizedMaterials[blockIndex]
        val occurrence = blockOccurrences[blockIndex]
        val blockId = ContentIdentity.blockId(blockMaterial, occurrence)
        when (block) {
            is ContentBlock.Text -> PostBlock.Text(
                blockId = blockId,
                value = block.value,
                kind = block.kind,
            )
            is ContentBlock.Hyperlink -> PostBlock.Hyperlink(
                blockId = blockId,
                label = block.label,
                url = block.url,
            )
            is ContentBlock.Image -> {
                val mediaId = ContentIdentity.imageMediaId(blockMaterial, mediaOccurrences[mediaCursor++])
                PostBlock.Image(
                    blockId = blockId,
                    mediaId = mediaId,
                    url = block.url.trim(),
                    alt = block.alt.trim(),
                )
            }
            is ContentBlock.Video -> {
                val rawId = block.id?.trim()?.takeIf { ContentIdentity.isSafeSourceVideoId(it) }
                val occurrenceForMedia = mediaOccurrences[mediaCursor++]
                val mediaId = rawId?.takeIf { sourceIdCounts[it] == 1 && seenMediaIds.add(it) }
                    ?: ContentIdentity.videoMediaId(blockMaterial, occurrenceForMedia).also { seenMediaIds.add(it) }
                PostBlock.Video(
                    blockId = blockId,
                    mediaId = mediaId,
                    sources = block.sources.map { it.toDomain() },
                )
            }
            is ContentBlock.Missing -> PostBlock.Missing(
                blockId = blockId,
                kind = block.kind,
            )
        }
    }
}

internal fun ParserVideoSource.toDomain(): VideoSource = VideoSource(
    quality = when (quality.trim().lowercase()) {
        "h264" -> VideoQuality.H264
        "h265" -> VideoQuality.H265
        else -> VideoQuality.UNKNOWN
    },
    format = when (type.trim().lowercase()) {
        "hls" -> VideoFormat.HLS
        "mp4" -> VideoFormat.MP4
        else -> VideoFormat.UNKNOWN
    },
    url = url.trim(),
)

internal fun CommentsResult.toDomain(): CommentList = CommentList(
    count = count,
    topLevel = topLevel,
    items = items.map { it.toDomain() },
)

internal fun ParserComment.toDomain(): PostComment {
    val label = date?.trim()?.ifBlank { null }
    return PostComment(
        id = coid.trim(),
        parentId = parent.trim(),
        text = text,
        createdAt = parseOptionalInstant(label),
        createdLabel = label,
        author = author?.trim()?.ifBlank { null },
        avatarUrl = avatar?.trim()?.ifBlank { null },
        isTop = isTop,
        isSystem = isSystem,
        isOfficial = isOfficial,
        isGod = isGod,
        children = children.map { it.toDomain() },
    )
}

internal fun ArchivesResult.toDomain(): ArchiveIndexPage = ArchiveIndexPage(
    groups = groups.map { it.toDomain() },
    total = total,
    pagination = pagination.toDomain(),
)

internal fun ParserArchiveGroup.toDomain(): ArchiveIndexGroup = ArchiveIndexGroup(
    month = month?.trim()?.ifBlank { null },
    label = label.trim(),
    items = items.map { it.toDomain() },
)

internal fun ParserArchiveItem.toDomain(): ArchiveIndexItem = ArchiveIndexItem(
    id = id.trim(),
    url = url.trim(),
    dateLabel = date?.trim()?.ifBlank { null },
    title = title.trim(),
)

private val SAFE_ID_REGEX = Regex("""[A-Za-z0-9._-]+""")
private val SPACE_DATETIME_REGEX = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")

internal fun parseOptionalInstant(raw: String?): Instant? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    Instant.parseOrNull(text)?.let { return it }
    if (SPACE_DATETIME_REGEX.matches(text)) {
        // Site comment/archive timestamps without explicit offset are UTC+8 server time.
        return Instant.parseOrNull(text.replace(' ', 'T') + "+08:00")
    }
    return null
}
