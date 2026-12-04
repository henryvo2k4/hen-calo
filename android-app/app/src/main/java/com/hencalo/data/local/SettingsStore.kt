package com.hencalo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hencalo.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hen_calo_settings")

data class AiSettings(
    val geminiApiKey: String,
    val geminiModel: String,
)

class SettingsStore(private val context: Context) {
    private val keyGeminiApi = stringPreferencesKey("gemini_api_key")
    private val keyGeminiModel = stringPreferencesKey("gemini_model")

    val settingsFlow: Flow<AiSettings> = context.settingsDataStore.data.map { prefs ->
        val storedKey = prefs[keyGeminiApi]?.trim().orEmpty()
        val effectiveKey = storedKey.ifEmpty { BuildConfig.DEFAULT_GEMINI_API_KEY }
        val model = prefs[keyGeminiModel]?.trim().orEmpty().ifEmpty { DEFAULT_GEMINI_MODEL }
        AiSettings(
            geminiApiKey = effectiveKey,
            geminiModel = model,
        )
    }

    suspend fun getSettingsOnce(): AiSettings = settingsFlow.first()

    suspend fun saveGeminiSettings(apiKey: String, model: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyGeminiApi] = apiKey.trim()
            prefs[keyGeminiModel] = model.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
        }
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
        )
    }
}
