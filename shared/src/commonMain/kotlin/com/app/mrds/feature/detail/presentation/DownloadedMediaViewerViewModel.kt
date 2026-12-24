package com.app.mrds.feature.detail.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.LocalPlaybackUriResolver
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerImage
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerVideo
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal class DownloadedMediaViewerViewModel(
    private val downloadRepository: DownloadRepository,
    private val archiveFileSystem: ArchiveFileSystem,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val postId: String,
    mediaId: String,
    isVideo: Boolean,
    private val localPlaybackUriResolver: LocalPlaybackUriResolver? = null,
) : BaseViewModel<DownloadedMediaViewerUiAction, DownloadedMediaViewerUiState, DownloadedMediaViewerUiEffect>(
    DownloadedMediaViewerUiState(postId = postId, mediaId = mediaId, isVideo = isVideo),
) {
    private var loadJob: Job? = null
    private var videoSwitchJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                val scale = prefs.tallImageDoubleTapScale.coerceIn(1.5f, 4.0f)
                if (currentState.tallImageDoubleTapScale != scale) {
                    updateState { copy(tallImageDoubleTapScale = scale) }
                }
            }
        }
    }

    override fun onAction(action: DownloadedMediaViewerUiAction) {
        when (action) {
            DownloadedMediaViewerUiAction.Retry -> load()
            is DownloadedMediaViewerUiAction.SelectVideo -> selectVideo(action.mediaId)
            is DownloadedMediaViewerUiAction.SaveVideoCheckpoint -> {
                if (!currentState.isVideo || action.mediaId != currentState.mediaId) return
                viewModelScope.launch {
                    libraryRepository.savePlaybackCheckpoint(
                        PlaybackCheckpoint(
                            postId = currentState.postId,
                            mediaId = action.mediaId,
                            positionMs = action.positionMs.coerceAtLeast(0L),
                            playWhenReady = action.playing,
                        ),
                    )
                }
            }
            is DownloadedMediaViewerUiAction.ClearVideoCheckpoint -> {
                if (!currentState.isVideo || action.mediaId != currentState.mediaId) return
                viewModelScope.launch {
                    libraryRepository.clearPlaybackCheckpoint(currentState.postId, action.mediaId)
                }
            }
        }
    }

    private fun load() {
        if (loadJob?.isActive == true) return
        val requestedMediaId = currentState.mediaId
        loadJob = launchGuarded(
            onStart = { updateState { copy(isLoading = true, errorMessage = null) } },
            onError = { error ->
                updateState { copy(isLoading = false, errorMessage = error.toUserMessage()) }
            },
        ) {
            val content = downloadRepository.loadOfflinePost(postId)
            val asset = content?.assets?.get(requestedMediaId)
            if (content == null || asset == null) {
                updateState { copy(isLoading = false, errorMessage = "找不到该本地媒体文件") }
                return@launchGuarded
            }
            val absolutePath = archiveFileSystem.resolveAbsolutePath(asset.relativePath)

            // 同一归档的照片按原文 block 顺序排页，进入时定位到被点击的那一张。
            val images = if (asset.kind == ArchiveAssetKind.IMAGE) {
                content.post.blocks.orEmpty()
                    .filterIsInstance<PostBlock.Image>()
                    .mapNotNull { block ->
                        val imageAsset = content.assets[block.mediaId] ?: return@mapNotNull null
                        if (imageAsset.kind != ArchiveAssetKind.IMAGE) return@mapNotNull null
                        val path = runCatching { archiveFileSystem.resolveAbsolutePath(imageAsset.relativePath) }
                            .getOrNull() ?: return@mapNotNull null
                        DownloadedViewerImage(mediaId = imageAsset.mediaId, absolutePath = path)
                    }
                    .ifEmpty { listOf(DownloadedViewerImage(asset.mediaId, absolutePath)) }
            } else {
                emptyList()
            }

            val videos = if (asset.kind != ArchiveAssetKind.IMAGE) {
                buildDownloadedVideos(content.assets, content.post.blocks.orEmpty())
                    .toMutableList()
                    .apply {
                        if (none { it.mediaId == asset.mediaId }) {
                            add(DownloadedViewerVideo(asset.mediaId, absolutePath, playableUri(asset, absolutePath)))
                        }
                    }
                    .toList()
            } else {
                emptyList()
            }

            val initialIndex = images.indexOfFirst { it.mediaId == asset.mediaId }.coerceAtLeast(0)
            val initialVideo = videos.firstOrNull { it.mediaId == asset.mediaId }
            val resolvedMediaId = initialVideo?.mediaId ?: asset.mediaId
            val resolvedPath = initialVideo?.absolutePath ?: absolutePath
            val startPositionMs = if (asset.kind != ArchiveAssetKind.IMAGE) {
                loadCheckpointPosition(resolvedMediaId)
            } else {
                0L
            }

            updateState {
                copy(
                    title = content.post.title,
                    mediaId = resolvedMediaId,
                    isVideo = asset.kind != ArchiveAssetKind.IMAGE,
                    absolutePath = resolvedPath,
                    images = images,
                    initialIndex = initialIndex,
                    videos = videos,
                    videoStartPositionMs = startPositionMs,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        }
    }

    private suspend fun buildDownloadedVideos(
        assets: Map<String, ArchiveAsset>,
        blocks: List<PostBlock>,
    ): List<DownloadedViewerVideo> {
        val ordered = LinkedHashMap<String, DownloadedViewerVideo>()
        blocks.filterIsInstance<PostBlock.Video>().forEach { block ->
            val asset = assets[block.mediaId] ?: return@forEach
            if (asset.kind == ArchiveAssetKind.IMAGE || block.mediaId in ordered) return@forEach
            val path = runCatching { archiveFileSystem.resolveAbsolutePath(asset.relativePath) }.getOrNull()
                ?: return@forEach
            ordered[asset.mediaId] = DownloadedViewerVideo(asset.mediaId, path, playableUri(asset, path))
        }
        assets.values.forEach { asset ->
            if (asset.kind == ArchiveAssetKind.IMAGE || asset.mediaId in ordered) return@forEach
            val path = runCatching { archiveFileSystem.resolveAbsolutePath(asset.relativePath) }.getOrNull()
                ?: return@forEach
            ordered[asset.mediaId] = DownloadedViewerVideo(asset.mediaId, path, playableUri(asset, path))
        }
        return ordered.values.toList()
    }

    private fun selectVideo(mediaId: String) {
        videoSwitchJob?.cancel()
        if (!currentState.isVideo || mediaId == currentState.mediaId) return
        val target = currentState.videos.firstOrNull { it.mediaId == mediaId } ?: return
        videoSwitchJob = launchGuarded(
            onError = { error ->
                updateState {
                    copy(
                        mediaId = target.mediaId,
                        absolutePath = target.absolutePath,
                        videoStartPositionMs = 0L,
                        isVideo = true,
                    )
                }
                emitError(error)
            },
        ) {
            val positionMs = libraryRepository.getPlaybackCheckpoint(currentState.postId, target.mediaId)
                ?.positionMs ?: 0L
            currentCoroutineContext().ensureActive()
            updateState {
                copy(
                    mediaId = target.mediaId,
                    absolutePath = target.absolutePath,
                    isVideo = true,
                    videoStartPositionMs = positionMs.coerceAtLeast(0L),
                )
            }
        }
    }

    private fun playableUri(asset: ArchiveAsset, absolutePath: String): String? =
        localPlaybackUriResolver?.overrideLocalVideoUri(absolutePath, asset.kind == ArchiveAssetKind.VIDEO_HLS)
            ?: absolutePath.toFileUri()

    private suspend fun loadCheckpointPosition(mediaId: String): Long = runCatching {
        libraryRepository.getPlaybackCheckpoint(currentState.postId, mediaId)?.positionMs
    }.getOrNull()?.coerceAtLeast(0L) ?: 0L
}
