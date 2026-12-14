package com.app.mrds.di

import androidx.room3.RoomDatabase
import coil3.PlatformContext
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.ArticlePlayback
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.data.content.DefaultContentRepository
import com.app.mrds.data.download.DefaultDownloadRepository
import com.app.mrds.data.download.DownloadCoordinator
import com.app.mrds.data.library.DefaultLibraryRepository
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
    fun create(): RoomDatabase.Builder<MrdsDatabase>
}

internal fun appModule(
    databaseBuilder: DatabaseBuilder,
    context: PlatformContext,
    platformModule: Module,
): Module = module {
    includes(platformModule)

    single<PlatformContext> { context }
    single<Clock> { Clock.System }
    single { ArticleImageLoader(get()) } onClose { it?.close() }
    single { databaseBuilder }
    single { createMrdsDatabase(get<DatabaseBuilder>().create()) } onClose { it?.close() }

    single { get<MrdsDatabase>().postIndex() }
    single { get<MrdsDatabase>().playback() }
    single { get<MrdsDatabase>().library() }
    single { get<MrdsDatabase>().downloads() }
    single { get<MrdsDatabase>().offlineArchives() }

    single { ArticlePlayback(get(), get()) }
    single {
        SiteDirectory(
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

    single<ContentRepository> { DefaultContentRepository(get(), get(), get()) }
    single<LibraryRepository> { DefaultLibraryRepository(get(), get(), get()) }
    single<DownloadRepository> { DefaultDownloadRepository(get()) }
}
