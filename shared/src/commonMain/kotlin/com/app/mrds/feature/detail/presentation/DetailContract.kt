package com.app.mrds.feature.detail.presentation

import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.ArchiveAsset
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.core.model.VideoResumeMode
import com.app.mrds.core.mvi.UiAction
import com.app.mrds.core.mvi.UiEffect
import com.app.mrds.core.mvi.UiState

internal data class DetailUiState(
    val postId: String = "",
    val initialTitle: String = "",
    val initialCoverUrl: String? = null,
    val detail: PostDetail? = null,
    val offlineAssets: Map<String, ArchiveAsset> = emptyMap(),
    val localImagePaths: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val blockingErrorMessage: String? = null,
    val isFavorite: Boolean = false,
    val isWatchLater: Boolean = false,
    val readingAnchor: ReadingAnchor? = null,
    val anchorBannerDismissed: Boolean = false,
    val comments: CommentList? = null,
    val isCommentsLoading: Boolean = false,
    val commentsOpen: Boolean = false,
    val isImmersiveFullscreen: Boolean = false,
    val postTasks: List<DownloadTask> = emptyList(),
    val bodyTextSizeSp: Int = 16,
    val maxLineWidthDp: Int = 640,
    val tallImageDoubleTapScale: Float = 2.5f,
    val anchorRestoreMode: AnchorRestoreMode = AnchorRestoreMode.BANNER,
    val videoResumeMode: VideoResumeMode = VideoResumeMode.ASK_WITH_RESTART_HINT,
    val preferredVideoQuality: PreferredVideoQuality = PreferredVideoQuality.H264,
    val detailCoverDynamicColor: Boolean = true,
    val lightboxImageUrl: String? = null,
    val resumePrompt: VideoResumePrompt? = null,
    val activeVideo: VideoPlaybackSession? = null,
    val videoFullscreen: Boolean = false,
    val videoReloadToken: Int = 0,
) : UiState

internal sealed interface DetailUiAction : UiAction {
    data object Reload : DetailUiAction
    data object NavigateBack : DetailUiAction
    data object ToggleFavorite : DetailUiAction
    data object ToggleWatchLater : DetailUiAction
    data object ToggleComments : DetailUiAction
    data object CloseComments : DetailUiAction
    data object ToggleFullscreen : DetailUiAction
    data object DownloadFullPost : DetailUiAction
    data object DownloadVideosOnly : DetailUiAction
    data object DownloadImagesOnly : DetailUiAction
    data class OpenTag(val slug: String, val label: String) : DetailUiAction
    data class OpenCategory(val slug: String, val name: String) : DetailUiAction
    data class OpenAuthor(val authorId: String, val name: String) : DetailUiAction
    data class OpenImage(val url: String) : DetailUiAction
    data object DismissLightbox : DetailUiAction
    data class ClickVideo(val mediaId: String, val fallbackUrl: String) : DetailUiAction
    data object ToggleVideoFullscreen : DetailUiAction
    data class DownloadVideo(val mediaId: String) : DetailUiAction
    data class DownloadImage(val mediaId: String) : DetailUiAction
    data class SetBodyTextSize(val sp: Int) : DetailUiAction
    data class ClearVideoCheckpoint(val mediaId: String) : DetailUiAction
    data object RetryVideo : DetailUiAction
    data object ConfirmResumeVideo : DetailUiAction
    data object RestartVideoFromPrompt : DetailUiAction
    data object DismissResumePrompt : DetailUiAction
    data object RestartActiveVideo : DetailUiAction
    data class SaveVideoCheckpoint(val mediaId: String, val positionMs: Long, val playing: Boolean) : DetailUiAction
    data object CloseVideoPlayer : DetailUiAction
    data class SaveReadingAnchor(val blockId: String, val offsetFraction: Float) : DetailUiAction
    data object DismissAnchorBanner : DetailUiAction
}

internal sealed interface DetailUiEffect : UiEffect {
    data object Back : DetailUiEffect
    data class ScrollToBlock(val blockId: String, val offsetFraction: Float = 0f) : DetailUiEffect
    data class OpenTagList(val slug: String, val label: String) : DetailUiEffect
    data class OpenCategoryList(val slug: String, val name: String) : DetailUiEffect
    data class OpenAuthorList(val authorId: String, val name: String) : DetailUiEffect
    data class ShowMessage(val message: String) : DetailUiEffect
}
