package com.app.mrds.core.media

/** Never copy source URLs or key references to an offline playlist. */
internal sealed interface HlsPlaylist {
    data class Variant(val bandwidth: Long, val uri: String)
    data class Master(val variants: List<Variant>) : HlsPlaylist {
        fun select(maxBitrate: Long): Variant = variants.filter { it.bandwidth <= maxBitrate }
            .maxByOrNull { it.bandwidth } ?: variants.minBy { it.bandwidth }
    }

    class Aes128(val uri: String, val iv: String?)
    data class Segment(
        val duration: Double, val uri: String, val discontinuity: Boolean,
        val sequence: Long, val key: Aes128?,
    )
    data class Vod(val segments: List<Segment>) : HlsPlaylist {
        fun localIndex(): String = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:3")
            appendLine("#EXT-X-TARGETDURATION:" + kotlin.math.ceil(segments.maxOf { it.duration }).toInt())
            segments.forEachIndexed { index, segment ->
                if (segment.discontinuity) appendLine("#EXT-X-DISCONTINUITY")
                appendLine("#EXTINF:" + segment.duration + ",")
                appendLine("$index.ts")
            }
            appendLine("#EXT-X-ENDLIST")
        }
    }

    companion object {
        private fun parseKey(line: String): Aes128? {
            val attrs = line.substringAfter(':')
            if (attrs == "METHOD=NONE") return null
            val fields = mutableMapOf<String, String>()
            var offset = 0
            val attribute = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,"]+)(?:,|$)""")
            while (offset < attrs.length) {
                val match = requireNotNull(attribute.matchAt(attrs, offset))
                val (name, value) = match.destructured
                require(fields.put(name, value.removeSurrounding("\"")) == null)
                offset = match.range.last + 1
            }
            require(fields["METHOD"] == "AES-128" && (fields["KEYFORMAT"] ?: "identity") == "identity") {
                "Unsupported HLS key format"
            }
            val iv = fields["IV"]?.let {
                require(Regex("0[xX][a-fA-F0-9]{1,32}").matches(it))
                it.drop(2).padStart(32, '0')
            }
            return Aes128(requireNotNull(fields["URI"]).also { require(it.isNotBlank()) }, iv)
        }

        fun parse(text: String): HlsPlaylist {
            val lines = text.removePrefix("\uFEFF").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            require(lines.firstOrNull() == "#EXTM3U") { "Invalid playlist header" }
            val variants = mutableListOf<Variant>()
            val segments = mutableListOf<Segment>()
            var bitrate: Long? = null
            var duration: Double? = null
            var gap = false
            var end = false
            var key: Aes128? = null
            var sequence = 0L
            for (line in lines.drop(1)) {
                require(!end) { "Unexpected data after ENDLIST" }
                when {
                    line.startsWith("#EXT-X-STREAM-INF:") -> {
                        require(bitrate == null && duration == null && segments.isEmpty())
                        bitrate = requireNotNull(Regex("""[:,]BANDWIDTH=(\d+)""").find(line)).groupValues[1].toLong()
                        require(bitrate > 0)
                    }
                    line.startsWith("#EXTINF:") -> {
                        require(duration == null && bitrate == null && variants.isEmpty())
                        duration = line.substringAfter(':').substringBefore(',').toDouble()
                        require(duration.isFinite() && duration > 0)
                    }
                    line == "#EXT-X-DISCONTINUITY" -> gap = true
                    line == "#EXT-X-ENDLIST" -> end = true
                    line.startsWith("#EXT-X-KEY:") -> key = parseKey(line)
                    line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                        sequence = line.substringAfter(':').toLong()
                        require(segments.isEmpty() && sequence >= 0)
                    }
                    line.startsWith("#EXT-X-WJ-T:") -> continue
                    line.startsWith("#EXT-X-") -> require(line.substringBefore(':') in setOf(
                        "#EXT-X-TARGETDURATION", "#EXT-X-VERSION", "#EXT-X-MEDIA-SEQUENCE",
                        "#EXT-X-PLAYLIST-TYPE", "#EXT-X-INDEPENDENT-SEGMENTS", "#EXT-X-PROGRAM-DATE-TIME",
                    )) { "Unsupported HLS tag: " + line.substringBefore(':') }
                    line.startsWith("#") -> continue
                    bitrate != null -> {
                        variants.add(Variant(bitrate, line))
                        bitrate = null
                    }
                    else -> {
                        require(sequence >= 0)
                        segments.add(Segment(requireNotNull(duration), line, gap, sequence++, key))
                        duration = null
                        gap = false
                    }
                }
            }
            require(bitrate == null && duration == null && !gap)
            if (variants.isNotEmpty()) return Master(variants)
            require(end && segments.isNotEmpty()) { "Incomplete or live HLS" }
            return Vod(segments)
        }
    }
}
