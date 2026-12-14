package com.app.mrds.core

import coil3.PlatformContext
import coil3.decode.DataSource
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.MediaStore
import com.github.panpf.zoomimage.compose.subsampling.asComposeBitmap
import com.github.panpf.zoomimage.subsampling.internal.createTileDecoder
import com.github.panpf.zoomimage.util.IntRectCompat
import com.github.panpf.zoomimage.util.IntSizeCompat
import com.github.panpf.zoomimage.util.Logger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class NativeImageTest {
    @Test
    fun oneTransferThenReopenTallImageWithoutServer() = runBlocking {
        val root = Files.createTempDirectory("zoom-cache-")
        try {
            val cache = root.toString().toPath()
            val origin = LocalNode().use { node ->
                val source = BufferedImage(1024, 16384, BufferedImage.TYPE_BYTE_GRAY)
                val pen = source.createGraphics()
                pen.color = Color.WHITE
                pen.fillRect(0, 8192, 1024, 256)
                pen.dispose()
                node.content["/tall.png"] = ByteArrayOutputStream().use {
                    ImageIO.write(source, "png", it)
                    it.toByteArray()
                }
                source.flush()
                val base = node.origin.toString()
                ArticleImageLoader(PlatformContext.INSTANCE, setOf(base), cache).use { loader ->
                    val hits = List(3) { async { loader.load("$base/tall.png", 512) } }.awaitAll()
                    assertEquals(1, hits.count { it.dataSource == DataSource.NETWORK })
                    assertEquals(DataSource.MEMORY_CACHE, loader.load("$base/tall.png", 512).dataSource)
                    assertEquals(listOf("/tall.png"), node.requests.toList())
                }
                base
            }
            ArticleImageLoader(PlatformContext.INSTANCE, setOf(origin), cache).use { loader ->
                val thumb = loader.load("$origin/tall.png", 512)
                assertEquals(DataSource.DISK, thumb.dataSource)
                assertEquals(32, thumb.image.width)
                assertEquals(512, thumb.image.height)
                createTileDecoder(
                    Logger("TallImage"), loader.subsamplingSource(thumb),
                    IntSizeCompat(thumb.image.width, thumb.image.height), emptyList(),
                ).getOrThrow().use { decoder ->
                    assertEquals(16384, decoder.imageInfo.height)
                    for (top in listOf(0, 8192, 16128)) {
                        val region = IntRectCompat(0, top, 256, top + 256)
                        checkNotNull(decoder.decode(region, 1)).use { tile ->
                            val pixels = IntArray(256 * 256)
                            tile.asComposeBitmap().readPixels(pixels)
                            assertEquals(if (top == 8192) Color.WHITE.rgb else Color.BLACK.rgb, pixels[123])
                        }
                    }
                }
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun refuseInvalidResponsesAndAllowTheNextPicture() = runBlocking {
        val root = Files.createTempDirectory("native-image-")
        try {
            LocalNode().use { node ->
                val bytes = ByteArrayOutputStream().use {
                    ImageIO.write(BufferedImage(30, 60, BufferedImage.TYPE_INT_RGB), "png", it)
                    it.toByteArray()
                }
                node.content["/picture.png"] = bytes
                node.content["/error.jpg"] = "<html>error</html>".encodeToByteArray()
                val store = MediaStore(setOf(node.origin))
                val cache = root.resolve("cache").toString().toPath()
                ArticleImageLoader(PlatformContext.INSTANCE, setOf(node.origin.toString()), cache).use { loader ->
                    suspend fun save(path: String) = store.image(
                        loader.original(loader.load(node.origin.resolve(path).toString())), root.resolve("saved"),
                    )
                    assertFailsWith<IllegalArgumentException> { loader.load("https://other.invalid/pic.jpg") }
                    assertEquals(0, node.requests.size)
                    assertFailsWith<IllegalStateException> { save("/missing") }
                    node.responseCode = 302
                    assertFailsWith<IllegalStateException> { save("/picture.png") }
                    node.responseCode = 200
                    assertFailsWith<IllegalArgumentException> { save("/error.jpg") }
                    // A valid PNG header with missing pixel data passes the format check but must
                    // be evicted when the platform decoder fails, so the same URL can recover.
                    node.content["/picture.png"] = bytes.copyOf(24)
                    assertFailsWith<Exception> { save("/picture.png") }
                    assertFalse(Files.exists(root.resolve("saved")))
                    node.content["/picture.png"] = bytes
                    val file = save("/picture.png")
                    assertContentEquals(bytes, Files.readAllBytes(file))
                    loader.coil.memoryCache?.clear()
                    loader.coil.diskCache?.clear()
                    assertEquals(DataSource.NETWORK, loader.load(node.origin.resolve("/picture.png").toString()).dataSource)
                    assertContentEquals(bytes, Files.readAllBytes(file))
                }
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
