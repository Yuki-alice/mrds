package com.app.mrds.core.ui.component.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.rememberArticleZoomState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.launch

/** A page of the reusable gallery: an article image URL or a local archive image path. */
sealed interface GalleryImage {
    data class Remote(val url: String) : GalleryImage

    data class Local(val absolutePath: String) : GalleryImage
}

/**
 * 可复用的全屏图片查看器：横向翻页、索引计数、缩放。详情页与「下载 → 已下载」共用。
 * 这是纯 UI 组件，入参只涉及 GalleryImage 与图片加载器，不依赖任何 feature 的 UiState。
 */
@Composable
internal fun MediaGalleryViewer(
    images: List<GalleryImage>,
    initialIndex: Int,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    val scope = rememberCoroutineScope()
    Box(modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            when (val image = images[page]) {
                is GalleryImage.Remote -> ArticleZoomImage(
                    address = image.url,
                    loader = imageLoader,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
                is GalleryImage.Local -> LocalGalleryImage(
                    path = image.absolutePath,
                    imageLoader = imageLoader,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (onClose != null) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            ) {
                AppIcon(AppIcons.Close, contentDescription = "关闭图片", tint = Color.White)
            }
        }
        if (images.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1 + images.size) % images.size)
                        }
                    },
                ) {
                    AppIcon(AppIcons.ArrowBack, contentDescription = "上一张", tint = Color.White)
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1) % images.size)
                        }
                    },
                ) {
                    AppIcon(AppIcons.ChevronRight, contentDescription = "下一张", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun LocalGalleryImage(
    path: String,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
) {
    val bytes by produceState<ByteArray?>(initialValue = null, path) {
        value = runCatching { PlatformFile(path).readBytes() }.getOrNull()
    }
    if (bytes == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }
    CoilZoomAsyncImage(
        model = bytes,
        imageLoader = imageLoader.coil,
        contentDescription = null,
        modifier = modifier,
        zoomState = rememberArticleZoomState(imageLoader),
    )
}
