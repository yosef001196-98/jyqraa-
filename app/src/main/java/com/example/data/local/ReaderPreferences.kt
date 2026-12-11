package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ReaderThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "jy_story_prefs")

data class ReaderSettings(
    val fontSizeSp: Int = 26,
    val themeMode: ReaderThemeMode = ReaderThemeMode.SYSTEM,
    val useSerifFont: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val shadowingPauseMs: Long = 0L,
    val lastStoryId: String? = null,
    val lastChapterId: String? = null,
    val totalListeningMinutes: Int = 0,
)

class ReaderPreferences(private val context: Context) {

    private object Keys {
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_SERIF = booleanPreferencesKey("use_serif")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SHADOWING_PAUSE_MS = longPreferencesKey("shadowing_pause_ms")
        val LAST_STORY_ID = stringPreferencesKey("last_story_id")
        val LAST_CHAPTER_ID = stringPreferencesKey("last_chapter_id")
        val TOTAL_MINUTES = intPreferencesKey("total_listening_minutes")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ReaderThemeMode.SYSTEM.name
        val mode = runCatching { ReaderThemeMode.valueOf(themeName) }.getOrDefault(ReaderThemeMode.SYSTEM)
        ReaderSettings(
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 26).coerceIn(16, 36),
            themeMode = mode,
            useSerifFont = prefs[Keys.USE_SERIF] ?: true,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            shadowingPauseMs = prefs[Keys.SHADOWING_PAUSE_MS] ?: 0L,
            lastStoryId = prefs[Keys.LAST_STORY_ID],
            lastChapterId = prefs[Keys.LAST_CHAPTER_ID],
            totalListeningMinutes = prefs[Keys.TOTAL_MINUTES] ?: 0,
        )
    }

    suspend fun setFontSize(sizeSp: Int) {
        context.dataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(16, 36) }
    }

    suspend fun setThemeMode(mode: ReaderThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseSerif(useSerif: Boolean) {
        context.dataStore.edit { it[Keys.USE_SERIF] = useSerif }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setShadowingPauseMs(pauseMs: Long) {
        context.dataStore.edit { it[Keys.SHADOWING_PAUSE_MS] = pauseMs }
    }

    suspend fun setLastOpened(storyId: String?, chapterId: String?) {
        context.dataStore.edit { prefs ->
            if (storyId != null) prefs[Keys.LAST_STORY_ID] = storyId else prefs.remove(Keys.LAST_STORY_ID)
            if (chapterId != null) prefs[Keys.LAST_CHAPTER_ID] = chapterId else prefs.remove(Keys.LAST_CHAPTER_ID)
        }
    }

    suspend fun incrementListeningMinutes(minutes: Int = 1) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_MINUTES] = (prefs[Keys.TOTAL_MINUTES] ?: 0) + minutes
        }
    }
}
