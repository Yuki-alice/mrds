package com.app.mrds.di

import android.content.Context
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.network.AndroidNetworkMonitor
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.NetworkMonitor
import com.app.mrds.core.network.OriginCache
import com.app.mrds.data.download.AndroidArchiveFileSystem
import com.app.mrds.data.download.AndroidMediaDownloadEngine
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose
import java.io.File

internal fun androidPlatformModule(appContext: Context): Module = module {
    val context = appContext.applicationContext
    single<OriginCache> { FileOriginCache(File(context.filesDir, "origin.txt")) }
    single<NetworkMonitor> {
        AndroidNetworkMonitor(context).apply { start() }
    } onClose { it?.close() }
    single<ArchiveFileSystem> { AndroidArchiveFileSystem(File(context.filesDir, "archives")) }
    single<MediaDownloadEngine> { AndroidMediaDownloadEngine(context, get(), get()) }
}
