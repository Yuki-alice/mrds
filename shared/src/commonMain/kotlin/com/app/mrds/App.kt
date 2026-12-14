package com.app.mrds

import androidx.compose.runtime.Composable
import coil3.compose.LocalPlatformContext
import com.app.mrds.core.ui.theme.MrdsTheme
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.appModule
import com.app.mrds.navigation.AppNavigation
import org.koin.compose.KoinApplication
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

@Composable
internal fun MrdsApp(
    databaseBuilder: DatabaseBuilder,
    platformModule: Module,
) {
    val context = LocalPlatformContext.current
    KoinApplication(
        configuration = koinConfiguration {
            modules(appModule(databaseBuilder, context, platformModule))
        },
    ) {
        MrdsTheme {
            AppNavigation()
        }
    }
}
