package com.moj.remotecontrol.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.moj.remotecontrol.core.model.TrackpadSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.trackpadDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trackpad_settings"
)

/**
 * Persists and streams user trackpad preferences and last connected device address.
 */
interface SettingsRepository {
    val settings: Flow<TrackpadSettings>
    val lastConnectedAddress: Flow<String?>

    suspend fun updateSettings(transform: (TrackpadSettings) -> TrackpadSettings)
    suspend fun setLastConnectedAddress(address: String?)
    suspend fun resetToDefaults()
}

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) : SettingsRepository {

    private object Keys {
        val POINTER_SENSITIVITY = floatPreferencesKey("pointer_sensitivity")
        val SCROLL_SENSITIVITY = floatPreferencesKey("scroll_sensitivity")
        val CURSOR_SMOOTHING = floatPreferencesKey("cursor_smoothing")
        val POINTER_ACCELERATION = booleanPreferencesKey("pointer_acceleration")
        val NATURAL_SCROLLING = booleanPreferencesKey("natural_scrolling")
        val TAP_TO_CLICK = booleanPreferencesKey("tap_to_click")
        val TAP_AND_DRAG = booleanPreferencesKey("tap_and_drag")
        val TWO_FINGER_RIGHT_CLICK = booleanPreferencesKey("two_finger_right_click")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val LAST_CONNECTED_ADDRESS = androidx.datastore.preferences.core.stringPreferencesKey("last_connected_address")
    }

    override val settings: Flow<TrackpadSettings> = context.trackpadDataStore.data.map { prefs ->
        prefs.toTrackpadSettings()
    }

    override val lastConnectedAddress: Flow<String?> = context.trackpadDataStore.data.map { prefs ->
        prefs[Keys.LAST_CONNECTED_ADDRESS]
    }

    override suspend fun updateSettings(transform: (TrackpadSettings) -> TrackpadSettings) {
        context.trackpadDataStore.edit { prefs ->
            val updated = transform(prefs.toTrackpadSettings())
            prefs[Keys.POINTER_SENSITIVITY] = updated.pointerSensitivity.coerceIn(
                TrackpadSettings.MIN_POINTER_SENSITIVITY,
                TrackpadSettings.MAX_POINTER_SENSITIVITY
            )
            prefs[Keys.SCROLL_SENSITIVITY] = updated.scrollSensitivity.coerceIn(
                TrackpadSettings.MIN_SCROLL_SENSITIVITY,
                TrackpadSettings.MAX_SCROLL_SENSITIVITY
            )
            prefs[Keys.CURSOR_SMOOTHING] = updated.cursorSmoothing.coerceIn(
                TrackpadSettings.MIN_CURSOR_SMOOTHING,
                TrackpadSettings.MAX_CURSOR_SMOOTHING
            )
            prefs[Keys.POINTER_ACCELERATION] = updated.pointerAcceleration
            prefs[Keys.NATURAL_SCROLLING] = updated.naturalScrolling
            prefs[Keys.TAP_TO_CLICK] = updated.tapToClick
            prefs[Keys.TAP_AND_DRAG] = updated.tapAndDrag
            prefs[Keys.TWO_FINGER_RIGHT_CLICK] = updated.twoFingerRightClick
            prefs[Keys.HAPTIC_FEEDBACK] = updated.hapticFeedback
        }
    }

    private fun Preferences.toTrackpadSettings(): TrackpadSettings = TrackpadSettings(
        pointerSensitivity = (this[Keys.POINTER_SENSITIVITY]
            ?: TrackpadSettings.DEFAULT_POINTER_SENSITIVITY)
            .coerceIn(
                TrackpadSettings.MIN_POINTER_SENSITIVITY,
                TrackpadSettings.MAX_POINTER_SENSITIVITY
            ),
        scrollSensitivity = (this[Keys.SCROLL_SENSITIVITY]
            ?: TrackpadSettings.DEFAULT_SCROLL_SENSITIVITY)
            .coerceIn(
                TrackpadSettings.MIN_SCROLL_SENSITIVITY,
                TrackpadSettings.MAX_SCROLL_SENSITIVITY
            ),
        cursorSmoothing = (this[Keys.CURSOR_SMOOTHING]
            ?: TrackpadSettings.DEFAULT_CURSOR_SMOOTHING)
            .coerceIn(
                TrackpadSettings.MIN_CURSOR_SMOOTHING,
                TrackpadSettings.MAX_CURSOR_SMOOTHING
            ),
        pointerAcceleration = this[Keys.POINTER_ACCELERATION] ?: true,
        naturalScrolling = this[Keys.NATURAL_SCROLLING] ?: false,
        tapToClick = this[Keys.TAP_TO_CLICK] ?: true,
        tapAndDrag = this[Keys.TAP_AND_DRAG] ?: true,
        twoFingerRightClick = this[Keys.TWO_FINGER_RIGHT_CLICK] ?: true,
        hapticFeedback = this[Keys.HAPTIC_FEEDBACK] ?: true
    )

    override suspend fun setLastConnectedAddress(address: String?) {
        context.trackpadDataStore.edit { prefs ->
            if (address == null) {
                prefs.remove(Keys.LAST_CONNECTED_ADDRESS)
            } else {
                prefs[Keys.LAST_CONNECTED_ADDRESS] = address
            }
        }
    }

    override suspend fun resetToDefaults() {
        val defaults = TrackpadSettings()
        updateSettings { defaults }
    }
}
