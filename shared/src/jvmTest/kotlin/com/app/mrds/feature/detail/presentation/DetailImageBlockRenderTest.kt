package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import com.app.mrds.core.LocalNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetailImageBlockRenderTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun inlineImageBlockPaintsPixelsAndOpensViewerOnTapWithoutZoomControls() = runBlocking {
        val node = LocalNode()
        val jpeg = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB).let { b ->
            val g = b.createGraphics()
            g.color = java.awt.Color(210, 40, 30)
            g.fillRect(0, 0, 400, 300)
            g.dispose()
            ByteArrayOutputStream().also { ImageIO.write(b, "jpg", it) }.toByteArray()
        }
        node.content["/photo.jpg"] = jpeg
        val url = "${node.origin}/photo.jpg"
        val loader = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(node.origin.toString()))
        var openedUrl: String? = null
        try {
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(420, 420, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        Box(Modifier.fillMaxWidth()) {
                            DetailBlockContent(
                                block = PostBlock.Image("b0", "img-0", url, "测试配图"),
                                bodyTextSizeSp = 16,
                                isCompact = true,
                                isFocus = false,
                                isHeroImage = true,
                                imageLoader = loader,
                                localImagePath = null,
                                onOpenImage = { openedUrl = it },
                                videoContent = {},
                            )
                        }
                    }
                }
                try {
                    var nanos = 0L
                    var redPixels = 0
                    var root: SemanticsNode? = null
                    for (i in 0 until 60) {
                        nanos += 100_000_000L
                        val frame: Image = scene.render(nanos)
                        val bytes = frame.encodeToData(EncodedImageFormat.PNG)!!.bytes
                        frame.close()
                        root = scene.semanticsOwners.first().rootSemanticsNode
                        val buffered = ImageIO.read(ByteArrayInputStream(bytes))
                        redPixels = 0
                        for (y in 0 until buffered.height) {
                            for (x in 0 until buffered.width) {
                                val rgb = buffered.getRGB(x, y)
                                if ((rgb ushr 16 and 0xff) > 180 && (rgb ushr 8 and 0xff) < 80) redPixels++
                            }
                        }
                        if (redPixels > 20_000) break
                        delay(100)
                    }
                    assertTrue(redPixels > 20_000, "Inline image block did not paint image pixels (redPixels=$redPixels)")
                    assertEquals(
                        4f / 3f,
                        ArticleImageAspectRatioCache.ratioFor(url) ?: 0f,
                        0.01f,
                    )
                    val currentRoot = root ?: error("No semantics root")
                    assertEquals(null, SemanticsQuery.findByDesc(currentRoot, "放大图片"), "Inline block must not have zoom controls")
                    val imageNode = SemanticsQuery.findByDesc(currentRoot, "测试配图") ?: error("Missing image semantics")
                    assertTrue(SemanticsQuery.click(imageNode), "Inline image click action not found")
                    assertEquals(url, openedUrl)
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
            node.close()
        }
    }
}

class DetailLinkBlockRenderTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun internalPostLinkCardOpensInsideAppWhenCallbackProvided() = runBlocking {
        val loader = ArticleImageLoader(PlatformContext.INSTANCE)
        var openedPostId: String? = null
        try {
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(420, 200, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        DetailBlockContent(
                            block = PostBlock.Hyperlink("l0", "👉点我跳转", "https://mrds.com/archives/165681/"),
                            bodyTextSizeSp = 16,
                            isCompact = true,
                            isFocus = false,
                            isHeroImage = false,
                            imageLoader = loader,
                            localImagePath = null,
                            onOpenImage = {},
                            videoContent = {},
                            onOpenInternalPost = { openedPostId = it },
                        )
                    }
                }
                try {
                    scene.render(100_000_000L).close()
                    delay(50)
                    scene.render(200_000_000L).close()
                    val root = scene.semanticsOwners.first().rootSemanticsNode
                    val textNode = SemanticsQuery.findByText(root, "👉点我跳转") ?: error("Link text not found")
                    assertTrue(SemanticsQuery.click(textNode), "Link card click not dispatched")
                    assertEquals("165681", openedPostId)
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
        }
    }
}

class DetailTallImageRenderTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun narrowTallImageFillsContainerWidthWithoutGreySqueeze() = runBlocking {
        val node = LocalNode()
        val jpeg = BufferedImage(400, 2000, BufferedImage.TYPE_INT_RGB).let { b ->
            val g = b.createGraphics()
            g.color = java.awt.Color(210, 40, 30)
            g.fillRect(0, 0, 400, 2000)
            g.dispose()
            ByteArrayOutputStream().also { ImageIO.write(b, "jpg", it) }.toByteArray()
        }
        node.content["/tall.jpg"] = jpeg
        val url = "${node.origin}/tall.jpg"
        val loader = ArticleImageLoader(PlatformContext.INSTANCE, origins = setOf(node.origin.toString()))
        try {
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(620, 3200, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        DetailBlockContent(
                            block = PostBlock.Image("b0", "img-0", url, "长图"),
                            bodyTextSizeSp = 16,
                            isCompact = false,
                            isFocus = false,
                            isHeroImage = false,
                            imageLoader = loader,
                            localImagePath = null,
                            onOpenImage = {},
                            videoContent = {},
                            modifier = Modifier.fillMaxWidth().width(600.dp),
                        )
                    }
                }
                try {
                    var nanos = 0L
                    var minRedX = 0; var maxRedX = 0; var redCount = 0
                    for (i in 0 until 50) {
                        nanos += 100_000_000L
                        val frame = scene.render(nanos)
                        val bytes = frame.encodeToData(EncodedImageFormat.PNG)!!.bytes
                        frame.close()
                        val buffered = ImageIO.read(ByteArrayInputStream(bytes))
                        minRedX = 9999; maxRedX = -1; redCount = 0
                        for (y in 0 until 600) {
                            for (x in 0 until 620) {
                                val rgb = buffered.getRGB(x, y)
                                if ((rgb ushr 16 and 0xff) > 180 && (rgb ushr 8 and 0xff) < 80) {
                                    if (x < minRedX) minRedX = x
                                    if (x > maxRedX) maxRedX = x
                                    redCount++
                                }
                            }
                        }
                        if (redCount > 50_000) break
                        delay(100)
                    }
                    // Image is 400x2000 (aspect 0.2); at 600dp width its full height should be 3000dp.
                    // Left/right edges of red content must reach the container edges (10..600), not be squeezed into a narrow strip.
                    assertEquals(0.2f, ArticleImageAspectRatioCache.ratioFor(url) ?: 0f, 0.001f)
                    assertTrue(maxRedX - minRedX > 560, "Tall image squeezed horizontally: red span=$minRedX..$maxRedX (expected ~10..610)")
                } finally {
                    scene.close()
                }
            }
        } finally {
            loader.close()
            node.close()
        }
    }
}
