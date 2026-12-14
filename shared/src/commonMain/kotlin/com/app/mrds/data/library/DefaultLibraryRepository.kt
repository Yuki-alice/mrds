package com.app.mrds.data.library

import com.app.mrds.core.database.LibraryDao
import com.app.mrds.core.database.PlaybackDao
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

internal class DefaultLibraryRepository(
    private val libraryDao: LibraryDao,
    private val playbackDao: PlaybackDao,
    private val clock: Clock = Clock.System,
) : LibraryRepository {
    private val mutationMutex = Mutex()

    override fun getFavoritesStream(): Flow<List<LibraryPost>> =
        libraryDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    override fun getWatchLaterStream(): Flow<List<LibraryPost>> =
        libraryDao.observeWatchLater().map { list -> list.map { it.toDomain() } }

    override fun getHistoryStream(): Flow<List<LibraryPost>> =
        libraryDao.observeHistory().map { list -> list.map { it.toDomain() } }

    override fun getLibraryPostStream(postId: String): Flow<LibraryPost?> =
        libraryDao.observeLibraryPost(postId).map { it?.toDomain() }

    override suspend fun toggleFavorite(post: PostSummary): Boolean = mutationMutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val existing = libraryDao.findLibraryPost(post.id)
        val nextFavorite = existing?.favoriteAtEpochMillis == null
        updateFlagsLocked(
            post = post,
            existing = existing,
            favoriteAt = if (nextFavorite) existing?.favoriteAtEpochMillis ?: now else null,
            watchLaterAt = existing?.watchLaterAtEpochMillis,
            lastOpenedAt = existing?.lastOpenedAtEpochMillis,
            now = now,
        )
        nextFavorite
    }

    override suspend fun setFavorite(post: PostSummary, favorite: Boolean): Unit = mutationMutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val existing = libraryDao.findLibraryPost(post.id)
        updateFlagsLocked(
            post = post,
            existing = existing,
            favoriteAt = if (favorite) existing?.favoriteAtEpochMillis ?: now else null,
            watchLaterAt = existing?.watchLaterAtEpochMillis,
            lastOpenedAt = existing?.lastOpenedAtEpochMillis,
            now = now,
        )
    }

    override suspend fun toggleWatchLater(post: PostSummary): Boolean = mutationMutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val existing = libraryDao.findLibraryPost(post.id)
        val nextWatchLater = existing?.watchLaterAtEpochMillis == null
        updateFlagsLocked(
            post = post,
            existing = existing,
            favoriteAt = existing?.favoriteAtEpochMillis,
            watchLaterAt = if (nextWatchLater) existing?.watchLaterAtEpochMillis ?: now else null,
            lastOpenedAt = existing?.lastOpenedAtEpochMillis,
            now = now,
        )
        nextWatchLater
    }

    override suspend fun setWatchLater(post: PostSummary, watchLater: Boolean): Unit = mutationMutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val existing = libraryDao.findLibraryPost(post.id)
        updateFlagsLocked(
            post = post,
            existing = existing,
            favoriteAt = existing?.favoriteAtEpochMillis,
            watchLaterAt = if (watchLater) existing?.watchLaterAtEpochMillis ?: now else null,
            lastOpenedAt = existing?.lastOpenedAtEpochMillis,
            now = now,
        )
    }

    override suspend fun recordHistory(post: PostSummary): Unit = mutationMutex.withLock {
        val now = clock.now().toEpochMilliseconds()
        val existing = libraryDao.findLibraryPost(post.id)
        updateFlagsLocked(
            post = post,
            existing = existing,
            favoriteAt = existing?.favoriteAtEpochMillis,
            watchLaterAt = existing?.watchLaterAtEpochMillis,
            lastOpenedAt = now,
            now = now,
        )
    }

    override suspend fun removeHistory(postId: String): Unit = mutationMutex.withLock {
        libraryDao.clearHistoryAndPrune(postId, clock.now().toEpochMilliseconds())
    }

    override suspend fun clearHistory(): Unit = mutationMutex.withLock {
        libraryDao.clearAllHistoryAndPrune(clock.now().toEpochMilliseconds())
    }

    override fun getReadingAnchorStream(postId: String): Flow<ReadingAnchor?> =
        libraryDao.observeReadingAnchor(postId).map { it?.toDomain() }

    override suspend fun getReadingAnchor(postId: String): ReadingAnchor? =
        libraryDao.findReadingAnchor(postId)?.toDomain()

    override suspend fun saveReadingAnchor(anchor: ReadingAnchor) {
        libraryDao.upsertReadingAnchor(anchor.toEntity())
    }

    override suspend fun clearReadingAnchor(postId: String) {
        libraryDao.deleteReadingAnchor(postId)
    }

    override suspend fun getPlaybackCheckpoint(postId: String, mediaId: String): PlaybackCheckpoint? =
        playbackDao.find(postId, mediaId)?.toDomain()

    override suspend fun savePlaybackCheckpoint(checkpoint: PlaybackCheckpoint) {
        playbackDao.save(checkpoint.toEntity())
    }

    override suspend fun clearPlaybackCheckpoint(postId: String, mediaId: String) {
        playbackDao.clear(postId, mediaId)
    }

    private suspend fun updateFlagsLocked(
        post: PostSummary,
        existing: com.app.mrds.core.database.LibraryPostEntity?,
        favoriteAt: Long?,
        watchLaterAt: Long?,
        lastOpenedAt: Long?,
        now: Long,
    ) {
        if (favoriteAt == null && watchLaterAt == null && lastOpenedAt == null) {
            if (existing != null) {
                libraryDao.deleteLibraryPost(post.id)
            }
            return
        }
        libraryDao.upsertLibraryPost(
            post.toMergedEntity(
                existing = existing,
                favoriteAt = favoriteAt,
                watchLaterAt = watchLaterAt,
                lastOpenedAt = lastOpenedAt,
                updatedAt = now,
            ),
        )
    }
}
