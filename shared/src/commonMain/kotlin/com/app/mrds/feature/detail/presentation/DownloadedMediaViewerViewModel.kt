package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import com.app.mrds.feature.detail.presentation.model.DownloadedViewerImage
import kotlinx.coroutines.Job

internal class DownloadedMediaViewerViewModel(
    private val downloadRepository: DownloadRepository,
    private val archiveFileSystem: ArchiveFileSystem,
    private val postId: String,
    private val mediaId: String,
    private val isVideo: Boolean,
) : BaseViewModel<DownloadedMediaViewerUiAction, DownloadedMediaViewerUiState, DownloadedMediaViewerUiEffect>(
    DownloadedMediaViewerUiState(postId = postId, mediaId = mediaId, isVideo = isVideo),
) {
    private var loadJob: Job? = null

    init {
        load()
    }

    override fun onAction(action: DownloadedMediaViewerUiAction) {
        when (action) {
            DownloadedMediaViewerUiAction.Retry -> load()
        }
    }

    private fun load() {
        if (loadJob?.isActive == true) return
        loadJob = launchGuarded(
            onStart = { updateState { copy(isLoading = true, errorMessage = null) } },
            onError = { error ->
                updateState { copy(isLoading = false, errorMessage = error.toUserMessage()) }
            },
        ) {
            val content = downloadRepository.loadOfflinePost(postId)
            val asset = content?.assets?.get(mediaId)
            if (asset == null) {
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
                    .ifEmpty { listOf(DownloadedViewerImage(mediaId, absolutePath)) }
            } else {
                emptyList()
            }
            val initialIndex = images.indexOfFirst { it.mediaId == mediaId }.coerceAtLeast(0)

            updateState {
                copy(
                    title = content.post.title,
                    isVideo = asset.kind != ArchiveAssetKind.IMAGE,
                    absolutePath = absolutePath,
                    images = images,
                    initialIndex = initialIndex,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        }
    }
}
