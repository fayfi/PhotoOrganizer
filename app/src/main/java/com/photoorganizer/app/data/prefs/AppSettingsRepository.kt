package com.photoorganizer.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.photoorganizer.app.domain.classifier.CategoryPresetPack
import com.photoorganizer.app.domain.cloud.CloudConfig
import com.photoorganizer.app.domain.cloud.CloudProviderPreset
import com.photoorganizer.app.domain.cloud.CloudStrategyMode
import com.photoorganizer.app.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "photo_organizer_settings")

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.WARM_EDITORIAL,
    val activePresetPackId: String = CategoryPresetPack.FULL_DEFAULT.id,
    val scanDcim: Boolean = true,
    val scanPictures: Boolean = true,
    val scanMiShare: Boolean = true,
    val customScanDirs: Set<String> = emptySet(),
    val skipHiddenAndCache: Boolean = true,
    val privacyShieldEnabled: Boolean = true,
    val autoBackgroundScanEnabled: Boolean = true,
    val hasCompletedInitialScan: Boolean = false,
    val dismissedAutoBatchId: String? = null,
    val cloudConfig: CloudConfig = CloudConfig()
) {
    fun activeScanRoots(): List<String> {
        val roots = mutableListOf<String>()
        if (scanDcim) roots.add("DCIM")
        if (scanPictures) roots.add("Pictures")
        if (scanMiShare) roots.add("Download/MiShare")
        roots.addAll(customScanDirs.map { it.trim().trim('/') }.filter { it.isNotEmpty() })
        return roots.distinct()
    }
}

class AppSettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PRESET_PACK_ID = stringPreferencesKey("preset_pack_id")

        val SCAN_DCIM = booleanPreferencesKey("scan_dcim")
        val SCAN_PICTURES = booleanPreferencesKey("scan_pictures")
        val SCAN_MISHARE = booleanPreferencesKey("scan_mishare")
        val CUSTOM_SCAN_DIRS = stringSetPreferencesKey("custom_scan_dirs")
        val SKIP_HIDDEN_CACHE = booleanPreferencesKey("skip_hidden_cache")
        val PRIVACY_SHIELD = booleanPreferencesKey("privacy_shield")
        val AUTO_BG_SCAN = booleanPreferencesKey("auto_bg_scan")
        val HAS_COMPLETED_INITIAL_SCAN = booleanPreferencesKey("has_completed_initial_scan")
        val DISMISSED_AUTO_BATCH_ID = stringPreferencesKey("dismissed_auto_batch_id")

        val CLOUD_ENABLED = booleanPreferencesKey("cloud_enabled")
        val CLOUD_STRATEGY_MODE = stringPreferencesKey("cloud_strategy_mode")
        val CLOUD_PRESET = stringPreferencesKey("cloud_preset")
        val CLOUD_BASE_URL = stringPreferencesKey("cloud_base_url")
        val CLOUD_API_KEY = stringPreferencesKey("cloud_api_key")
        val CLOUD_MODEL = stringPreferencesKey("cloud_model")
        val CLOUD_THRESHOLD = floatPreferencesKey("cloud_threshold")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val presetId = prefs[Keys.CLOUD_PRESET] ?: CloudProviderPreset.DASHSCOPE.id
        val preset = CloudProviderPreset.fromId(presetId)
        val storedEnabled = prefs[Keys.CLOUD_ENABLED] ?: false
        val strategyMode = prefs[Keys.CLOUD_STRATEGY_MODE]?.let { CloudStrategyMode.fromId(it) }
            ?: if (storedEnabled) CloudStrategyMode.CONTACT_SHEET_FALLBACK else CloudStrategyMode.OFFLINE_ONLY

        AppSettings(
            themeMode = AppThemeMode.fromId(prefs[Keys.THEME_MODE]),
            activePresetPackId = prefs[Keys.PRESET_PACK_ID] ?: CategoryPresetPack.FULL_DEFAULT.id,
            scanDcim = prefs[Keys.SCAN_DCIM] ?: true,
            scanPictures = prefs[Keys.SCAN_PICTURES] ?: true,
            scanMiShare = prefs[Keys.SCAN_MISHARE] ?: true,
            customScanDirs = prefs[Keys.CUSTOM_SCAN_DIRS] ?: emptySet(),
            skipHiddenAndCache = prefs[Keys.SKIP_HIDDEN_CACHE] ?: true,
            privacyShieldEnabled = prefs[Keys.PRIVACY_SHIELD] ?: true,
            autoBackgroundScanEnabled = prefs[Keys.AUTO_BG_SCAN] ?: true,
            hasCompletedInitialScan = prefs[Keys.HAS_COMPLETED_INITIAL_SCAN] ?: false,
            dismissedAutoBatchId = prefs[Keys.DISMISSED_AUTO_BATCH_ID]?.takeIf { it.isNotBlank() },
            cloudConfig = CloudConfig(
                enabled = strategyMode != CloudStrategyMode.OFFLINE_ONLY,
                strategyMode = strategyMode,
                presetId = presetId,
                baseUrl = prefs[Keys.CLOUD_BASE_URL] ?: preset.defaultBaseUrl,
                apiKey = prefs[Keys.CLOUD_API_KEY] ?: "",
                model = prefs[Keys.CLOUD_MODEL] ?: preset.defaultModel,
                confidenceThreshold = prefs[Keys.CLOUD_THRESHOLD] ?: 0.55f
            )
        )
    }

    suspend fun getSettingsOnce(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setActivePresetPack(packId: String) {
        context.settingsDataStore.edit { it[Keys.PRESET_PACK_ID] = packId }
    }

    suspend fun setScanRoot(root: String, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            when (root) {
                "DCIM" -> prefs[Keys.SCAN_DCIM] = enabled
                "Pictures" -> prefs[Keys.SCAN_PICTURES] = enabled
                "Download/MiShare" -> prefs[Keys.SCAN_MISHARE] = enabled
            }
        }
    }

    suspend fun addCustomScanDir(dir: String) {
        val cleaned = dir.trim().trim('/')
        if (cleaned.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SCAN_DIRS] ?: emptySet()
            prefs[Keys.CUSTOM_SCAN_DIRS] = current + cleaned
        }
    }

    suspend fun removeCustomScanDir(dir: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_SCAN_DIRS] ?: emptySet()
            prefs[Keys.CUSTOM_SCAN_DIRS] = current - dir
        }
    }

    suspend fun setSkipHiddenAndCache(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SKIP_HIDDEN_CACHE] = enabled }
    }

    suspend fun setPrivacyShieldEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PRIVACY_SHIELD] = enabled }
    }

    suspend fun setAutoBackgroundScanEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_BG_SCAN] = enabled }
    }

    suspend fun setHasCompletedInitialScan(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAS_COMPLETED_INITIAL_SCAN] = completed }
    }

    suspend fun setDismissedAutoBatchId(batchId: String?) {
        context.settingsDataStore.edit { prefs ->
            if (batchId.isNullOrBlank()) {
                prefs.remove(Keys.DISMISSED_AUTO_BATCH_ID)
            } else {
                prefs[Keys.DISMISSED_AUTO_BATCH_ID] = batchId
            }
        }
    }

    suspend fun updateCloudConfig(config: CloudConfig) {
        context.settingsDataStore.edit { prefs ->
            val effectiveEnabled = config.strategyMode != CloudStrategyMode.OFFLINE_ONLY
            prefs[Keys.CLOUD_ENABLED] = effectiveEnabled
            prefs[Keys.CLOUD_STRATEGY_MODE] = config.strategyMode.id
            prefs[Keys.CLOUD_PRESET] = config.presetId
            prefs[Keys.CLOUD_BASE_URL] = config.baseUrl
            prefs[Keys.CLOUD_API_KEY] = config.apiKey
            prefs[Keys.CLOUD_MODEL] = config.model
            prefs[Keys.CLOUD_THRESHOLD] = config.confidenceThreshold
        }
    }
}
