package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ReadingHistoryEntry
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfilePayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wandroid_prefs")

class SessionPreferences(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private object Keys {
        val COOKIES = stringPreferencesKey("wan_cookies")
        val USER_PROFILE = stringPreferencesKey("user_profile")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
        val READING_HISTORY = stringPreferencesKey("reading_history")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            ThemeMode.LIGHT.name -> ThemeMode.LIGHT
            ThemeMode.DARK.name -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val userProfile: Flow<UserProfilePayload?> = context.dataStore.data.map { prefs ->
        prefs[Keys.USER_PROFILE]?.let { raw ->
            runCatching { json.decodeFromString<UserProfilePayload>(raw) }.getOrNull()
        }
    }

    val searchHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.SEARCH_HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    val readingHistory: Flow<List<ReadingHistoryEntry>> = context.dataStore.data.map { prefs ->
        prefs[Keys.READING_HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<ReadingHistoryEntry>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    suspend fun getCookiesJson(): Map<String, List<String>> {
        val raw = context.dataStore.data.first()[Keys.COOKIES] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, List<String>>>(raw) }
            .getOrDefault(emptyMap())
    }

    suspend fun saveCookiesMap(cookies: Map<String, List<String>>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COOKIES] = json.encodeToString(cookies)
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.COOKIES)
            prefs.remove(Keys.USER_PROFILE)
        }
    }

    suspend fun saveUserProfile(profile: UserProfilePayload?) {
        context.dataStore.edit { prefs ->
            if (profile == null) {
                prefs.remove(Keys.USER_PROFILE)
            } else {
                prefs[Keys.USER_PROFILE] = json.encodeToString(profile)
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) })
                .take(12)
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SEARCH_HISTORY)
        }
    }

    suspend fun recordReadingHistory(entry: ReadingHistoryEntry) {
        if (entry.link.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.READING_HISTORY]?.let {
                runCatching { json.decodeFromString<List<ReadingHistoryEntry>>(it) }
                    .getOrDefault(emptyList())
            } ?: emptyList()
            val updated = (listOf(entry) + current.filterNot { it.link == entry.link }).take(50)
            prefs[Keys.READING_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun clearReadingHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.READING_HISTORY)
        }
    }
}
