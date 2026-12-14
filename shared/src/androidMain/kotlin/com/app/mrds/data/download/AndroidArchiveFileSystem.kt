package com.app.mrds.data.download

import android.os.StatFs
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.media.ArticleArchiveVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class AndroidArchiveFileSystem(
    private val rootDir: File,
) : ArchiveFileSystem {
    private val canonicalRoot: File by lazy {
        rootDir.mkdirs()
        rootDir.canonicalFile
    }

    override suspend fun readText(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (target.isFile) target.readText() else null
    }

    override suspend fun writeTextAtomic(relativePath: String, content: String) {
        writeBytesAtomic(relativePath, content.encodeToByteArray())
    }

    override suspend fun writeBytesAtomic(relativePath: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        val parent = requireNotNull(target.parentFile) { "Missing parent directory" }
        parent.mkdirs()
        val temp = File(parent, ".tmp-${UUID.randomUUID()}")
        try {
            temp.writeBytes(bytes)
            if (target.exists() && !target.delete()) {
                error("Failed to replace $relativePath")
            }
            if (!temp.renameTo(target)) {
                target.writeBytes(bytes)
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    override suspend fun fileSize(relativePath: String): Long? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (target.isFile) target.length() else null
    }

    override suspend fun sha256Hex(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (target.isFile) ArticleArchiveVerifier.sha256Hex(target) else null
    }

    override suspend fun exists(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        resolveSafe(relativePath).exists()
    }

    override suspend fun deleteRecursively(relativePath: String) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (target.exists()) {
            target.deleteRecursively()
        }
        Unit
    }

    override suspend fun resolveAbsolutePath(relativePath: String): String = withContext(Dispatchers.IO) {
        resolveSafe(relativePath).absolutePath
    }

    override suspend fun availableStorageBytes(): Long? = withContext(Dispatchers.IO) {
        rootDir.mkdirs()
        StatFs(rootDir.absolutePath).availableBytes
    }

    private fun resolveSafe(relativePath: String): File {
        val clean = ArchiveRelativePaths.validate(relativePath)
        val resolved = File(canonicalRoot, clean)
        val normalized = resolved.canonicalFile
        val rootPath = canonicalRoot.path.trimEnd(File.separatorChar)
        val targetPath = normalized.path
        require(targetPath == rootPath || targetPath.startsWith("$rootPath${File.separatorChar}")) {
            "Path escapes archive root: $relativePath"
        }
        return resolved
    }
}
