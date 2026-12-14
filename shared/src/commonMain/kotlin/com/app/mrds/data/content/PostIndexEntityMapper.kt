package com.app.mrds.data.content

import com.app.mrds.core.database.PostIndexEntry
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostSummary
import kotlin.time.Instant

internal fun PostIndexEntry.toDomain(): PostSummary = PostSummary(
    id = postId,
    url = "/archives/$postId/",
    title = title,
    author = author,
    publishedAt = null,
    publishedLabel = null,
    categories = category?.split(',')?.mapNotNull { it.trim().ifBlank { null } }.orEmpty(),
    coverUrl = null,
    hot = false,
)

internal fun PostDetail.toIndexEntry(indexedAt: Instant): PostIndexEntry = PostIndexEntry(
    postId = id,
    title = title,
    author = author,
    category = categories.mapNotNull { it.name.trim().ifBlank { null } }.joinToString(",").ifBlank { null },
    indexedAtEpochMillis = indexedAt.toEpochMilliseconds(),
)
