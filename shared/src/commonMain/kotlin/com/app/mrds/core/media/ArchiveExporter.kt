package com.app.mrds.core.media

import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import okio.ByteString.Companion.toByteString

internal data class ExportResult(
    val bytes: Long,
    val sha256: String,
)

internal object ArchiveExporter {
    suspend fun exportFile(source: PlatformFile, destination: PlatformFile): ExportResult {
        val sourceBytes = source.readBytes()
        val expectedHash = sourceBytes.toByteString().sha256().hex()
        try {
            destination.write(sourceBytes)
        } catch (e: CancellationException) {
            throw e
        }
        val writtenBytes = destination.readBytes()
        val actualHash = writtenBytes.toByteString().sha256().hex()
        check(writtenBytes.size == sourceBytes.size && actualHash == expectedHash) {
            "Exported file digest mismatch"
        }
        return ExportResult(bytes = writtenBytes.size.toLong(), sha256 = actualHash)
    }

    suspend fun verifyExport(source: PlatformFile, exported: PlatformFile): Boolean {
        val sourceBytes = source.readBytes()
        val exportedBytes = exported.readBytes()
        return sourceBytes.size == exportedBytes.size &&
            sourceBytes.toByteString().sha256() == exportedBytes.toByteString().sha256()
    }
}
