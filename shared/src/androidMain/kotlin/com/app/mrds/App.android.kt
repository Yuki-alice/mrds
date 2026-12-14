package com.app.mrds

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.di.DATABASE_NAME
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.androidPlatformModule

@Composable
fun App() {
    val context = LocalContext.current.applicationContext
    val databaseBuilder = remember(context) {
        DatabaseBuilder {
            Room.databaseBuilder<MrdsDatabase>(context, DATABASE_NAME)
        }
    }
    val platformModule = remember(context) { androidPlatformModule(context) }
    MrdsApp(databaseBuilder, platformModule)
}
