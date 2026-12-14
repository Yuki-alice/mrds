package com.app.mrds.data.library

import com.app.mrds.core.database.LibraryPostEntity
import com.app.mrds.core.database.PlaybackProgress
import com.app.mrds.core.database.ReadingAnchorEntity
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import kotlin.time.Instant

internal fun LibraryPostEntity.toDomain(): LibraryPost = LibraryPost(
    postId = postId,
    title = title,
    author = author,
    coverUrl = coverUrl,
    categories = categoriesText?.split(',')?.mapNotNull { it.trim().ifBlank { null } }.orEmpty(),
    favoriteAt = favoriteAtEpochMillis?.let(Instant::fromEpochMilliseconds),
    watchLaterAt = watchLaterAtEpochMillis?.let(Instant::fromEpochMilliseconds),
    lastOpenedAt = lastOpenedAtEpochMillis?.let(Instant::fromEpochMilliseconds),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis),
)

internal fun LibraryPost.toEntity(): LibraryPostEntity = LibraryPostEntity(
    postId = postId,
    title = title,
    author = author,
    coverUrl = coverUrl,
    categoriesText = categories.mapNotNull { it.trim().ifBlank { null } }.joinToString(",").ifBlank { null },
    favoriteAtEpochMillis = favoriteAt?.toEpochMilliseconds(),
    watchLaterAtEpochMillis = watchLaterAt?.toEpochMilliseconds(),
    lastOpenedAtEpochMillis = lastOpenedAt?.toEpochMilliseconds(),
    updatedAtEpochMillis = updatedAt.toEpochMilliseconds(),
)

internal fun PostSummary.toMergedEntity(
    existing: LibraryPostEntity?,
    favoriteAt: Long? = existing?.favoriteAtEpochMillis,
    watchLaterAt: Long? = existing?.watchLaterAtEpochMillis,
    lastOpenedAt: Long? = existing?.lastOpenedAtEpochMillis,
    updatedAt: Long,
): LibraryPostEntity = LibraryPostEntity(
    postId = id,
    title = title,
    author = author ?: existing?.author,
    coverUrl = coverUrl ?: existing?.coverUrl,
    categoriesText = categories.mapNotNull { it.trim().ifBlank { null } }.joinToString(",").ifBlank { null }
        ?: existing?.categoriesText,
    favoriteAtEpochMillis = favoriteAt,
    watchLaterAtEpochMillis = watchLaterAt,
    lastOpenedAtEpochMillis = lastOpenedAt,
    updatedAtEpochMillis = updatedAt,
)

internal fun ReadingAnchorEntity.toDomain(): ReadingAnchor = ReadingAnchor(
    postId = postId,
    blockId = blockId,
    offsetFraction = offsetFraction.coerceIn(0f, 1f),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis),
)

internal fun ReadingAnchor.toEntity(updatedAtEpochMillis: Long = updatedAt.toEpochMilliseconds()): ReadingAnchorEntity =
    ReadingAnchorEntity(
        postId = postId,
        blockId = blockId,
        offsetFraction = offsetFraction.coerceIn(0f, 1f),
        updatedAtEpochMillis = updatedAtEpochMillis,
    )

internal fun PlaybackProgress.toDomain(): PlaybackCheckpoint = PlaybackCheckpoint(
    postId = postId,
    mediaId = mediaId,
    positionMs = positionMs,
    playWhenReady = playWhenReady,
)

internal fun PlaybackCheckpoint.toEntity(): PlaybackProgress = PlaybackProgress(
    postId = postId,
    mediaId = mediaId,
    positionMs = positionMs,
    playWhenReady = playWhenReady,
)
