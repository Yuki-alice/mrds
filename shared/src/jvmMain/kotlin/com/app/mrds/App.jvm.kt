package com.app.mrds

import androidx.compose.runtime.Composable
import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.media.installDesktopMpvLogHandler
import com.app.mrds.di.DATABASE_NAME
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.defaultDesktopDataDir
import com.app.mrds.di.jvmPlatformModule

private val desktopDataDir = defaultDesktopDataDir()

private val desktopDatabaseBuilder = DatabaseBuilder {
    Room.databaseBuilder<MrdsDatabase>(name = desktopDataDir.resolve(DATABASE_NAME).toString())
}

private val desktopPlatformModule = jvmPlatformModule(desktopDataDir)

@Composable
fun App() {
    installDesktopMpvLogHandler()
    MrdsApp(desktopDatabaseBuilder, desktopPlatformModule)
}
