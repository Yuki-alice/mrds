package com.app.mrds.data.download

import com.app.mrds.core.domain.ArchiveFileSystem
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.toByteString
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosArchiveFileSystem(
    baseDirectoryPath: String,
) : ArchiveFileSystem {
    private val rootPath = "${baseDirectoryPath.trimEnd('/')}/archives"
    private val fileManager = NSFileManager.defaultManager

    override suspend fun readText(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (!fileManager.fileExistsAtPath(target)) return@withContext null
        NSString.stringWithContentsOfFile(target, encoding = NSUTF8StringEncoding, error = null)
    }

    override suspend fun writeTextAtomic(relativePath: String, content: String) {
        writeBytesAtomic(relativePath, content.encodeToByteArray())
    }

    override suspend fun writeBytesAtomic(relativePath: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        val parent = target.substringBeforeLast('/', missingDelimiterValue = "")
        if (parent.isNotEmpty()) {
            fileManager.createDirectoryAtPath(parent, withIntermediateDirectories = true, attributes = null, error = null)
        }
        val data = bytes.toNsData()
        check(data.writeToFile(target, atomically = true)) {
            "Failed to write iOS archive file $relativePath"
        }
    }

    override suspend fun fileSize(relativePath: String): Long? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        val attrs = fileManager.attributesOfItemAtPath(target, error = null) ?: return@withContext null
        (attrs[NSFileSize] as? NSNumber)?.longLongValue
    }

    override suspend fun sha256Hex(relativePath: String): String? = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        val data = NSData.dataWithContentsOfFile(target) ?: return@withContext null
        data.toByteArray().toByteString().sha256().hex()
    }

    override suspend fun exists(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        fileManager.fileExistsAtPath(resolveSafe(relativePath))
    }

    override suspend fun deleteRecursively(relativePath: String) = withContext(Dispatchers.IO) {
        val target = resolveSafe(relativePath)
        if (fileManager.fileExistsAtPath(target)) {
            fileManager.removeItemAtPath(target, error = null)
        }
        Unit
    }

    override suspend fun resolveAbsolutePath(relativePath: String): String =
        resolveSafe(relativePath)

    override suspend fun availableStorageBytes(): Long? = withContext(Dispatchers.IO) {
        fileManager.createDirectoryAtPath(rootPath, withIntermediateDirectories = true, attributes = null, error = null)
        val attrs = fileManager.attributesOfFileSystemForPath(rootPath, error = null) ?: return@withContext null
        (attrs[NSFileSystemFreeSize] as? NSNumber)?.longLongValue
    }

    private fun resolveSafe(relativePath: String): String {
        val clean = ArchiveRelativePaths.validate(relativePath)
        return "$rootPath/$clean"
    }

    private fun ByteArray.toNsData(): NSData {
        if (isEmpty()) return NSData()
        return usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
        }
    }

    private fun NSData.toByteArray(): ByteArray {
        val len = length.toInt()
        if (len <= 0) return ByteArray(0)
        return ByteArray(len).apply {
            usePinned { pinned ->
                memcpy(pinned.addressOf(0), bytes, length)
            }
        }
    }
}
