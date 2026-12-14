package com.app.mrds.di

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.JvmNetworkMonitor
import com.app.mrds.core.network.NetworkMonitor
import com.app.mrds.core.network.OriginCache
import com.app.mrds.data.download.JvmArchiveFileSystem
import com.app.mrds.data.download.JvmMediaDownloadEngine
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose
import java.nio.file.Files
import java.nio.file.Path

internal fun defaultDesktopDataDir(): Path {
    val userHome = Path.of(System.getProperty("user.home"))
    val osName = System.getProperty("os.name")
    val dataHome = when {
        osName.startsWith("Windows", ignoreCase = true) ->
            System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: userHome.resolve("AppData").resolve("Local")
        osName.startsWith("Mac", ignoreCase = true) ->
            userHome.resolve("Library").resolve("Application Support")
        else ->
            System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?.takeIf { it.isAbsolute } ?: userHome.resolve(".local").resolve("share")
    }
    return Files.createDirectories(dataHome.resolve("Mrds"))
}

internal fun jvmPlatformModule(dataDir: Path = defaultDesktopDataDir()): Module = module {
    val root = Files.createDirectories(dataDir)
    single<OriginCache> { FileOriginCache(root.resolve("origin.txt")) }
    single<NetworkMonitor> {
        JvmNetworkMonitor().apply { start() }
    } onClose { it?.close() }
    single<ArchiveFileSystem> { JvmArchiveFileSystem(root.resolve("archives")) }
    single<MediaDownloadEngine> { JvmMediaDownloadEngine(get(), get()) }
}
