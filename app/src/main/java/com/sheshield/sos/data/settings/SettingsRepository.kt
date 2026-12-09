package com.sheshield.sos.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sheshield.sos.core.CallTarget
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.SosMessageBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class UserSettings(
    val userName: String = "",
    val messageTemplate: String = SosMessageBuilder.DEFAULT_TEMPLATE,
    val countdownSeconds: Int = 3,
    val autoCall112: Boolean = true,
    val emergencyNumber: String = "112",
    /** Who the automatic SOS call goes to. */
    val callTarget: CallTarget = CallTarget.ALL_CONTACTS,
    val sirenEnabled: Boolean = true,
    val sirenSeconds: Int = 60,
    val captureEvidence: Boolean = true,
    /** 0 = auto, 1 = SIM 1, 2 = SIM 2 */
    val simChoice: Int = 0,
    val videoSeconds: Int = 15,
    val recordAudio: Boolean = true,
    val audioSeconds: Int = 30,
    val locationUpdateMinutes: Int = 2,
    val shakeEnabled: Boolean = true,
    val shakeSensitivity: Float = 2.7f,
    val powerButtonEnabled: Boolean = true,
    val volumeKeyEnabled: Boolean = true,
    /** On by default: shake / power SOS works with the app closed and the screen locked (starts once setup is done). */
    val guardianEnabled: Boolean = true,
    val serverUrl: String = "https://httpbin.org/post",
    val onboardingDone: Boolean = false,
)

data class JourneyState(val active: Boolean, val destination: String, val deadlineMillis: Long)

/** SYLLABUS: Coroutines + Flow over Jetpack DataStore (async, transactional key-value store). */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val TEMPLATE = stringPreferencesKey("template")
        val COUNTDOWN = intPreferencesKey("countdown")
        val AUTO_CALL = booleanPreferencesKey("auto_call")
        val EMERGENCY_NUMBER = stringPreferencesKey("emergency_number")
        val CALL_TARGET = stringPreferencesKey("call_target")
        val SIREN = booleanPreferencesKey("siren")
        val SIREN_SECONDS = intPreferencesKey("siren_seconds")
        val CAPTURE = booleanPreferencesKey("capture_evidence")
        val SIM = intPreferencesKey("sim_choice")
        val VIDEO_SECONDS = intPreferencesKey("video_seconds")
        val RECORD_AUDIO = booleanPreferencesKey("record_audio")
        val AUDIO_SECONDS = intPreferencesKey("audio_seconds")
        val UPDATE_MIN = intPreferencesKey("update_minutes")
        val SHAKE = booleanPreferencesKey("shake")
        val SHAKE_SENS = floatPreferencesKey("shake_sensitivity")
        val POWER = booleanPreferencesKey("power")
        val VOLUME = booleanPreferencesKey("volume")
        val GUARDIAN = booleanPreferencesKey("guardian")
        val SERVER = stringPreferencesKey("server_url")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LNG = doublePreferencesKey("last_lng")
        val LAST_ACC = floatPreferencesKey("last_acc")
        val LAST_TIME = longPreferencesKey("last_time")
        val JOURNEY_ACTIVE = booleanPreferencesKey("journey_active")
        val JOURNEY_DEST = stringPreferencesKey("journey_dest")
        val JOURNEY_DEADLINE = longPreferencesKey("journey_deadline")
    }

    private fun Preferences.toSettings(): UserSettings {
        val p = this
        val d = UserSettings()
        return UserSettings(
            userName = p[Keys.USER_NAME] ?: d.userName,
            messageTemplate = p[Keys.TEMPLATE] ?: d.messageTemplate,
            countdownSeconds = p[Keys.COUNTDOWN] ?: d.countdownSeconds,
            autoCall112 = p[Keys.AUTO_CALL] ?: d.autoCall112,
            emergencyNumber = p[Keys.EMERGENCY_NUMBER] ?: d.emergencyNumber,
            callTarget = p[Keys.CALL_TARGET]?.let { v -> CallTarget.entries.firstOrNull { it.name == v } } ?: d.callTarget,
            sirenEnabled = p[Keys.SIREN] ?: d.sirenEnabled,
            sirenSeconds = p[Keys.SIREN_SECONDS] ?: d.sirenSeconds,
            captureEvidence = p[Keys.CAPTURE] ?: d.captureEvidence,
            simChoice = p[Keys.SIM] ?: d.simChoice,
            videoSeconds = p[Keys.VIDEO_SECONDS] ?: d.videoSeconds,
            recordAudio = p[Keys.RECORD_AUDIO] ?: d.recordAudio,
            audioSeconds = p[Keys.AUDIO_SECONDS] ?: d.audioSeconds,
            locationUpdateMinutes = p[Keys.UPDATE_MIN] ?: d.locationUpdateMinutes,
            shakeEnabled = p[Keys.SHAKE] ?: d.shakeEnabled,
            shakeSensitivity = p[Keys.SHAKE_SENS] ?: d.shakeSensitivity,
            powerButtonEnabled = p[Keys.POWER] ?: d.powerButtonEnabled,
            volumeKeyEnabled = p[Keys.VOLUME] ?: d.volumeKeyEnabled,
            guardianEnabled = p[Keys.GUARDIAN] ?: d.guardianEnabled,
            serverUrl = p[Keys.SERVER] ?: d.serverUrl,
            onboardingDone = p[Keys.ONBOARDING] ?: d.onboardingDone,
        )
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { it.toSettings() }

    val lastLocation: Flow<GeoPoint?> = context.dataStore.data.map { p ->
        val lat = p[Keys.LAST_LAT]
        val lng = p[Keys.LAST_LNG]
        if (lat != null && lng != null) GeoPoint(lat, lng, p[Keys.LAST_ACC], p[Keys.LAST_TIME] ?: 0L) else null
    }

    val journey: Flow<JourneyState> = context.dataStore.data.map { p ->
        JourneyState(p[Keys.JOURNEY_ACTIVE] ?: false, p[Keys.JOURNEY_DEST] ?: "", p[Keys.JOURNEY_DEADLINE] ?: 0L)
    }

    suspend fun current(): UserSettings = settings.first()
    suspend fun currentLastLocation(): GeoPoint? = lastLocation.first()

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { p ->
            val s = transform(p.toSettings())
            p[Keys.USER_NAME] = s.userName
            p[Keys.TEMPLATE] = s.messageTemplate
            p[Keys.COUNTDOWN] = s.countdownSeconds.coerceIn(0, 30)
            p[Keys.AUTO_CALL] = s.autoCall112
            p[Keys.EMERGENCY_NUMBER] = s.emergencyNumber
            p[Keys.CALL_TARGET] = s.callTarget.name
            p[Keys.SIREN] = s.sirenEnabled
            p[Keys.SIREN_SECONDS] = s.sirenSeconds.coerceIn(10, 300)
            p[Keys.CAPTURE] = s.captureEvidence
            p[Keys.SIM] = s.simChoice.coerceIn(0, 2)
            p[Keys.VIDEO_SECONDS] = s.videoSeconds.coerceIn(0, 60)
            p[Keys.RECORD_AUDIO] = s.recordAudio
            p[Keys.AUDIO_SECONDS] = s.audioSeconds.coerceIn(10, 300)
            p[Keys.UPDATE_MIN] = s.locationUpdateMinutes.coerceIn(1, 30)
            p[Keys.SHAKE] = s.shakeEnabled
            p[Keys.SHAKE_SENS] = s.shakeSensitivity
            p[Keys.POWER] = s.powerButtonEnabled
            p[Keys.VOLUME] = s.volumeKeyEnabled
            p[Keys.GUARDIAN] = s.guardianEnabled
            p[Keys.SERVER] = s.serverUrl
            p[Keys.ONBOARDING] = s.onboardingDone
        }
    }

    suspend fun saveLastLocation(point: GeoPoint) {
        context.dataStore.edit { p ->
            p[Keys.LAST_LAT] = point.latitude
            p[Keys.LAST_LNG] = point.longitude
            point.accuracyMeters?.let { p[Keys.LAST_ACC] = it }
            p[Keys.LAST_TIME] = point.timeMillis
        }
    }

    suspend fun setJourney(state: JourneyState) {
        context.dataStore.edit { p ->
            p[Keys.JOURNEY_ACTIVE] = state.active
            p[Keys.JOURNEY_DEST] = state.destination
            p[Keys.JOURNEY_DEADLINE] = state.deadlineMillis
        }
    }
}
