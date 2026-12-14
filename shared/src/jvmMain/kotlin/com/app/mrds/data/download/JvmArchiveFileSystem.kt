package com.app.mrds.data.download

import com.app.mrds.core.domain.ArchiveFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest

internal class JvmArchiveFileSystem(
    private val rootDir: Path,
) : ArchiveFileSystem {
    private val normalizedRoot: Path by lazy {
        Files.createDirectories(rootDir).toAbsolutePath().normalize()
    }

    override suspend fun readText(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (Files.isRegularFile(target)) Files.readString(target) else null
    }

    override suspend fun writeTextAtomic(relativePath: String, content: String) {
        writeBytesAtomic(relativePath, content.encodeToByteArray())
    }

    override suspend fun writeBytesAtomic(relativePath: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        val parent = Files.createDirectories(requireNotNull(target.parent) { "Missing parent directory" })
        val temp = Files.createTempFile(parent, ".tmp-", ".part")
        try {
            Files.write(temp, bytes)
            Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
        Unit
    }

    override suspend fun fileSize(relativePath: String): Long? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (Files.isRegularFile(target)) Files.size(target) else null
    }

    override suspend fun sha256Hex(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (!Files.isRegularFile(target)) return@withContext null
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65_536)
        Files.newInputStream(target).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    override suspend fun exists(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        Files.exists(resolveSafe(relativePath))
    }

    override suspend fun deleteRecursively(relativePath: String) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (Files.exists(target)) {
            target.toFile().deleteRecursively()
        }
        Unit
    }

    override suspend fun resolveAbsolutePath(relativePath: String): String = withContext(Dispatchers.IO) {
        resolveSafe(relativePath).toString()
    }

    override suspend fun availableStorageBytes(): Long? = withContext(Dispatchers.IO) {
        Files.createDirectories(normalizedRoot)
        Files.getFileStore(normalizedRoot).usableSpace
    }

    private fun resolveSafe(relativePath: String): Path {
        val clean = ArchiveRelativePaths.validate(relativePath)
        val resolved = normalizedRoot.resolve(clean).normalize()
        require(resolved == normalizedRoot || resolved.startsWith(normalizedRoot)) {
            "Path escapes archive root: $relativePath"
        }
        return resolved
    }
}
