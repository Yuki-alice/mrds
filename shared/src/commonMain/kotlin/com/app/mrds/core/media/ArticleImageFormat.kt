package com.app.mrds.core.media

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES

/** The public image CDN uses the same fixed UTF-8 parameters as the site's article loader. */
internal object ArticleImageFormat {
    private val key by lazy {
        CryptographyProvider.Default.get(AES.CBC).keyDecoder()
            .decodeFromByteArrayBlocking(AES.Key.Format.RAW, "f5d965df75336270".encodeToByteArray())
    }

    @OptIn(DelicateCryptographyApi::class)
    fun unpack(response: ByteArray): ByteArray {
        val image = if (response.knownHeader()) response else {
            require(response.isNotEmpty() && response.size % 16 == 0) { "Invalid image payload" }
            key.cipher().decryptWithIvBlocking("97b60394abc2fbe1".encodeToByteArray(), response)
        }
        require(image.knownHeader()) { "Unrecognized image" }
        val (width, height) = image.dimensions()
        // Only a bounded preview is requested from Coil. ZoomImage reads regions of the original.
        require(width in 1..65535 && height in 1..65535 && width.toLong() * height <= 64_000_000) {
            "Image exceeds pixel budget"
        }
        return image
    }

    private fun ByteArray.byte(i: Int) = this[i].toInt() and 255
    private fun ByteArray.be16(i: Int) = byte(i) * 256 + byte(i + 1)
    private fun ByteArray.le16(i: Int) = byte(i) + 256 * byte(i + 1)
    private fun ByteArray.be32(i: Int) = (be16(i) shl 16) or be16(i + 2)
    private fun ByteArray.ascii(i: Int, n: Int) = decodeToString(i, i + n)

    private fun ByteArray.knownHeader() = size >= 12 && (
        (be16(0) == 0xffd8 && byte(2) == 255) ||
            (be32(0) == 0x89504e47.toInt() && be32(4) == 0x0d0a1a0a) ||
            ascii(0, 6) in setOf("GIF87a", "GIF89a") ||
            (ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP")
        )

    // Check the encoded dimensions before asking the platform to allocate a full bitmap.
    private fun ByteArray.dimensions(): Pair<Int, Int> {
        if (be16(0) == 0xffd8) {
            require(be16(size - 2) == 0xffd9) { "Truncated JPEG" }
            var pos = 2
            while (pos + 4 <= size && byte(pos) == 255) {
                while (pos < size && byte(pos) == 255) pos++
                require(pos + 3 <= size)
                val marker = byte(pos++)
                val length = be16(pos)
                require(length >= 2 && pos + length <= size)
                if (marker in 0xc0..0xc3) {
                    require(length >= 8)
                    return be16(pos + 5) to be16(pos + 3)
                }
                if (marker == 0xda || marker == 0xd9) break
                pos += length
            }
            throw IllegalArgumentException("Missing JPEG dimensions")
        }
        if (ascii(0, 3) == "GIF") return le16(6) to le16(8)
        require(size >= 24)
        if (ascii(1, 3) == "PNG") {
            require(ascii(12, 4) == "IHDR")
            return be32(16) to be32(20)
        }
        require(size >= 30)
        return when (ascii(12, 4)) {
            "VP8 " -> (le16(26) and 0x3fff) to (le16(28) and 0x3fff)
            "VP8L" -> (1 + (le16(21) and 0x3fff)) to (1 + ((le16(22) ushr 6) or ((byte(24) and 15) shl 10)))
            "VP8X" -> (1 + le16(24) + (byte(26) shl 16)) to (1 + le16(27) + (byte(29) shl 16))
            else -> throw IllegalArgumentException("Unsupported WebP")
        }
    }
}
