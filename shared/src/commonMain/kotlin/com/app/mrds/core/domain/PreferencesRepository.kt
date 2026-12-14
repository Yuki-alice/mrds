package com.app.mrds.core.domain

import com.app.mrds.core.model.AppPreferences
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    fun getPreferencesStream(): Flow<AppPreferences>

    suspend fun getPreferences(): AppPreferences

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences)

    suspend fun addRecentSearch(query: String)

    suspend fun removeRecentSearch(query: String)

    suspend fun clearRecentSearches()
}
