package com.app.mrds.core.ui.component.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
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
    val contentDescription: String?

    data class Remote(
        val url: String,
        override val contentDescription: String? = null,
    ) : GalleryImage

    data class Local(
        val absolutePath: String,
        override val contentDescription: String? = null,
    ) : GalleryImage
}

private val GalleryBackdrop = Color(0xFF101211)

/**
 * 可复用的全屏图片查看器（MRDS Complete wide-gallery / phone-gallery）：
 * #101211 暗底、大图 contain、底部缩略图条（73×54，圆角 5，选中白描边）、左右切换、关闭。
 * 详情页 lightbox 与「下载 → 已下载」共用；纯 UI 组件，不依赖任何 feature 的 UiState。
 */
@Composable
internal fun MediaGalleryViewer(
    images: List<GalleryImage>,
    initialIndex: Int,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onDownload: ((Int) -> Unit)? = null,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    val scope = rememberCoroutineScope()

    Box(modifier.fillMaxSize().background(GalleryBackdrop)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 22.dp)) {
            // .topbar: 88dp 高，返回箭头 + 索引 + 右侧下载
            Row(
                modifier = Modifier.fillMaxWidth().height(88.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(42.dp)) {
                        AppIcon(AppIcons.ArrowBack, contentDescription = "关闭图片", tint = Color.White)
                    }
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                if (onDownload != null) {
                    IconButton(
                        onClick = { onDownload(pagerState.currentPage) },
                        modifier = Modifier.size(42.dp),
                    ) {
                        AppIcon(AppIcons.Download, contentDescription = "下载图片", tint = Color.White)
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    when (val image = images[page]) {
                        is GalleryImage.Remote -> ArticleZoomImage(
                            address = image.url,
                            loader = imageLoader,
                            contentDescription = image.contentDescription,
                            modifier = Modifier.fillMaxSize(),
                        )
                        is GalleryImage.Local -> LocalGalleryImage(
                            path = image.absolutePath,
                            imageLoader = imageLoader,
                            contentDescription = image.contentDescription,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (images.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage((pagerState.currentPage - 1 + images.size) % images.size)
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        AppIcon(AppIcons.ChevronLeft, contentDescription = "上一张", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage((pagerState.currentPage + 1) % images.size)
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        AppIcon(AppIcons.ChevronRight, contentDescription = "下一张", tint = Color.White)
                    }
                }
            }

            if (images.size > 1) {
                // .strip: 73×54 缩略图，圆角 5，选中白描边（outline 2 + offset 3）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    images.forEachIndexed { index, image ->
                        val selected = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(width = 73.dp, height = 54.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp)).padding(3.dp)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                },
                        ) {
                            GalleryThumbnail(image = image, imageLoader = imageLoader, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryThumbnail(
    image: GalleryImage,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
) {
    when (image) {
        is GalleryImage.Remote -> AsyncImage(
            model = imageLoader.request(image.url, previewSize = 256),
            imageLoader = imageLoader.coil,
            contentDescription = image.contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        is GalleryImage.Local -> {
            val bytes by produceState<ByteArray?>(initialValue = null, image.absolutePath) {
                value = runCatching { PlatformFile(image.absolutePath).readBytes() }.getOrNull()
            }
            val data = bytes
            if (data != null) {
                AsyncImage(
                    model = data,
                    imageLoader = imageLoader.coil,
                    contentDescription = image.contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun LocalGalleryImage(
    path: String,
    imageLoader: ArticleImageLoader,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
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
        contentDescription = contentDescription,
        modifier = modifier,
        zoomState = rememberArticleZoomState(imageLoader),
    )
}
