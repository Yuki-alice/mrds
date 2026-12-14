package com.app.mrds.core.media

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class VideoArchiveFile(
    val path: String,
    val bytes: Long,
    val sha256: String,
)

@Serializable
internal data class VideoArchiveManifest(
    val schemaVersion: Int = SCHEMA_VERSION,
    val postId: String,
    val mediaId: String,
    val downloadId: String,
    val playlist: VideoArchiveFile,
    val segments: List<VideoArchiveFile>,
    val totalBytes: Long,
) {
    fun validateStructure() {
        require(schemaVersion == SCHEMA_VERSION) { "Unsupported archive schemaVersion: $schemaVersion" }
        require(postId.isNotBlank()) { "postId must not be blank" }
        require(mediaId.isNotBlank()) { "mediaId must not be blank" }
        require(downloadId.isNotBlank()) { "downloadId must not be blank" }
        require(playlist.path == PLAYLIST_NAME) { "Unexpected playlist path: ${playlist.path}" }
        require(playlist.bytes > 0L) { "Playlist size must be positive" }
        require(SHA256_REGEX.matches(playlist.sha256)) { "Invalid playlist sha256" }
        require(segments.isNotEmpty()) { "Archive must contain at least one segment" }
        val seen = HashSet<String>(segments.size)
        for (segment in segments) {
            require(SEGMENT_NAME_REGEX.matches(segment.path)) { "Invalid segment path: ${segment.path}" }
            require(seen.add(segment.path)) { "Duplicate segment path: ${segment.path}" }
            require(segment.bytes > 0L) { "Segment ${segment.path} size must be positive" }
            require(SHA256_REGEX.matches(segment.sha256)) { "Invalid segment sha256 for ${segment.path}" }
        }
        require(totalBytes == segments.sumOf { it.bytes }) { "totalBytes does not match sum of segment sizes" }
    }

    fun encodeToJson(): String = json.encodeToString(serializer(), this)

    companion object {
        const val SCHEMA_VERSION: Int = 1
        const val PLAYLIST_NAME: String = "index.m3u8"
        private val SEGMENT_NAME_REGEX = Regex("""[0-9]+\.ts""")
        private val SHA256_REGEX = Regex("""[0-9a-f]{64}""")
        private val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = false
        }

        fun decodeFromJson(text: String): VideoArchiveManifest = json.decodeFromString(serializer(), text)
    }
}
