package com.sheshield.sos.di

import android.content.Context
import com.sheshield.sos.data.local.AppDatabase
import com.sheshield.sos.data.remote.NetworkModule
import com.sheshield.sos.data.repository.ContactRepository
import com.sheshield.sos.data.repository.HistoryRepository
import com.sheshield.sos.data.repository.RemoteRepository
import com.sheshield.sos.data.repository.RoomContactRepository
import com.sheshield.sos.data.settings.SettingsRepository
import com.sheshield.sos.location.LocationTracker
import com.sheshield.sos.sos.AudioRecorder
import com.sheshield.sos.sos.EmergencyCaller
import com.sheshield.sos.sos.EvidenceCamera
import com.sheshield.sos.sos.SimSelector
import com.sheshield.sos.sos.SirenPlayer
import com.sheshield.sos.sos.SmsSender
import com.sheshield.sos.sos.SosEngine

/**
 * Manual dependency injection (a tiny service locator). Everything is created
 * lazily, once, with the APPLICATION context - never an Activity - so nothing
 * here can leak a screen (verify with LeakCanary in debug builds).
 */
class AppContainer(context: Context) {
    val app: Context = context.applicationContext

    private val database by lazy { AppDatabase.get(app) }

    val settings by lazy { SettingsRepository(app) }
    val contacts: ContactRepository by lazy { RoomContactRepository(database.contactDao()) }
    val history by lazy { HistoryRepository(database.sosEventDao()) }
    val remote by lazy { RemoteRepository(NetworkModule.alertApi, NetworkModule.geocodeApi) }
    val location by lazy { LocationTracker(app) }
    val sims by lazy { SimSelector(app) }
    val sms by lazy { SmsSender(app, sims) }
    val caller by lazy { EmergencyCaller(app, sims) }
    val audioRecorder by lazy { AudioRecorder(app) }
    val siren by lazy { SirenPlayer(app) }
    val phoneBook by lazy { com.sheshield.sos.data.PhoneBookReader(app) }
    val evidenceCamera by lazy { EvidenceCamera(app) }

    val callChain by lazy { com.sheshield.sos.sos.CallChain(app, caller) }
    val sosEngine by lazy { SosEngine(app, contacts, history, settings, location, sms, caller) }
}
