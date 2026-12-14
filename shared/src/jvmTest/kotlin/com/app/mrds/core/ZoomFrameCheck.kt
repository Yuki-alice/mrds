package com.app.mrds.core

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.component.ArticleZoomImage
import com.app.mrds.core.ui.component.rememberArticleZoomState
import com.github.panpf.zoomimage.CoilZoomState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Exercise the actual composable and ZoomImage's tile scheduler in a headless desktop scene. */
@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun verifyZoomFrames(loader: ArticleImageLoader, address: String, size: Int) =
    withContext(Dispatchers.Main) {
        lateinit var state: CoilZoomState
        val scene = ImageComposeScene(320, 480, coroutineContext = Dispatchers.Main) {
            state = rememberArticleZoomState(loader)
            ArticleZoomImage(address, loader, null, Modifier.fillMaxSize(), size, state)
        }
        suspend fun awaitFrame(condition: () -> Boolean) = withTimeout(10_000) {
            do {
                scene.render(System.nanoTime()).close()
                delay(20)
            } while (!condition())
        }
        try {
            awaitFrame { state.subsampling.ready && state.zoomable.maxScale > 1f }
            val zoom = state.zoomable
            val width = zoom.contentSize.width
            val height = zoom.contentSize.height
            val frames = mutableSetOf<Int>()
            for (y in listOf(0, height / 2, height - 1)) {
                zoom.locate(IntOffset(width / 2, y), targetScale = zoom.maxScale, animated = false)
                val row = y * requireNotNull(state.subsampling.imageInfo).height / height
                awaitFrame {
                    state.subsampling.foregroundTiles.any {
                        it.tileImage != null && it.alpha == 255 && row in it.srcRect.top until it.srcRect.bottom
                    }
                }
                val loaded = state.subsampling.foregroundTiles.filter { it.tileImage != null }
                assertTrue(loaded.isNotEmpty())
                val hash = scene.render(System.nanoTime()).use { frame ->
                    checkNotNull(frame.encodeToData()).use { it.bytes.contentHashCode() }
                }
                frames += hash
                println("viewport=$y tiles=${loaded.size} sample=${state.subsampling.sampleSize} frame=$hash")
            }
            assertEquals(3, frames.size)
        } finally {
            scene.close()
        }
    }
