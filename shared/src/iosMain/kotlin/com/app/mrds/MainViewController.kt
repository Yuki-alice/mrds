package com.app.mrds

import androidx.compose.ui.window.ComposeUIViewController
import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.di.DATABASE_NAME
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.iosPlatformModule
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
private val iosSupportPath: String by lazy {
    val directory = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    requireNotNull(directory?.path) { "Application Support is unavailable" }
}

private val iosDatabaseBuilder = DatabaseBuilder {
    Room.databaseBuilder<MrdsDatabase>(name = "$iosSupportPath/$DATABASE_NAME")
}

private val iosPlatform = iosPlatformModule(iosSupportPath)

fun MainViewController() = ComposeUIViewController { MrdsApp(iosDatabaseBuilder, iosPlatform) }
