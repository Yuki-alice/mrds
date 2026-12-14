package com.app.mrds.core.media

import java.io.File
import java.security.MessageDigest

internal data class ArchiveCheckResult(
    val valid: Boolean,
    val manifest: VideoArchiveManifest? = null,
    val missingFiles: List<String> = emptyList(),
    val corruptedFiles: List<String> = emptyList(),
    val error: String? = null,
)

internal object ArticleArchiveVerifier {
    const val MANIFEST_NAME: String = "manifest.json"
    private const val TS_PACKET_SIZE = 188
    private const val TS_SYNC_BYTE: Byte = 0x47

    fun verify(dir: File): ArchiveCheckResult {
        val manifestFile = File(dir, MANIFEST_NAME)
        if (!manifestFile.isFile) {
            return ArchiveCheckResult(
                valid = false,
                missingFiles = listOf(MANIFEST_NAME),
                error = "Missing $MANIFEST_NAME",
            )
        }
        val manifest = try {
            VideoArchiveManifest.decodeFromJson(manifestFile.readText()).also { it.validateStructure() }
        } catch (e: Exception) {
            return ArchiveCheckResult(
                valid = false,
                corruptedFiles = listOf(MANIFEST_NAME),
                error = e.message ?: "Invalid $MANIFEST_NAME",
            )
        }

        val missing = mutableListOf<String>()
        val corrupted = mutableListOf<String>()

        val playlistFile = File(dir, manifest.playlist.path)
        if (!playlistFile.isFile) {
            missing.add(manifest.playlist.path)
        } else {
            val playlistBytes = playlistFile.readBytes()
            val playlistText = playlistBytes.decodeToString()
            val digest = sha256Hex(playlistBytes)
            val clean = "://" !in playlistText && "#EXT-X-KEY" !in playlistText
            if (!clean || playlistBytes.size.toLong() != manifest.playlist.bytes || digest != manifest.playlist.sha256) {
                corrupted.add(manifest.playlist.path)
            }
        }

        for (segment in manifest.segments) {
            val segmentFile = File(dir, segment.path)
            if (!segmentFile.isFile) {
                missing.add(segment.path)
                continue
            }
            val size = segmentFile.length()
            if (size != segment.bytes || !hasValidMpegTsHeader(segmentFile, size) || sha256Hex(segmentFile) != segment.sha256) {
                corrupted.add(segment.path)
            }
        }

        return ArchiveCheckResult(
            valid = missing.isEmpty() && corrupted.isEmpty(),
            manifest = manifest,
            missingFiles = missing,
            corruptedFiles = corrupted,
        )
    }

    internal fun hasValidMpegTsHeader(file: File, size: Long): Boolean {
        if (size <= 0L || size % TS_PACKET_SIZE != 0L) return false
        val requiredLength = minOf(size, (TS_PACKET_SIZE * 2 + 1).toLong()).toInt()
        val header = file.inputStream().use { it.readNBytes(requiredLength) }
        if (header.size < requiredLength) return false
        for (offset in 0 until requiredLength step TS_PACKET_SIZE) {
            if (header[offset] != TS_SYNC_BYTE) return false
        }
        return true
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    internal fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65_536)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
