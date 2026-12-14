package com.app.mrds.core.domain

interface ArchiveFileSystem {
    suspend fun readText(relativePath: String): String?

    suspend fun writeTextAtomic(relativePath: String, content: String)

    suspend fun writeBytesAtomic(relativePath: String, bytes: ByteArray)

    suspend fun fileSize(relativePath: String): Long?

    suspend fun sha256Hex(relativePath: String): String?

    suspend fun exists(relativePath: String): Boolean

    suspend fun deleteRecursively(relativePath: String)

    suspend fun resolveAbsolutePath(relativePath: String): String

    suspend fun availableStorageBytes(): Long?
}
