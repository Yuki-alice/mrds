package com.app.mrds.feature.detail.presentation

import androidx.lifecycle.viewModelScope
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.LocalPlaybackUriResolver
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoResumeMode
import com.app.mrds.core.mvi.BaseViewModel
import com.app.mrds.core.ui.component.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlin.time.Clock

internal class DetailViewModel(
    private val contentRepository: ContentRepository,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: Clock,
    postId: String,
    initialTitle: String,
    initialCoverUrl: String?,
    openCommentsInitially: Boolean,
    private val archiveFileSystem: ArchiveFileSystem? = null,
    private val localPlaybackUriResolver: LocalPlaybackUriResolver? = null,
) : BaseViewModel<DetailUiAction, DetailUiState, DetailUiEffect>(
    DetailUiState(
        postId = postId,
        initialTitle = initialTitle,
        initialCoverUrl = initialCoverUrl,
        commentsOpen = openCommentsInitially,
    ),
) {
    private var detailJob: Job? = null
    private var autoAnchorApplied = false

    init {
        viewModelScope.launch {
            preferencesRepository.getPreferencesStream().collect { prefs ->
                updateState {
                    copy(
                        bodyTextSizeSp = prefs.bodyTextSizeSp,
                        maxLineWidthDp = prefs.maxLineWidthDp,
                        tallImageDoubleTapScale = prefs.tallImageDoubleTapScale,
                        anchorRestoreMode = prefs.anchorRestoreMode,
                        videoResumeMode = prefs.videoResumeMode,
                        preferredVideoQuality = prefs.preferredVideoQuality,
                        detailCoverDynamicColor = prefs.detailCoverDynamicColor,
                    )
                }
            }
        }
        viewModelScope.launch {
            libraryRepository.getLibraryPostStream(postId).collect { item ->
                updateState {
                    copy(
                        isFavorite = item?.isFavorite ?: false,
                        isWatchLater = item?.isWatchLater ?: false,
                    )
                }
            }
        }
        viewModelScope.launch {
            libraryRepository.getReadingAnchorStream(postId).collect { anchor ->
                updateState { copy(readingAnchor = anchor) }
                if (anchor != null &&
                    !autoAnchorApplied &&
                    currentState.detail != null &&
                    currentState.anchorRestoreMode == AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY
                ) {
                    autoAnchorApplied = true
                    updateState { copy(anchorBannerDismissed = true) }
                    sendEffect(DetailUiEffect.ScrollToBlock(anchor.blockId, anchor.offsetFraction))
                }
            }
        }
        viewModelScope.launch {
            downloadRepository.getPostTasksStream(postId).collect { tasks ->
                updateState { copy(postTasks = tasks) }
            }
        }
        loadDetail()
        if (openCommentsInitially) {
            loadComments()
        }
    }

    override fun onAction(action: DetailUiAction) {
        when (action) {
            DetailUiAction.Reload -> loadDetail(force = true)
            DetailUiAction.NavigateBack -> sendEffect(DetailUiEffect.Back)
            DetailUiAction.ToggleFavorite -> toggleFavorite()
            DetailUiAction.ToggleWatchLater -> toggleWatchLater()
            DetailUiAction.ToggleComments -> {
                val next = !currentState.commentsOpen
                updateState { copy(commentsOpen = next) }
                if (next && currentState.comments == null) loadComments()
            }
            DetailUiAction.CloseComments -> updateState { copy(commentsOpen = false) }
            DetailUiAction.ToggleFullscreen -> updateState {
                copy(isImmersiveFullscreen = !isImmersiveFullscreen)
            }
            DetailUiAction.ToggleVideoFullscreen -> updateState {
                if (activeVideo == null) this else copy(videoFullscreen = !videoFullscreen)
            }
            DetailUiAction.DownloadFullPost -> enqueueFullPost()
            DetailUiAction.DownloadVideosOnly -> enqueueVideosOnly()
            DetailUiAction.DownloadImagesOnly -> enqueueImagesOnly()
            is DetailUiAction.DownloadVideo -> downloadVideo(action.mediaId)
            is DetailUiAction.DownloadImage -> downloadImage(action.mediaId)
            is DetailUiAction.SetBodyTextSize -> {
                viewModelScope.launch {
                    preferencesRepository.updatePreferences { it.copy(bodyTextSizeSp = action.sp) }
                }
            }
            is DetailUiAction.OpenTag -> sendEffect(DetailUiEffect.OpenTagList(action.slug, action.label))
            is DetailUiAction.OpenCategory -> sendEffect(DetailUiEffect.OpenCategoryList(action.slug, action.name))
            is DetailUiAction.OpenAuthor -> sendEffect(DetailUiEffect.OpenAuthorList(action.authorId, action.name))
            is DetailUiAction.OpenImage -> updateState { copy(lightboxImageUrl = action.url) }
            DetailUiAction.DismissLightbox -> updateState { copy(lightboxImageUrl = null) }
            is DetailUiAction.ClickVideo -> handleVideoClick(action.mediaId, action.fallbackUrl)
            DetailUiAction.ConfirmResumeVideo -> {
                val prompt = currentState.resumePrompt ?: return
                updateState {
                    copy(
                        resumePrompt = null,
                        videoFullscreen = false,
                        activeVideo = VideoPlaybackSession(
                            mediaId = prompt.mediaId,
                            uri = prompt.uri,
                            startPositionMs = prompt.savedPositionMs,
                            showRestartHint = true,
                        ),
                    )
                }
            }
            DetailUiAction.RestartVideoFromPrompt -> {
                val prompt = currentState.resumePrompt ?: return
                updateState {
                    copy(
                        resumePrompt = null,
                        videoFullscreen = false,
                        activeVideo = VideoPlaybackSession(
                            mediaId = prompt.mediaId,
                            uri = prompt.uri,
                            startPositionMs = 0L,
                            showRestartHint = false,
                        ),
                    )
                }
            }
            DetailUiAction.DismissResumePrompt -> updateState { copy(resumePrompt = null) }
            DetailUiAction.RestartActiveVideo -> {
                val session = currentState.activeVideo ?: return
                updateState {
                    copy(
                        activeVideo = session.copy(
                            startPositionMs = 0L,
                            showRestartHint = false,
                        ),
                    )
                }
            }
            is DetailUiAction.SaveVideoCheckpoint -> viewModelScope.launch {
                libraryRepository.savePlaybackCheckpoint(
                    PlaybackCheckpoint(
                        postId = currentState.postId,
                        mediaId = action.mediaId,
                        positionMs = action.positionMs,
                        playWhenReady = action.playing,
                    ),
                )
            }
            DetailUiAction.CloseVideoPlayer -> updateState { copy(activeVideo = null, videoFullscreen = false) }
            is DetailUiAction.ClearVideoCheckpoint -> viewModelScope.launch {
                libraryRepository.clearPlaybackCheckpoint(currentState.postId, action.mediaId)
            }
            DetailUiAction.RetryVideo -> retryVideo()
            is DetailUiAction.SaveReadingAnchor -> viewModelScope.launch {
                libraryRepository.saveReadingAnchor(
                    ReadingAnchor(
                        postId = currentState.postId,
                        blockId = action.blockId,
                        offsetFraction = action.offsetFraction,
                        updatedAt = clock.now(),
                    ),
                )
            }
            DetailUiAction.DismissAnchorBanner -> updateState { copy(anchorBannerDismissed = true) }
        }
    }

    private fun loadDetail(force: Boolean = false) {
        if (detailJob?.isActive == true) return
        val id = currentState.postId
        detailJob = launchGuarded(
            onStart = {
                updateState { copy(isLoading = detail == null, blockingErrorMessage = null) }
            },
            onError = { error ->
                updateState {
                    copy(isLoading = false, blockingErrorMessage = if (detail == null) error.toUserMessage() else null)
                }
                if (currentState.detail != null) emitError(error)
            },
        ) {
            val offline = try {
                downloadRepository.loadOfflinePost(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            // A partial manifest can contain expired media links. Prefer the live post in that case.
            val detail = try {
                val archive = if (offline != null && !force) downloadRepository.getArchiveStream(id).firstOrNull() else null
                if (offline != null && archive?.isFullPost == true && archive.integrity == ArchiveIntegrity.COMPLETE) {
                    offline.post
                } else {
                    contentRepository.getPostDetail(id, force)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (force) throw e
                offline?.post ?: throw e
            }
            applyLoadedDetail(detail, offline?.assets.orEmpty())
        }
    }

    private suspend fun applyLoadedDetail(
        detail: PostDetail,
        assets: Map<String, ArchiveAsset>,
    ) {
        val localImages = buildMap {
            for (image in detail.blocks.filterIsInstance<PostBlock.Image>()) {
                val asset = assets[image.mediaId] ?: continue
                // Image IDs can be positional. A refreshed article may have reordered the images.
                if (asset.kind != ArchiveAssetKind.IMAGE || asset.sourceUrl != image.url) continue
                resolveOfflinePath(asset)?.let { put(image.mediaId, it) }
            }
        }
        updateState {
            copy(
                detail = detail,
                offlineAssets = assets,
                localImagePaths = localImages,
                isLoading = false,
                blockingErrorMessage = null,
            )
        }
        val anchor = currentState.readingAnchor
        if (anchor != null &&
            !autoAnchorApplied &&
            currentState.anchorRestoreMode == AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY
        ) {
            autoAnchorApplied = true
            updateState { copy(anchorBannerDismissed = true) }
            sendEffect(DetailUiEffect.ScrollToBlock(anchor.blockId, anchor.offsetFraction))
        }
        runGuarded(onError = ::emitError) {
            libraryRepository.recordHistory(detail.toPostSummary(currentState.initialCoverUrl))
        }
    }

    private fun loadComments() {
        if (currentState.isCommentsLoading) return
        val id = currentState.postId
        launchGuarded(
            onStart = { updateState { copy(isCommentsLoading = true) } },
            onError = { error ->
                updateState { copy(isCommentsLoading = false) }
                emitError(error)
            },
        ) {
            val comments = contentRepository.getPostComments(id)
            updateState { copy(comments = comments, isCommentsLoading = false) }
        }
    }

    private fun toggleFavorite() {
        val summary = currentState.toSummarySnapshot() ?: return
        launchGuarded(onError = ::emitError) {
            libraryRepository.toggleFavorite(summary)
        }
    }

    private fun toggleWatchLater() {
        val summary = currentState.toSummarySnapshot() ?: return
        launchGuarded(onError = ::emitError) {
            libraryRepository.toggleWatchLater(summary)
        }
    }

    private fun enqueueFullPost() {
        val post = currentState.detail ?: return
        launchGuarded(onError = ::emitError) {
            downloadRepository.enqueueFullPost(post)
            sendEffect(DetailUiEffect.ShowMessage("已加入整帖下载队列"))
        }
    }

    private fun enqueueVideosOnly() {
        val post = currentState.detail ?: return
        val videos = post.blocks.filterIsInstance<PostBlock.Video>()
        if (videos.isEmpty()) {
            sendEffect(DetailUiEffect.ShowMessage("当前帖子不含视频"))
            return
        }
        launchGuarded(onError = ::emitError) {
            videos.forEach { video ->
                downloadRepository.enqueueVideo(post, video.mediaId)
            }
            sendEffect(DetailUiEffect.ShowMessage("已将 ${videos.size} 个视频加入下载队列"))
        }
    }

    private fun enqueueImagesOnly() {
        val post = currentState.detail ?: return
        val images = post.blocks.filterIsInstance<PostBlock.Image>()
        if (images.isEmpty()) {
            sendEffect(DetailUiEffect.ShowMessage("当前帖子不含图片"))
            return
        }
        launchGuarded(onError = ::emitError) {
            images.forEach { image ->
                downloadRepository.enqueueImage(post, image.mediaId)
            }
            sendEffect(DetailUiEffect.ShowMessage("已将 ${images.size} 张图片加入下载队列"))
        }
    }

    private fun downloadVideo(mediaId: String) {
        val post = currentState.detail ?: return
        val block = post.blocks.filterIsInstance<PostBlock.Video>().firstOrNull { it.mediaId == mediaId }
        if (block == null) {
            sendEffect(DetailUiEffect.ShowMessage("当前帖子不含该视频"))
            return
        }
        launchGuarded(onError = ::emitError) {
            downloadRepository.enqueueVideo(post, mediaId)
            sendEffect(DetailUiEffect.ShowMessage("已加入视频下载队列"))
        }
    }

    private fun downloadImage(mediaId: String) {
        val post = currentState.detail ?: return
        val block = post.blocks.filterIsInstance<PostBlock.Image>().firstOrNull { it.mediaId == mediaId }
        if (block == null) {
            sendEffect(DetailUiEffect.ShowMessage("当前帖子不含该图片"))
            return
        }
        launchGuarded(onError = ::emitError) {
            downloadRepository.enqueueImage(post, mediaId)
            sendEffect(DetailUiEffect.ShowMessage("已加入图片下载队列"))
        }
    }

    private fun retryVideo() {
        val session = currentState.activeVideo ?: return
        if (session.uri.startsWith("file:")) {
            updateState { copy(videoReloadToken = videoReloadToken + 1) }
            return
        }
        launchGuarded(onError = ::emitError) {
            val fresh = contentRepository.getPostDetail(currentState.postId, forceRefresh = true)
            val block = fresh.blocks.filterIsInstance<PostBlock.Video>().firstOrNull { it.mediaId == session.mediaId }
            val freshUrl = block?.let(::selectVideoSourceUrl).orEmpty()
            updateState {
                copy(
                    detail = fresh,
                    activeVideo = if (freshUrl.isNotBlank()) session.copy(uri = freshUrl) else session,
                    videoReloadToken = videoReloadToken + 1,
                )
            }
        }
    }

    private fun handleVideoClick(mediaId: String, fallbackUrl: String) {
        viewModelScope.launch {
            val asset = currentState.offlineAssets[mediaId]?.takeUnless { it.kind == ArchiveAssetKind.IMAGE }
            val resolvedUri = asset?.let { resolveOfflineVideoUri(it) } ?: fallbackUrl
            if (resolvedUri.isBlank()) {
                sendEffect(DetailUiEffect.ShowMessage("暂无可播放的视频源"))
                return@launch
            }

            val saved = runCatching {
                libraryRepository.getPlaybackCheckpoint(currentState.postId, mediaId)
            }.getOrNull()
            val savedMs = saved?.positionMs ?: 0L
            if (savedMs > 2_000L) {
                when (currentState.videoResumeMode) {
                    VideoResumeMode.ASK_WITH_RESTART_HINT -> {
                        updateState {
                            copy(
                                resumePrompt = VideoResumePrompt(
                                    mediaId = mediaId,
                                    uri = resolvedUri,
                                    savedPositionMs = savedMs,
                                ),
                            )
                        }
                    }
                    VideoResumeMode.AUTO_WITH_RESTART_HINT -> {
                        updateState {
                            copy(
                                videoFullscreen = false,
                                activeVideo = VideoPlaybackSession(
                                    mediaId = mediaId,
                                    uri = resolvedUri,
                                    startPositionMs = savedMs,
                                    showRestartHint = true,
                                ),
                            )
                        }
                    }
                    VideoResumeMode.ALWAYS_RESTART -> {
                        updateState {
                            copy(
                                videoFullscreen = false,
                                activeVideo = VideoPlaybackSession(
                                    mediaId = mediaId,
                                    uri = resolvedUri,
                                    startPositionMs = 0L,
                                    showRestartHint = false,
                                ),
                            )
                        }
                    }
                }
            } else {
                updateState {
                    copy(
                        videoFullscreen = false,
                        activeVideo = VideoPlaybackSession(
                            mediaId = mediaId,
                            uri = resolvedUri,
                            startPositionMs = 0L,
                            showRestartHint = false,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun resolveOfflinePath(asset: ArchiveAsset): String? {
        val files = archiveFileSystem ?: return null
        // Use the image, HLS index or MP4 itself, never the JSON verification manifest.
        val relative = asset.relativePath.takeIf { it.isNotBlank() } ?: return null
        return try {
            if (files.exists(relative)) files.resolveAbsolutePath(relative) else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun resolveOfflineVideoUri(asset: ArchiveAsset): String? {
        val absolutePath = resolveOfflinePath(asset) ?: return null
        return localPlaybackUriResolver?.overrideLocalVideoUri(absolutePath, asset.kind == ArchiveAssetKind.VIDEO_HLS)
            ?: absolutePath.toFileUri()
    }

    fun selectVideoSourceUrl(video: PostBlock.Video): String {
        val preferH265 = currentState.preferredVideoQuality == PreferredVideoQuality.H265
        val preferred = if (preferH265) VideoQuality.H265 else VideoQuality.H264
        return video.sources.firstOrNull { it.quality == preferred }?.url
            ?: video.sources.firstOrNull()?.url
            ?: ""
    }
}

private fun DetailUiState.toSummarySnapshot(): PostSummary? {
    val d = detail
    if (d != null) return d.toPostSummary(initialCoverUrl)
    if (postId.isBlank()) return null
    return PostSummary(
        id = postId,
        url = "",
        title = initialTitle.ifBlank { postId },
        author = null,
        publishedAt = null,
        publishedLabel = null,
        categories = emptyList(),
        coverUrl = initialCoverUrl,
        hot = false,
    )
}

private fun PostDetail.toPostSummary(fallbackCoverUrl: String?): PostSummary {
    val firstImage = blocks.filterIsInstance<PostBlock.Image>().firstOrNull()?.url
    return PostSummary(
        id = id,
        url = "",
        title = title,
        author = author,
        publishedAt = publishedAt,
        publishedLabel = publishedLabel,
        categories = categories.map { it.name },
        coverUrl = firstImage ?: fallbackCoverUrl,
        hot = false,
    )
}

internal fun String.toFileUri(): String =
    if (startsWith("file:")) this
    else "file:///" + replace('\\', '/').trimStart('/')
