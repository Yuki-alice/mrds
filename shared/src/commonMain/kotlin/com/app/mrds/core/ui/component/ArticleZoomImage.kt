package com.app.mrds.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.SuccessResult
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.ArticleImageModel
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.CoilZoomState
import com.github.panpf.zoomimage.compose.coil.CoilComposeSubsamplingImageGenerator
import com.github.panpf.zoomimage.rememberCoilZoomState
import com.github.panpf.zoomimage.subsampling.SubsamplingImageGenerateResult
import com.github.panpf.zoomimage.zoom.FixedScalesCalculator
import kotlinx.collections.immutable.persistentListOf

/** Coil handles the bounded preview. ZoomImage opens the same decrypted entry for detailed tiles. */
@Composable
internal fun ArticleZoomImage(
    address: String,
    loader: ArticleImageLoader,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    previewSize: Int = 1280,
    zoomState: CoilZoomState? = null,
    doubleTapScale: Float = 2.5f,
) {
    val request = remember(loader, address, previewSize) { loader.request(address, previewSize) }
    val resolvedZoomState = zoomState ?: rememberArticleZoomState(loader, doubleTapScale)
    CoilZoomAsyncImage(
        model = request,
        imageLoader = loader.coil,
        contentDescription = contentDescription,
        modifier = modifier,
        zoomState = resolvedZoomState,
    )
}

@Composable
internal fun rememberArticleZoomState(
    loader: ArticleImageLoader,
    doubleTapScale: Float = 2.5f,
): CoilZoomState {
    val generators = remember(loader) { persistentListOf(ArticleSubsamplingGenerator(loader)) }
    val state = rememberCoilZoomState(subsamplingImageGenerators = generators)
    val scale = doubleTapScale.coerceIn(1.5f, 4.0f)
    LaunchedEffect(state, scale) {
        state.zoomable.setScalesCalculator(FixedScalesCalculator(scale))
    }
    return state
}

private data class ArticleSubsamplingGenerator(
    val loader: ArticleImageLoader,
) : CoilComposeSubsamplingImageGenerator {
    override suspend fun generateImage(
        context: PlatformContext,
        imageLoader: ImageLoader,
        result: SuccessResult,
        painter: Painter,
    ): SubsamplingImageGenerateResult? {
        if (result.request.data !is ArticleImageModel) return null
        return SubsamplingImageGenerateResult.Success(loader.subsamplingSource(result))
    }
}
