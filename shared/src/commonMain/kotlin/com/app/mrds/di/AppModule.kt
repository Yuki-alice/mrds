package com.app.mrds.di

import androidx.room3.RoomDatabase
import coil3.PlatformContext
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.ArticlePlayback
import com.app.mrds.core.network.PublicTransport
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.data.content.DefaultContentRepository
import com.app.mrds.data.download.DefaultDownloadRepository
import com.app.mrds.data.download.DownloadCoordinator
import com.app.mrds.data.library.DefaultLibraryRepository
import com.app.mrds.data.network.DefaultNetworkDiagnosticsRepository
import com.app.mrds.data.settings.DefaultPreferencesRepository
import com.app.mrds.feature.detail.di.detailModule
import com.app.mrds.feature.download.di.downloadModule
import com.app.mrds.feature.feed.di.feedModule
import com.app.mrds.feature.profile.di.profileModule
import com.app.mrds.feature.search.di.searchModule
import com.app.mrds.feature.settings.di.settingsModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose
import kotlin.time.Clock

internal const val DATABASE_NAME = "mrds.db"

internal fun interface DatabaseBuilder {
    fun create(): RoomDatabase.Builder<AppDatabase>
}

internal fun appModule(
    databaseBuilder: DatabaseBuilder,
    context: PlatformContext,
    platformModule: Module,
): Module = module {
    includes(platformModule)

    single<PlatformContext> { context }
    single<Clock> { Clock.System }
    single { PublicTransport() } onClose { it?.close() }
    single { ArticleImageLoader(get(), sharedClient = get<PublicTransport>().client) } onClose { it?.close() }
    single { databaseBuilder }
    single { createAppDatabase(get<DatabaseBuilder>().create()) } onClose { it?.close() }

    single { get<AppDatabase>().postIndex() }
    single { get<AppDatabase>().playback() }
    single { get<AppDatabase>().library() }
    single { get<AppDatabase>().downloads() }
    single { get<AppDatabase>().offlineArchives() }
    single { get<AppDatabase>().appSettings() }

    single { ArticlePlayback(get(), get()) }
    single {
        SiteDirectory(
            httpClient = get<PublicTransport>().client,
            cache = get(),
            networkMonitor = get(),
        )
    } onClose { it?.close() }

    single {
        DownloadCoordinator(
            downloadDao = get(),
            offlineArchiveDao = get(),
            engine = get(),
            fileSystem = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            clock = get(),
        )
    } onClose { it?.close() }

    single<PreferencesRepository> { DefaultPreferencesRepository(get()) }
    single<NetworkDiagnosticsRepository> { DefaultNetworkDiagnosticsRepository(get(), get()) }
    single { DefaultContentRepository(get(), get(), get()) } onClose { it?.close() }
    single<ContentRepository> { get<DefaultContentRepository>() }
    single<LibraryRepository> { DefaultLibraryRepository(get(), get(), get()) }
    single<DownloadRepository> { DefaultDownloadRepository(get()) }

    includes(
        feedModule,
        searchModule,
        detailModule,
        downloadModule,
        profileModule,
        settingsModule,
    )
}
