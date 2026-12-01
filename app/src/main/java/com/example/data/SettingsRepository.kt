package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.EnginePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexora_prefs")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val PREFER_HW_ACCEL = booleanPreferencesKey("prefer_hw_accel")
    val LOW_RAM_TILED = booleanPreferencesKey("low_ram_tiled")
    val USE_COMPANION = booleanPreferencesKey("use_companion")
    val COMPANION_URL = stringPreferencesKey("companion_url")
  }

  val preferencesFlow: Flow<EnginePreferences> =
    context.nexoraDataStore.data.map { prefs ->
      EnginePreferences(
        preferHardwareAcceleration = prefs[Keys.PREFER_HW_ACCEL] ?: true,
        lowRamTiledMode = prefs[Keys.LOW_RAM_TILED] ?: true,
        useCompanionServer = prefs[Keys.USE_COMPANION] ?: false,
        companionServerUrl = prefs[Keys.COMPANION_URL] ?: "http://192.168.1.100:8000",
      )
    }

  suspend fun setPreferHardwareAcceleration(enabled: Boolean) {
    context.nexoraDataStore.edit { it[Keys.PREFER_HW_ACCEL] = enabled }
  }

  suspend fun setLowRamTiledMode(enabled: Boolean) {
    context.nexoraDataStore.edit { it[Keys.LOW_RAM_TILED] = enabled }
  }

  suspend fun setUseCompanionServer(enabled: Boolean) {
    context.nexoraDataStore.edit { it[Keys.USE_COMPANION] = enabled }
  }

  suspend fun setCompanionServerUrl(url: String) {
    context.nexoraDataStore.edit { it[Keys.COMPANION_URL] = url }
  }
}
