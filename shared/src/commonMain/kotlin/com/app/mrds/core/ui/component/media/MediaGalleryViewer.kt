package com.app.mrds.core.ui.component.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.IconTooltip
import com.app.mrds.core.ui.component.handPointer
import com.app.mrds.core.ui.component.rememberArticleZoomState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.CoilZoomState
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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

/** Directional key delta for gallery paging; callers clamp to page bounds rather than wrapping. */
internal fun galleryKeyDirection(key: Key): Int? = when {
    key == Key.DirectionLeft -> -1
    key == Key.DirectionRight -> 1
    else -> null
}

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
    doubleTapScale: Float = 2.5f,
) {
    if (images.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size },
    )
    val scope = rememberCoroutineScope()
    val zoomStates = remember { mutableStateMapOf<Int, CoilZoomState>() }
    val thumbnailListState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(pagerState.currentPage, images.size) {
        if (images.size > 1) {
            thumbnailListState.animateScrollToItem(pagerState.currentPage)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(GalleryBackdrop)
            .statusBarsPadding()
            .navigationBarsPadding()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown ||
                    event.isCtrlPressed || event.isMetaPressed || event.isAltPressed
                ) {
                    return@onPreviewKeyEvent false
                }
                if (event.key == Key.Escape) {
                    val close = onClose ?: return@onPreviewKeyEvent false
                    close()
                    return@onPreviewKeyEvent true
                }
                val direction = galleryKeyDirection(event.key) ?: return@onPreviewKeyEvent false
                if (images.size <= 1) return@onPreviewKeyEvent false
                val target = (pagerState.currentPage + direction).coerceIn(0, images.lastIndex)
                if (target != pagerState.currentPage) {
                    scope.launch { pagerState.animateScrollToPage(target) }
                }
                true
            }
            .focusable(),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 22.dp)) {
            // .topbar: 88dp 高，返回箭头 + 索引 + 右侧下载
            Row(
                modifier = Modifier.fillMaxWidth().height(88.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (onClose != null) {
                    IconTooltip(label = "关闭图片") {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(44.dp).handPointer(),
                        ) {
                            AppIcon(AppIcons.ArrowBack, contentDescription = "关闭图片", tint = Color.White)
                        }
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
                    IconTooltip(label = "保存到离线库") {
                        IconButton(
                            onClick = { onDownload(pagerState.currentPage) },
                            modifier = Modifier.size(44.dp).handPointer(),
                        ) {
                            AppIcon(
                                AppIcons.Download,
                                contentDescription = "保存到离线库",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    val zoomState = rememberArticleZoomState(imageLoader, doubleTapScale)
                    LaunchedEffect(page, zoomState) { zoomStates[page] = zoomState }
                    when (val image = images[page]) {
                        is GalleryImage.Remote -> ArticleZoomImage(
                            address = image.url,
                            loader = imageLoader,
                            contentDescription = image.contentDescription,
                            modifier = Modifier.fillMaxSize(),
                            doubleTapScale = doubleTapScale,
                            zoomState = zoomState,
                        )
                        is GalleryImage.Local -> LocalGalleryImage(
                            path = image.absolutePath,
                            imageLoader = imageLoader,
                            contentDescription = image.contentDescription,
                            modifier = Modifier.fillMaxSize(),
                            doubleTapScale = doubleTapScale,
                            zoomState = zoomState,
                        )
                    }
                }
                if (images.size > 1) {
                    val canGoPrev = pagerState.currentPage > 0
                    val canGoNext = pagerState.currentPage < images.lastIndex
                    Box(
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                    ) {
                        IconTooltip(label = "上一张") {
                            IconButton(
                                onClick = {
                                    val target = pagerState.currentPage - 1
                                    if (target >= 0) scope.launch { pagerState.animateScrollToPage(target) }
                                },
                                enabled = canGoPrev,
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                            ) {
                                AppIcon(
                                    AppIcons.ChevronLeft,
                                    contentDescription = "上一张",
                                    tint = Color.White.copy(alpha = if (canGoPrev) 1f else 0.45f),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    ) {
                        IconTooltip(label = "下一张") {
                            IconButton(
                                onClick = {
                                    val target = pagerState.currentPage + 1
                                    if (target < images.size) scope.launch { pagerState.animateScrollToPage(target) }
                                },
                                enabled = canGoNext,
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                            ) {
                                AppIcon(
                                    AppIcons.ChevronRight,
                                    contentDescription = "下一张",
                                    tint = Color.White.copy(alpha = if (canGoNext) 1f else 0.45f),
                                )
                            }
                        }
                    }
                }
            }

            // Fixed zoom chrome below the image viewport so it never covers the picture's bottom edge.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                GalleryZoomControls(
                    zoomStateProvider = { zoomStates[pagerState.currentPage] },
                )
            }

            if (images.size > 1) {
                // .strip: 73×54 缩略图，圆角 5，选中白描边（outline 2 + offset 3）；多图时可横向滑动
                LazyRow(
                    state = thumbnailListState,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    itemsIndexed(
                        items = images,
                        key = { index, image ->
                            val id = when (image) {
                                is GalleryImage.Remote -> image.url
                                is GalleryImage.Local -> image.absolutePath
                            }
                            "$index-$id"
                        },
                    ) { index, image ->
                        val selected = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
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

/** 全屏阅读器的缩放控制条：只在本小组件内读取缩放比例，避免整页随缩放重排。 */
@Composable
private fun GalleryZoomControls(
    zoomStateProvider: () -> CoilZoomState?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val zoomState = zoomStateProvider()
    val scale = zoomState?.zoomable?.userTransform?.scaleX ?: 1f
    val buttonColors = ButtonDefaults.textButtonColors(contentColor = Color.White)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xD9212322))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(
            onClick = { scope.launch { zoomState?.zoomable?.scaleBy(1f / 1.35f) } },
            colors = buttonColors,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.heightIn(min = 44.dp).semantics { contentDescription = "缩小图片" },
        ) {
            Text(text = "−", fontSize = 22.sp, textAlign = TextAlign.Center)
        }
        Text(
            text = "${(scale * 100).roundToInt()}%",
            color = Color.White,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        TextButton(
            onClick = { scope.launch { zoomState?.zoomable?.scaleBy(1.35f) } },
            colors = buttonColors,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.heightIn(min = 44.dp).semantics { contentDescription = "放大图片" },
        ) {
            Text(text = "+", fontSize = 20.sp, textAlign = TextAlign.Center)
        }
        TextButton(
            onClick = { zoomState?.zoomable?.reset() },
            colors = buttonColors,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.heightIn(min = 44.dp).semantics { contentDescription = "还原图片" },
        ) {
            Text(text = "还原", fontSize = 14.sp, textAlign = TextAlign.Center)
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
                value = runCatching {
                    withContext(Dispatchers.IO) { PlatformFile(image.absolutePath).readBytes() }
                }.getOrNull()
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
    doubleTapScale: Float = 2.5f,
    zoomState: CoilZoomState? = null,
) {
    val bytes by produceState<ByteArray?>(initialValue = null, path) {
        value = runCatching {
            withContext(Dispatchers.IO) { PlatformFile(path).readBytes() }
        }.getOrNull()
    }
    if (bytes == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }
    val resolvedZoomState = zoomState ?: rememberArticleZoomState(imageLoader, doubleTapScale)
    CoilZoomAsyncImage(
        model = bytes,
        imageLoader = imageLoader.coil,
        contentDescription = contentDescription,
        modifier = modifier,
        zoomState = resolvedZoomState,
    )
}
