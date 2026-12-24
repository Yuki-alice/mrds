package com.app.mrds.di

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.LocalPlaybackUriResolver
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.network.IosNetworkMonitor
import com.app.mrds.core.network.IosOriginCache
import com.app.mrds.core.network.NetworkMonitor
import com.app.mrds.core.network.OriginCache
import com.app.mrds.data.download.IosArchiveFileSystem
import com.app.mrds.data.download.IosLocalHlsServer
import com.app.mrds.data.download.IosMediaDownloadEngine
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose

internal fun iosPlatformModule(appSupportPath: String): Module = module {
    single<OriginCache> { IosOriginCache() }
    single<NetworkMonitor> {
        IosNetworkMonitor().apply { start() }
    } onClose { it?.close() }
    single<ArchiveFileSystem> { IosArchiveFileSystem(appSupportPath) }
    single<MediaDownloadEngine> { IosMediaDownloadEngine(get(), get()) } onClose { (it as? AutoCloseable)?.close() }
    single<LocalPlaybackUriResolver> { LocalPlaybackUriResolver { abs, isHls -> if (isHls) IosLocalHlsServer.urlForIndex(abs) else null } }
}
