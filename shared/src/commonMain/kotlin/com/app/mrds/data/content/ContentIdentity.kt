package com.app.mrds.data.content

import com.app.mrds.core.parser.ContentBlock
import okio.ByteString.Companion.encodeUtf8

/**
 * Stable, content-derived identity for parsed blocks and media.
 *
 * Positional legacy IDs (`block-N`, `img-N`, `vid-N`) remain only as a migration input.
 * New IDs intentionally avoid depending on the surrounding block index so inserting or
 * reordering content does not move existing reading and playback records.
 */
internal object ContentIdentity {
    private val SAFE_ID = Regex("""[A-Za-z0-9._-]+""")
    private val POSITIONAL_VIDEO_ID = Regex("""vid-\d+""")
    private val VOLATILE_QUERY_KEYS = setOf("sign", "signature", "expires", "expire", "token", "auth_key")
    private val WHITESPACE = Regex("""\s+""")

    fun normalizeText(value: String): String = value.replace(WHITESPACE, " ").trim()

    fun normalizeUrl(value: String): String {
        val withoutFragment = value.trim().substringBefore('#')
        val queryStart = withoutFragment.indexOf('?')
        if (queryStart < 0) return withoutFragment
        val kept = withoutFragment.substring(queryStart + 1)
            .split('&')
            .filter {
                it.isNotBlank() &&
                    !it.startsWith("utm_", ignoreCase = true) &&
                    it.substringBefore('=') !in VOLATILE_QUERY_KEYS
            }
            .sorted()
        return withoutFragment.substring(0, queryStart) + if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    }

    fun textMaterial(kind: String, value: String): String = "text|${kind.trim()}|${normalizeText(value)}"

    fun linkMaterial(label: String, url: String): String = "link|${normalizeText(label)}|${normalizeUrl(url)}"

    fun imageMaterial(url: String, alt: String): String = "image|${normalizeUrl(url)}|${normalizeText(alt)}"

    fun videoMaterial(sourceId: String?, sources: List<Triple<String, String, String>>): String =
        "video|${sourceId.orEmpty()}|" +
            sources.joinToString("|") { (quality, type, url) -> "$quality|$type|${normalizeUrl(url)}" }

    fun missingMaterial(kind: String, index: Int): String = "missing|${kind.trim()}|$index"

    fun materialFor(block: ContentBlock, index: Int): String = when (block) {
        is ContentBlock.Text -> textMaterial(block.kind, block.value)
        is ContentBlock.Hyperlink -> linkMaterial(block.label, block.url)
        is ContentBlock.Image -> imageMaterial(block.url, block.alt)
        is ContentBlock.Video -> videoMaterial(block.id, block.sources.map { Triple(it.quality, it.type, it.url) })
        is ContentBlock.Missing -> missingMaterial(block.kind, index)
    }

    fun occurrences(materials: List<String>): List<Int> {
        val counts = HashMap<String, Int>()
        return materials.map { material ->
            val next = (counts[material] ?: 0) + 1
            counts[material] = next
            next
        }
    }

    fun mediaOccurrences(materials: List<String>): List<Int> = occurrences(
        materials.filter { it.startsWith("image|") || it.startsWith("video|") },
    )

    fun stableId(prefix: String, material: String, occurrence: Int): String {
        val digest = "$material#$occurrence".encodeUtf8().sha256().hex().take(20)
        return "$prefix-$digest"
    }

    fun blockId(material: String, occurrence: Int): String = stableId("blk", material, occurrence)

    fun imageMediaId(material: String, occurrence: Int): String = stableId("img", material, occurrence)

    fun videoMediaId(material: String, occurrence: Int): String = stableId("vid", material, occurrence)

    fun isSafeSourceVideoId(value: String?): Boolean {
        val trimmed = value?.trim().orEmpty()
        return trimmed.isNotEmpty() && SAFE_ID.matches(trimmed) && !POSITIONAL_VIDEO_ID.matches(trimmed)
    }

    fun isLegacyPositionalVideoId(value: String): Boolean = POSITIONAL_VIDEO_ID.matches(value)
}
