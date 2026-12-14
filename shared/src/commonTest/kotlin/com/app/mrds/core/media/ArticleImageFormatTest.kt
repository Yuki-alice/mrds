package com.app.mrds.core.media

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class ArticleImageFormatTest {
    private val pixel = Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
    )

    @Test
    fun acceptsPlainImagesAndPublicCdnEncoding() {
        // Independently encoded from the synthetic 1x1 PNG with the .NET AES implementation.
        val encrypted = Base64.decode(
            "3eKMR0wnLS34vbK+a7RYO+Sg59cqbQxbd0uXTdOuo7t0Xs7f/M1dDsDbWWqwC4g9AKT1IB7DvytA8RdQSmxYW/GcTy5a+kUZSlbJCedzEG8=",
        )
        assertSame(pixel, ArticleImageFormat.unpack(pixel))
        assertContentEquals(pixel, ArticleImageFormat.unpack(encrypted))
    }

    @Test
    fun rejectsMalformedAndOversizedImagesBeforeBitmapAllocation() {
        val oversize = pixel.copyOf().apply { this[16] = 1 }
        val truncated = byteArrayOf(-1, -40, -1, -32, 0, 100, 0, 0, 0, 0, -1, -39)
        for (invalid in listOf(oversize, truncated, byteArrayOf(), ByteArray(31), "<html>error</html>".encodeToByteArray())) {
            assertFailsWith<IllegalArgumentException> { ArticleImageFormat.unpack(invalid) }
        }
    }
}
