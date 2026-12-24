package com.app.mrds.core.ui.component.media

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import coil3.PlatformContext
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.core.SemanticsQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MediaGalleryViewerTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun viewerSupportsZoomResetPagingAndDownloadCurrentImage() = runBlocking {
        val dir = Files.createTempDirectory("viewer-test")
        fun makeImage(name: String, color: Color): String {
            val b = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB)
            val g = b.createGraphics()
            g.color = color
            g.fillRect(0, 0, 400, 300)
            g.dispose()
            val p = dir.resolve(name)
            ImageIO.write(b, "jpg", p.toFile())
            return p.toAbsolutePath().toString()
        }
        val images = listOf(
            GalleryImage.Local(makeImage("a.jpg", Color(210, 40, 30)), "图一"),
            GalleryImage.Local(makeImage("b.jpg", Color(30, 60, 210)), "图二"),
        )
        val loader = ArticleImageLoader(PlatformContext.INSTANCE)
        var downloaded: Int? = null
        try {
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(1000, 800, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        MediaGalleryViewer(
                            images = images,
                            initialIndex = 0,
                            imageLoader = loader,
                            onClose = {},
                            onDownload = { downloaded = it },
                        )
                    }
                }
                try {
                    var nanos = 0L
                    suspend fun pump(frames: Int) {
                        repeat(frames) {
                            nanos += 100_000_000L
                            scene.render(nanos).close()
                            delay(100)
                        }
                    }
                    suspend fun currentPercent(): Int? {
                        val root = scene.semanticsOwners.first().rootSemanticsNode
                        return SemanticsQuery.texts(root).firstOrNull { it.endsWith("%") }?.removeSuffix("%")?.toIntOrNull()
                    }
                    suspend fun click(desc: String) {
                        val root = scene.semanticsOwners.first().rootSemanticsNode
                        val target = SemanticsQuery.findByDesc(root, desc) ?: error("Missing semantics: $desc")
                        assertTrue(SemanticsQuery.click(target), "Click failed for $desc")
                    }

                    pump(15)
                    assertEquals(100, currentPercent())

                    click("放大图片")
                    pump(20)
                    val zoomed = currentPercent() ?: 0
                    assertTrue(zoomed > 120, "Zoom in button did not increase scale: $zoomed%")

                    click("缩小图片")
                    pump(20)
                    assertEquals(100, currentPercent())

                    click("放大图片")
                    pump(20)
                    assertTrue((currentPercent() ?: 0) > 120)

                    click("还原图片")
                    pump(10)
                    assertEquals(100, currentPercent())

                    click("保存到离线库")
                    assertEquals(0, downloaded)

                    click("下一张")
                    pump(20)
                    assertTrue("2 / 2" in SemanticsQuery.texts(scene.semanticsOwners.first().rootSemanticsNode))
                    click("保存到离线库")
                    assertEquals(1, downloaded)
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
            dir.toFile().deleteRecursively()
        }
    }
}
