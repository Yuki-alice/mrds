package com.app.mrds.core.domain

import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun getFavoritesStream(): Flow<List<LibraryPost>>

    fun getWatchLaterStream(): Flow<List<LibraryPost>>

    fun getHistoryStream(): Flow<List<LibraryPost>>

    fun getLibraryPostStream(postId: String): Flow<LibraryPost?>

    suspend fun toggleFavorite(post: PostSummary): Boolean

    suspend fun setFavorite(post: PostSummary, favorite: Boolean)

    suspend fun toggleWatchLater(post: PostSummary): Boolean

    suspend fun setWatchLater(post: PostSummary, watchLater: Boolean)

    suspend fun recordHistory(post: PostSummary)

    suspend fun removeHistory(postId: String)

    suspend fun clearHistory()

    fun getReadingAnchorStream(postId: String): Flow<ReadingAnchor?>

    suspend fun getReadingAnchor(postId: String): ReadingAnchor?

    suspend fun saveReadingAnchor(anchor: ReadingAnchor)

    suspend fun clearReadingAnchor(postId: String)

    suspend fun getPlaybackCheckpoint(postId: String, mediaId: String): PlaybackCheckpoint?

    suspend fun savePlaybackCheckpoint(checkpoint: PlaybackCheckpoint)

    suspend fun clearPlaybackCheckpoint(postId: String, mediaId: String)
}
