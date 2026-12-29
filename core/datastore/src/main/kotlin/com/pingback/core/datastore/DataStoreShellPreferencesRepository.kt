package com.pingback.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.PatternIntensity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.shellPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pingback_shell")

@Singleton
class DataStoreShellPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppShellPreferencesRepository {

    private val safeData: Flow<Preferences> = context.shellPrefsDataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val onboardingCompleted: Flow<Boolean> =
        safeData.map { it[KEY_ONBOARDING_COMPLETED] ?: false }

    override val disclosureAccepted: Flow<Boolean> =
        safeData.map { it[KEY_DISCLOSURE_ACCEPTED] ?: false }

    override val cachedProVerified: Flow<Boolean> =
        safeData.map { it[KEY_CACHED_PRO_VERIFIED] ?: false }

    override val lastOverlayDismissBatchAtMs: Flow<Long> =
        safeData.map { it[KEY_OVERLAY_DISMISSED_AT] ?: 0L }

    override val backgroundPatternStyle: Flow<BackgroundPatternStyle> =
        safeData.map { BackgroundPatternStyle.fromId(it[KEY_BACKGROUND_PATTERN]) }

    override val patternIntensity: Flow<PatternIntensity> =
        safeData.map { PatternIntensity.fromId(it[KEY_PATTERN_INTENSITY]) }

    override val alarmStyleEnabled: Flow<Boolean> =
        safeData.map { it[KEY_ALARM_STYLE_ENABLED] ?: false }

    override val alarmStylePackages: Flow<Set<String>> =
        safeData.map { it[KEY_ALARM_STYLE_PACKAGES] ?: emptySet() }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        context.shellPrefsDataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setDisclosureAccepted(accepted: Boolean) {
        context.shellPrefsDataStore.edit { it[KEY_DISCLOSURE_ACCEPTED] = accepted }
    }

    override suspend fun setCachedProVerified(verified: Boolean) {
        context.shellPrefsDataStore.edit { it[KEY_CACHED_PRO_VERIFIED] = verified }
    }

    override suspend fun setLastOverlayDismissBatchAtMs(timestampMs: Long) {
        context.shellPrefsDataStore.edit { it[KEY_OVERLAY_DISMISSED_AT] = timestampMs }
    }

    override suspend fun setBackgroundPatternStyle(style: BackgroundPatternStyle) {
        context.shellPrefsDataStore.edit { it[KEY_BACKGROUND_PATTERN] = style.id }
    }

    override suspend fun setPatternIntensity(intensity: PatternIntensity) {
        context.shellPrefsDataStore.edit { it[KEY_PATTERN_INTENSITY] = intensity.id }
    }

    override suspend fun setAlarmStyleEnabled(enabled: Boolean) {
        context.shellPrefsDataStore.edit { it[KEY_ALARM_STYLE_ENABLED] = enabled }
    }

    override suspend fun setAppAlarmStyle(packageName: String, enabled: Boolean) {
        context.shellPrefsDataStore.edit { prefs ->
            val current = prefs[KEY_ALARM_STYLE_PACKAGES] ?: emptySet()
            prefs[KEY_ALARM_STYLE_PACKAGES] = if (enabled) current + packageName else current - packageName
        }
    }

    override suspend fun clearAllShellPrefs() {
        context.shellPrefsDataStore.edit { prefs ->
            val pro = prefs[KEY_CACHED_PRO_VERIFIED] ?: false
            prefs.clear()
            prefs[KEY_CACHED_PRO_VERIFIED] = pro
        }
    }

    private companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_DISCLOSURE_ACCEPTED = booleanPreferencesKey("disclosure_accepted")
        val KEY_CACHED_PRO_VERIFIED = booleanPreferencesKey("cached_pro_verified")
        val KEY_OVERLAY_DISMISSED_AT = longPreferencesKey("overlay_dismissed_at_ms")
        val KEY_BACKGROUND_PATTERN = stringPreferencesKey("background_pattern_style")
        val KEY_PATTERN_INTENSITY = stringPreferencesKey("pattern_intensity")
        val KEY_ALARM_STYLE_ENABLED = booleanPreferencesKey("alarm_style_enabled")
        val KEY_ALARM_STYLE_PACKAGES = stringSetPreferencesKey("alarm_style_packages")
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreModule {
    @Binds
    @Singleton
    abstract fun bindShellPreferences(
        impl: DataStoreShellPreferencesRepository,
    ): AppShellPreferencesRepository
}
