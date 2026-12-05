package com.hencalo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
    private val keyFamilyId = stringPreferencesKey("family_id")
    private val keyAutoSelectFamily = booleanPreferencesKey("auto_select_family_on_meal")

    val settingsFlow: Flow<AiSettings> = context.settingsDataStore.data.map { prefs ->
        val builtInKey = BuildConfig.DEFAULT_GEMINI_API_KEY.trim()
        val storedKey = prefs[keyGeminiApi]?.trim().orEmpty()
        val effectiveKey = builtInKey.ifEmpty { storedKey }
        val storedModel = prefs[keyGeminiModel]?.trim().orEmpty()
        val model = if (storedModel in AVAILABLE_MODELS) storedModel else DEFAULT_GEMINI_MODEL
        AiSettings(
            geminiApiKey = effectiveKey,
            geminiModel = model,
        )
    }

    val familyIdFlow: Flow<String?> = context.settingsDataStore.data.map { prefs ->
        prefs[keyFamilyId]?.trim()?.ifBlank { null }
    }

    val autoSelectFamilyOnMealFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[keyAutoSelectFamily] ?: true
    }

    suspend fun getSettingsOnce(): AiSettings = settingsFlow.first()

    suspend fun getFamilyIdOnce(): String? = familyIdFlow.first()

    suspend fun getAutoSelectFamilyOnMealOnce(): Boolean = autoSelectFamilyOnMealFlow.first()

    suspend fun saveGeminiSettings(apiKey: String, model: String) {
        context.settingsDataStore.edit { prefs ->
            if (apiKey.isNotBlank()) {
                prefs[keyGeminiApi] = apiKey.trim()
            } else {
                prefs.remove(keyGeminiApi)
            }
            prefs[keyGeminiModel] = model.trim().takeIf { it in AVAILABLE_MODELS } ?: DEFAULT_GEMINI_MODEL
        }
    }

    suspend fun saveFamilyId(familyId: String?) {
        context.settingsDataStore.edit { prefs ->
            val clean = familyId?.trim()?.uppercase().orEmpty()
            if (clean.isNotEmpty()) {
                prefs[keyFamilyId] = clean
            } else {
                prefs.remove(keyFamilyId)
            }
        }
    }

    suspend fun saveAutoSelectFamilyOnMeal(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[keyAutoSelectFamily] = enabled
        }
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-3.5-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-flash-latest",
        )
    }
}
