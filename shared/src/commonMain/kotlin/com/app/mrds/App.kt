package com.app.mrds

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.app.mrds.core.media.MediaRuntimePrewarmer
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.appModule
import com.app.mrds.navigation.AppNavigation
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

@Composable
internal fun AppRoot(
    databaseBuilder: DatabaseBuilder,
    platformModule: Module,
) {
    val context = LocalPlatformContext.current
    KoinApplication(
        configuration = koinConfiguration {
            modules(appModule(databaseBuilder, context, platformModule))
        },
    ) {
        // Warm native video libraries on Dispatchers.IO in the background; Main stays free.
        LaunchedEffect(Unit) { MediaRuntimePrewarmer.warmUp() }
        val preferencesRepository: PreferencesRepository = koinInject()
        val preferences by preferencesRepository.getPreferencesStream()
            .collectAsStateWithLifecycle(initialValue = AppPreferences())

        AppTheme(
            themeMode = preferences.themeMode,
            accent = preferences.accent,
            amoledBlack = preferences.amoledBlack,
            dynamicColor = preferences.dynamicColor,
            warmPaperSurface = preferences.warmPaperSurface,
        ) {
            AppNavigation(
                floatingNavBar = preferences.floatingNavBar,
                feedCardMode = preferences.feedCardMode,
            )
        }
    }
}
