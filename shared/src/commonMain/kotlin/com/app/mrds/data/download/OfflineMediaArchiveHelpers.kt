package com.app.mrds.data.download

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Resolves an HLS segment, key or variant reference against [playlistUrl] without platform URL classes.
 * Supports absolute http(s) URLs, scheme-relative `//host`, root-relative `/path` and relative paths
 * with `.` / `..` normalization, preserving any query or fragment on the reference.
 */
internal fun resolveMediaUri(playlistUrl: String, ref: String): String {
    val cleanRef = ref.trim()
    if (cleanRef.startsWith("http://", ignoreCase = true) || cleanRef.startsWith("https://", ignoreCase = true)) {
        return cleanRef
    }
    val schemeEnd = playlistUrl.indexOf("://")
    require(schemeEnd > 0) { "Invalid playlist URL: $playlistUrl" }
    val scheme = playlistUrl.substring(0, schemeEnd)
    val afterScheme = playlistUrl.substring(schemeEnd + 3)
    val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it < 0) afterScheme.length else it }
    val authority = afterScheme.substring(0, authorityEnd)
    require(authority.isNotEmpty()) { "Playlist URL missing authority: $playlistUrl" }
    val rest = afterScheme.substring(authorityEnd)
    val pathEnd = rest.indexOfFirst { it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
    val basePath = rest.substring(0, pathEnd).ifEmpty { "/" }

    return when {
        cleanRef.startsWith("//") -> "$scheme:$cleanRef"
        cleanRef.startsWith("/") -> {
            val (path, suffix) = splitUriPathAndSuffix(cleanRef)
            "$scheme://$authority${normalizeUriPath(path)}$suffix"
        }

        else -> {
            val (refPath, suffix) = splitUriPathAndSuffix(cleanRef)
            if (refPath.isEmpty()) {
                "$scheme://$authority$basePath$suffix"
            } else {
                val dirEnd = basePath.lastIndexOf('/')
                val dir = if (dirEnd < 0) "/" else basePath.substring(0, dirEnd + 1)
                "$scheme://$authority${normalizeUriPath(dir + refPath)}$suffix"
            }
        }
    }
}

private fun splitUriPathAndSuffix(value: String): Pair<String, String> {
    val idx = value.indexOfFirst { it == '?' || it == '#' }
    return if (idx < 0) value to "" else value.substring(0, idx) to value.substring(idx)
}

private fun normalizeUriPath(path: String): String {
    val keepTrailingSlash = path.endsWith('/') || path.endsWith("/.") || path.endsWith("/..")
    val segments = ArrayList<String>()
    for (segment in path.split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
            else -> segments.add(segment)
        }
    }
    val joined = segments.joinToString("/", prefix = "/")
    return if (keepTrailingSlash && !joined.endsWith('/')) "$joined/" else joined
}

/** RFC 8216 default IV: big-endian 128-bit integer formed from the segment media sequence. */
internal fun sequenceToIv16(sequence: Long): ByteArray {
    require(sequence >= 0L) { "HLS media sequence must be non-negative: $sequence" }
    return ByteArray(16).also { iv ->
        for (i in 0 until 8) {
            iv[8 + i] = (sequence ushr (56 - i * 8)).toByte()
        }
    }
}

/** Parses an optional `0x` prefixed hex IV (up to 32 hex digits) into a zero-padded 16-byte IV. */
internal fun parseHexIv(hex: String): ByteArray {
    val clean = hex.trim().removePrefix("0x").removePrefix("0X")
    require(clean.isNotEmpty() && clean.length <= 32 && clean.all { it.isHexDigit() }) {
        "Invalid AES-128 IV hex string: $hex"
    }
    val padded = clean.padStart(32, '0')
    return ByteArray(16) { i ->
        padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }
}

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

internal object HlsSegmentCipher {
    private val keyDecoder by lazy { CryptographyProvider.Default.get(AES.CBC).keyDecoder() }

    @OptIn(DelicateCryptographyApi::class)
    fun decrypt(key16: ByteArray, iv16: ByteArray, data: ByteArray): ByteArray {
        require(key16.size == 16) { "AES-128 key must be 16 bytes, got ${key16.size}" }
        require(iv16.size == 16) { "AES-128 IV must be 16 bytes, got ${iv16.size}" }
        require(data.isNotEmpty() && data.size % 16 == 0) {
            "AES-CBC ciphertext must be a non-empty multiple of 16 bytes, got ${data.size}"
        }
        val key = keyDecoder.decodeFromByteArrayBlocking(AES.Key.Format.RAW, key16)
        // Cryptography AES.CBC decrypts with PKCS#7 unpadding (verified against JCE AES/CBC/PKCS5Padding).
        return key.cipher().decryptWithIvBlocking(iv16, data)
    }
}

internal data class HlsSegmentProgress(
    val index: Int,
    val bytes: Long,
    val sha256: String,
)

internal data class HlsDownloadProgress(
    val sourceUrl: String,
    val completed: Map<Int, HlsSegmentProgress>,
)

/** Hand-built JSON codec for HLS resume progress so resume survives process death and hash mismatches. */
internal object HlsProgressCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val sha256Regex = Regex("[0-9a-f]{64}")

    fun encode(sourceUrl: String, completed: Collection<HlsSegmentProgress>): String = buildJsonObject {
        put("version", 1)
        put("sourceUrl", sourceUrl)
        put(
            "segments",
            buildJsonArray {
                for (entry in completed.sortedBy { it.index }) {
                    add(
                        buildJsonObject {
                            put("index", entry.index)
                            put("bytes", entry.bytes)
                            put("sha256", entry.sha256)
                        },
                    )
                }
            },
        )
    }.toString()

    fun decode(text: String): HlsDownloadProgress? = runCatching {
        val root = json.parseToJsonElement(text).jsonObject
        val sourceUrl = root["sourceUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val segments = root["segments"]?.jsonArray ?: return null
        val map = HashMap<Int, HlsSegmentProgress>(segments.size)
        for (element in segments) {
            val obj = element.jsonObject
            val index = obj["index"]?.jsonPrimitive?.intOrNull ?: return null
            val bytes = obj["bytes"]?.jsonPrimitive?.longOrNull ?: return null
            val sha = obj["sha256"]?.jsonPrimitive?.contentOrNull ?: return null
            if (index < 0 || bytes <= 0L || !sha256Regex.matches(sha)) return null
            map[index] = HlsSegmentProgress(index = index, bytes = bytes, sha256 = sha)
        }
        HlsDownloadProgress(sourceUrl = sourceUrl, completed = map)
    }.getOrNull()
}
