<p align="center">
  <img src="docs/images/wipro-logo.png" alt="Wipro" width="150"/>
</p>

<h1 align="center">SheShield SOS – Women Safety &amp; Live Location Tracker</h1>

<hr/>

<p align="center"><b>One tap, shake or button press. Help is on the way.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.2.20"/> <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3"/> <img src="https://img.shields.io/badge/Architecture-MVVM_%2B_Repository-2E7D32?style=for-the-badge" alt="Architecture MVVM %2B Repository"/>
  <br/>
  <img src="https://img.shields.io/badge/Storage-Room_%2B_DataStore-00897B?style=for-the-badge&logo=sqlite&logoColor=white" alt="Storage Room %2B DataStore"/> <img src="https://img.shields.io/badge/Background-WorkManager_%2B_Foreground_Service-F57C00?style=for-the-badge" alt="Background WorkManager %2B Foreground Service"/> <img src="https://img.shields.io/badge/Networking-Retrofit_%2B_Gson-0F9D58?style=for-the-badge&logo=square&logoColor=white" alt="Networking Retrofit %2B Gson"/>
  <br/>
  <img src="https://img.shields.io/badge/Camera-CameraX-8E24AA?style=for-the-badge&logo=android&logoColor=white" alt="Camera CameraX"/> <img src="https://img.shields.io/badge/Testing-JUnit4_%2B_LeakCanary-D32F2F?style=for-the-badge&logo=junit5&logoColor=white" alt="Testing JUnit4 %2B LeakCanary"/> <img src="https://img.shields.io/badge/Android-6.0_to_16_(API_23--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 6.0 to 16 (API 23--36)"/> <img src="https://img.shields.io/badge/CI-GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions&logoColor=white" alt="CI GitHub Actions"/>
</p>

<hr/>

## 🎓 Wipro Project Evaluation & Guidance

> **Project Evaluation:** This complete Android application was developed for the **Wipro Project Evaluation** under the **CoE "Android with Kotlin"** training program.
>
> **Developed By:** Amit Kumar Bisoyi ([@cyberscout7](https://github.com/cyberscout7))
>
> **Guidance:** Built on the Wipro CoE syllabus. Every topic, from Kotlin basics to Coroutines, MVVM, WorkManager, Retrofit, Jetpack Compose Navigation, the Manifest, JUnit and LeakCanary, is used in real, working code. See the [syllabus → code map](#syllabus--code-map).

**For evaluators: quick check in 5 minutes**

| What to check | Where |
|---|---|
| Download and install the app | [Deployment guide](#deployment-guide-step-by-step) → Step 2B and Step 3 |
| How an SOS works end to end | [Flow diagram](#from-danger-to-help-in-seconds) |
| Architecture (MVVM) | [Architecture diagram](#architecture-mvvm) and [Project structure](#project-structure) |
| Each syllabus topic in code | [Syllabus → code map](#syllabus--code-map) |
| Unit tests (53 JUnit tests) | `./gradlew testDebugUnitTest`, or the green **Android CI** run in the Actions tab |
| What it looks like | [Screenshots](#screenshots) |

<hr/>

## 📌 About the project

SheShield is a complete Android app, written in Kotlin with Jetpack Compose, that helps a woman in danger alert her trusted people within seconds. A single action sends an **SMS with a live Google Maps link** to saved contacts, **auto-calls them one by one**, **sounds a loud siren**, **records photo, video and audio evidence**, and keeps **sharing live location** from a foreground service until she taps **"I'm safe"**. SMS goes through the SIM, so the core alert **works with no internet**.

It is built as a **Wipro fresher / CoE "Android with Kotlin" capstone**. Every syllabus topic is used in real code (see the [syllabus map](#syllabus--code-map)).

| | |
|---|---|
| Min Android | **6.0 Marshmallow (API 23)**, the first version with runtime permissions (~99% of active devices) |
| Target / compile | **Android 16 (API 36)** |
| Language / UI | Kotlin 2.2 · Jetpack Compose (Material 3) · Navigation Compose |
| Architecture | MVVM + Repository · StateFlow · Coroutines/Flow · manual DI (`AppContainer`) |
| Storage | Room (contacts, SOS history) · DataStore (settings, last location) |
| Background | Foreground Service (location / microphone / camera / specialUse) · WorkManager |
| Camera | CameraX (ImageCapture + VideoCapture, no preview) |
| Network | Retrofit + Gson (JSON) · OkHttp logging |
| Quality | JUnit 4 + kotlinx-coroutines-test · LeakCanary (debug builds) |

---

## 🔄 How it works

### From danger to help, in seconds

```mermaid
flowchart TD
    A([She is in danger]) --> T{How is SOS started?}
    T -->|Tap SOS button| C
    T -->|Shake phone<br/>app closed, screen locked| C
    T -->|Power button x3| C
    T -->|Volume-down x4<br/>app closed| C
    T -->|Widget / shortcut| C
    T -->|Safe Journey<br/>missed check-in| C
    C[3 s countdown<br/>tap Cancel if false alarm] --> S[["SafetyService starts<br/>(foreground, survives app close)"]]
    S --> L[Get GPS fix<br/>last 2 min or wait max 5 s]
    L --> M[SMS with Google Maps link<br/>to ALL contacts]
    S --> SI[Loud siren + vibration<br/>full alarm volume]
    S --> CA[Auto-call contacts one by one<br/>fixed SIM, no SIM popup]
    S --> EV[Evidence]
    EV --> P[Photos: back + front camera]
    EV --> V[Video: back then front<br/>with sound + location]
    EV --> AU[Audio: noise-cancelled mic<br/>siren paused in gaps]
    P & V & AU --> SH[History + one-tap WhatsApp<br/>+ auto upload to server]
    M --> LT{Still moving?}
    LT -->|moved 100 m or<br/>every N min| M2[Live location SMS<br/>to ALL contacts] --> LT
    LT -->|taps I'M SAFE| OK([All-clear SMS to contacts])
    S -.->|attacker opens power menu<br/>or shuts down| PO[SMS: phone being switched off<br/>+ last location]
    PO -.->|phone restarts| RB[SMS before unlock<br/>then tracking resumes]
```

### Architecture (MVVM)

```mermaid
flowchart LR
    subgraph UI["UI layer: Jetpack Compose"]
        H[Home] --- CT[Contacts] --- HI[History] --- SE[Settings] --- SU[Safety setup]
    end
    subgraph VM["ViewModels (StateFlow)"]
        SVM[SosViewModel]
        CVM[ContactsViewModel]
        HVM[HistoryViewModel]
        STVM[SettingsViewModel]
    end
    subgraph DATA["Data layer: repositories"]
        CR[(Room: contacts,<br/>SOS history)]
        DS[(DataStore:<br/>settings)]
        API[Retrofit: alert server,<br/>reverse geocoding]
    end
    subgraph BG["Background"]
        FS[SafetyService<br/>foreground]
        AS[VolumeKeyService<br/>accessibility]
        WM[WorkManager:<br/>sync, upload, journey]
        BR[BootReceiver]
    end
    subgraph DEV["Phone hardware"]
        GPS[GPS] 
        SMS[SMS / Calls]
        CAM[CameraX + Mic]
        SEN[Accelerometer]
    end
    UI --> VM --> DATA
    VM --> FS
    AS --> FS
    BR --> FS
    FS --> SosEngine[SosEngine] --> DATA
    SosEngine --> SMS
    FS --> GPS & CAM & SEN
    FS --> WM --> API
    FS -. SosStateHolder StateFlow .-> VM
```

<a id="screenshots"></a>

## 📱 Screenshots

Real screenshots from the app running on an Android 14 emulator (captured automatically by `.github/workflows/screenshots.yml`).

| Welcome | Safety setup | Home + Guardian | SOS countdown |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/welcome.png" width="200"/> | <img src="docs/screenshots/safety_setup.png" width="200"/> | <img src="docs/screenshots/home.png" width="200"/> | <img src="docs/screenshots/sos_countdown.png" width="200"/> |
| **Settings** | **Contacts** | **Helplines** | **History + live SOS** |
| <img src="docs/screenshots/settings.png" width="200"/> | <img src="docs/screenshots/contacts.png" width="200"/> | <img src="docs/screenshots/helplines.png" width="200"/> | <img src="docs/screenshots/history.png" width="200"/> |

---

## ✨ Features

### Research: what existing apps do, and what SheShield took from them

| App (agency) | Key idea | Implemented in SheShield as |
|---|---|---|
| **Himmat Plus** (Delhi Police) | SOS via button or power-button shortcut; sends location and a short audio/video clip to police and family | Big SOS button, **power button ×3** trigger (with loud siren), **30 s audio clip** recorded during SOS, SMS to contacts, optional **POST to a control-room server** |
| **T-Safe** (Telangana Police) | Ride monitoring, live-location link shared with family, works by dialling 100/112 even on basic phones | **Safe Journey** check-in timer (auto-SOS if you don't check in), **live-location SMS every N minutes**, everything goes over **plain SMS** so it works offline |
| **Disha** (Andhra Pradesh) | SOS by **shaking the phone**, nearby help, helplines | **Shake-to-SOS** (accelerometer) in Guardian mode, **helpline directory** |
| Generic women-safety apps on Play Store | Fake call, widgets, emergency contacts | **Fake incoming call** (scheduled, rings on the lock screen), **home-screen SOS widget**, **launcher shortcuts**, Room-backed **contacts** |

### Full feature list
1. **SOS button** with a short cancellable countdown (3 s by default, 0–10 s configurable). The first SMS goes out within seconds: a GPS fix from the last 2 minutes is used instantly, otherwise the app waits at most 5 s. The SOS screen shows a live checklist (SMS sent, location shared, calling, recording, evidence, siren). Pulsing custom Compose button.
2. **Guardian mode is ON by default.** As soon as the required setup (a contact, location, SMS) is done, shake and power-button SOS work **with the app closed and the screen locked**. Guardian restarts after a reboot, and the accessibility service revives it if a phone cleaner (ColorOS, MIUI) kills it.
2b. **Guided safety setup:** one checklist screen detects every missing permission, accessibility, battery optimisation, auto-start and GPS, deep-links to the exact settings page, shows the "Allow restricted settings" steps, and turns each row green when you return.
2c. **6 ways to trigger SOS:** button · **shake** · **power button ×3** · **volume-down ×4, even with the app closed or the screen off** (needs the SheShield accessibility service, which you turn on once) · **home-screen widget** · **launcher shortcut** (long-press the icon).
3. **SMS to every saved contact** with a Google Maps link, accuracy, time and battery %. Messages are ASCII-only, so the link fits in the first 160-character segment.
4. **Auto-call ALL emergency contacts one after another.** If a call isn't answered or is rejected, the next contact is called. A call longer than 45 s counts as answered and stops the chain. Settings also offer "primary only" or "112". On **dual-SIM** phones the call and SMS always use a fixed SIM (Auto / SIM 1 / SIM 2 in Settings), so the "Which SIM?" dialog never slows the call down. This needs `READ_PHONE_STATE`. The call is placed through `TelecomManager.placeCall`, which also works from a background service.
5. **Photo + video evidence:** during an SOS, CameraX silently takes a photo with the back camera and one with the front camera, then records a video with the **back camera and then the front camera** (15 s total by default), **with sound and GPS location** stamped in the file. Most phones can't record both cameras at the same moment, so the clips alternate. Files are stored in SOS History. They're **uploaded automatically** (multipart Retrofit + WorkManager) to the alert server once the phone is online, and a notification lets you **send them to contacts in one tap** via WhatsApp, MMS or email.
   > Why not inside the SMS? Plain SMS only carries text. Sending MMS silently needs the app to be the default SMS app, and WhatsApp has no API to send without a tap. So the SMS carries the live-location link, while photos and video go to the server automatically and to contacts through the one-tap share.
5b. **Audio evidence:** an AAC clip (10–120 s) is saved privately and can be played back from History. It uses the noise- and echo-cancelling voice mic. While any recording runs the **siren switches to a gapped pattern**, so the alarm stays loud but voices are captured clearly between the bursts.
5c. **WhatsApp in one tap:** History and the evidence notification have a **"WhatsApp <contact>"** button per contact that opens that contact's chat with the file and location already attached. You tap Send once (WhatsApp does not allow apps to send without that tap).
6. **Live location tracking:** a foreground service streams GPS and sends an **SMS update every N minutes** to ALL emergency contacts: a new SMS whenever she moves 100 m+ (max once a minute) plus a heartbeat every N minutes, until "I'm safe". "I'm safe" sends an all-clear SMS.
6b. **If the attacker switches the phone off:** no app can run on a phone that is off. SheShield does what is technically possible:
   - When the power menu opens during an SOS, contacts get "someone may be switching off the phone" with the last location (via the accessibility service).
   - When shutdown starts (`ACTION_SHUTDOWN`), an SMS goes to all contacts within the ~1 s Android allows.
   - Right after a restart, **even before the PIN is entered** (Direct Boot, `LOCKED_BOOT_COMPLETED`), contacts get "phone was switched off and restarted" with the last location.
   - After unlock, live tracking **resumes automatically**. Resuming in the background needs location "Allow all the time", which you can grant in Settings.
7. **Offline-first:** SMS and GPS need no internet. The server alert is queued in **WorkManager** and sent when the network returns.
8. **Emergency contacts** (Room). Add them manually or pick from a **searchable in-app phone book**. Duplicates are merged: the same person synced from Google, the SIM and WhatsApp appears once. The same number can't be saved twice. Indian number validation and normalisation, a primary contact (★), and a limit of 10.
9. **Helplines:** 112, 100, **1091**, **181**, NCW 7827170170, 108, 101, 1930 (cyber crime), 1098, 14567. One tap opens the dialer.
10. **Fake call:** schedule a realistic incoming call (5 s to 5 min). It uses a full-screen notification so it rings even on the lock screen.
11. **Safe Journey:** set your destination and ETA. You get a reminder 5 min before the deadline, then an automatic SOS if you don't check in.
12. **SOS history** with trigger source, SMS count, call status, server-sync status, map link and audio playback.
13. **Location card** shows coordinates, a street address (reverse-geocoded with Retrofit from OpenStreetMap) and Share / Open-map buttons.
14. **Settings**, grouped into simple cards with icons and a live summary: Ways to start SOS, Alarm (siren, vibration, calls), You and your contacts, Live location, Evidence, SIM card and Advanced. Changes save automatically.

---

## 📲 Compatibility: how each Android version is handled

| API | Android | What changes | Where it's handled |
|---|---|---|---|
| 23 | 6.0 | Runtime permissions | `PermissionPolicy`, `MainActivity.requestPermissions()` |
| 26 | 8.0 | Notification channels; `startForegroundService` | `NotificationHelper.createChannels`, `ContextCompat.startForegroundService` |
| 27 | 8.1 | `setShowWhenLocked` / `setTurnScreenOn` | `FakeCallActivity.showOverLockScreen()` (window flags below 27) |
| 29 | 10 | FGS types; background activity starts blocked | `SafetyService.foregroundTypes()`; full-screen-intent fake call; `TelecomManager.placeCall` |
| 30 | 11 | Microphone FGS type; package visibility | `FOREGROUND_SERVICE_TYPE_MICROPHONE`; `<queries>` in manifest |
| 31 | 12 | `PendingIntent` mutability; FGS start from background restricted; new `SmsManager`/`MediaRecorder` constructors | `FLAG_IMMUTABLE` everywhere; `SafetyService.send()` catches and falls back; `SmsSender`, `AudioRecorder` |
| 33 | 13 | `POST_NOTIFICATIONS` runtime permission; receiver export flags | `PermissionPolicy`, `NotificationHelper.notifyIfAllowed`, `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)` |
| 34 | 14 | Typed FGS permissions; `specialUse`; no location/mic FGS from BOOT_COMPLETED | Manifest `FOREGROUND_SERVICE_*`; `BootReceiver` only posts a reminder |
| 35–36 | 15–16 | Edge-to-edge enforced | `enableEdgeToEdge()` + Scaffold insets |

**No background-location permission is requested.** The foreground service (type `location`) is started while the app is visible, which keeps "while-in-use" access when the screen turns off. This is simpler for users and avoids Play Store background-location review.

Devices **without Google Play services** (Huawei, AOSP) fall back from the Fused Location Provider to `LocationManager` (`LocationTracker`).

---

<a id="syllabus--code-map"></a>

## 📚 Syllabus → code map

| # | Syllabus topic | Where to look |
|---|---|---|
| 1 | Android Studio, project structure, Gradle | `settings.gradle.kts`, `gradle/libs.versions.toml` (version catalog), `app/build.gradle.kts` |
| 2 | Kotlin basics: types, null safety, collections, enums, classes | `core/PhoneValidator.kt` (`when`, `Regex`, null-safe calls), `core/SosState.kt` (`enum class TriggerSource`), `ui/helplines/HelplinesScreen.kt` (`groupBy`, `Map`), `data/local/Entities.kt` (data classes) |
| 3 | Lambdas, **scope functions**, exceptions, extensions, **sealed classes**, **generics**, visibility | `core/Outcome.kt` (sealed + generic `Outcome<out T>`, inline `map`, `outcomeOf`), `core/SosState.kt` (sealed `SosState`), `ui/navigation/Screen.kt` (sealed routes), `core/Extensions.kt` + `toMapsLink()` (extensions), `apply/also/let/run` in `AppDatabase`, `NetworkModule`, `ReverseGeocodeResponse.shortAddress()`, `SosStateHolder` (`internal` setters), `ShakeDetector(onShake: () -> Unit)` |
| 3 | **Coroutines & Flow** | `SmsSender.sendToAll` (`supervisorScope` + `async/awaitAll`), `LocationTracker.updates` (`callbackFlow` + `awaitClose`), `withTimeoutOrNull`, `CoroutineExceptionHandler` in `SafetyService`, `combine`/`stateIn` in `SosViewModel` |
| 5 | **MVVM**, App & View lifecycle | `ui/*/…ViewModel.kt` + `data/repository/Repositories.kt`; `core/LifecycleLogger.kt` attached to `ProcessLifecycleOwner`, `MainActivity`, `FakeCallActivity` (watch Logcat tag `Lifecycle`) |
| 6 | Multithreading, Executors, Dispatchers, **WorkManager** | `AudioRecorder` (`ScheduledExecutorService`), `Dispatchers.IO` in `SmsSender`/`RemoteRepository`, `work/AlertSyncWorker.kt` (network constraint + exponential backoff), `SafeJourneyWorker`, `FakeCallWorker` |
| 7 | **Retrofit + JSON** | `data/remote/Apis.kt` (`@POST @Url` + `@Body`, `@GET @Query`), `data/remote/dto/Dtos.kt` (`@SerializedName`), interceptors |
| 8 | **Jetpack Compose**: state, layouts, components, Navigation, ViewModel, StateFlow | `ui/navigation/AppNavHost.kt` (NavHost, bottom bar, nested routes), `ui/components/SosButton.kt` (custom composable, Canvas, infinite animation), `collectAsStateWithLifecycle`, `rememberSaveable`, `LaunchedEffect`, `DisposableEffect` |
| 9 | Manifest configuration | `AndroidManifest.xml`: permissions, `uses-feature required=false`, FGS types + `specialUse` property, `<queries>`, widget, shortcuts, `showWhenLocked`, WorkManager initializer removal |
| 10 | **JUnit** | `app/src/test/…`: **53 tests** covering phone validation, SMS text, power/volume/shake gesture detection, the per-API permission matrix, `Outcome`, and the contacts repository + ViewModel using a fake DAO and `Dispatchers.setMain` |
| 11 | **LeakCanary** / Profiler | `debugImplementation(libs.leakcanary)`. Install the debug APK and LeakCanary watches automatically. When it finds a leak it shows a notification; tap it to see the leak trace. Its separate "Leaks" launcher icon is turned off in `app/src/debug/res/values/leakcanary.xml`, because that icon is part of the SheShield app and uninstalling it removes SheShield too. Leak-safe choices: `AppContainer` holds only the application context, the `MediaPlayer` is released in `DisposableEffect`, and receivers and sensors are unregistered in `onDestroy` |

---

<a id="project-structure"></a>

## 🗂️ Project structure

```
app/src/main/java/com/sheshield/sos/
├── SheShieldApp.kt            Application, WorkManager config, AppContainer
├── di/AppContainer.kt         manual dependency injection
├── core/                      pure Kotlin logic (unit-tested): Outcome, SosState, PhoneValidator,
│                              SosMessageBuilder, PressPatternDetector, ShakeCounter, PermissionPolicy
├── data/
│   ├── local/                 Room: entities, DAOs, AppDatabase
│   ├── settings/              DataStore: UserSettings, JourneyState, last location
│   ├── remote/                Retrofit APIs + DTOs
│   └── repository/            ContactRepository, HistoryRepository, RemoteRepository
├── location/LocationTracker   Fused + LocationManager fallback, callbackFlow
├── sos/                       SosEngine (orchestrator), SmsSender, EmergencyCaller, AudioRecorder
├── service/                   SafetyService (FGS), ShakeDetector, NotificationHelper, SosStateHolder
├── work/                      AlertSyncWorker, SafeJourneyWorker, FakeCallWorker
├── receiver/BootReceiver      widget/SosWidgetProvider
└── ui/                        MainActivity, FakeCallActivity, theme, navigation, home, contacts,
                               helplines, history, settings, fakecall, journey
```

**SOS flow (`SosEngine.trigger`)**
1. Get a GPS fix (12 s timeout, otherwise the last known location).
2. Write the event to Room.
3. Send SMS to all contacts in parallel.
4. Auto-call 112.
5. Queue the server alert in WorkManager.

After that, `SafetyService` records audio and sends live-location SMS updates until "I'm safe".

---

<a id="deployment-guide-step-by-step"></a>

## 🚀 Deployment guide (step by step)

Pick **one** of the two build routes in step 2. Route A needs a computer with Android Studio, route B needs only a browser.

### Step 1: Get the code
- **Git:** `git clone https://github.com/cyberscout7/SheShield-Women-SOS.git`
- **Or the zip:** download it and extract it to a short path without spaces, for example `C:\Projects\SheShield` (long Windows paths break Gradle).

### Step 2A: Build with Android Studio
1. Install **Android Studio** (Narwhal 2025.1 or newer). It ships with JDK 17+, which this project needs.
2. **File → Open** and choose the project folder (the one that contains `settings.gradle.kts`). Click **Trust Project**.
3. Wait for **Gradle sync** to finish (first time: 5–15 minutes, it downloads Android SDK 36 and the libraries). If it asks to install a missing SDK platform, click **Install**.
4. Build the APK:
   - **Build → Generate App Bundles or APKs → Generate APKs**, or
   - in the Terminal tab: `./gradlew assembleRelease` (Windows: `gradlew.bat assembleRelease`)
5. The APK is at `app/build/outputs/apk/release/app-release.apk`. Use **release** for everyday use: it's smaller and smoother. The debug APK (`assembleDebug`) includes LeakCanary and is meant for development.
6. **Optional, straight to the phone:** turn on **Developer options → USB debugging** on the phone, plug it in, choose it in the device list and press **Run ▶**.

```bash
./gradlew testDebugUnitTest     # run the 53 JUnit tests
./gradlew assembleRelease       # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk (with LeakCanary)
./gradlew bundleRelease         # app/build/outputs/bundle/release/app-release.aab (for Play Store)
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Step 2B: Build with GitHub Actions (no Android Studio needed)
1. Push any change to `main`, or open the **Actions** tab → **Android CI** → **Run workflow**.
2. Wait about 5 minutes for the green tick. The workflow runs the unit tests, then builds the debug and release APKs.
3. Open the finished run, scroll to **Artifacts** and download **SheShield-apk** (a zip).
4. Extract it. Inside `release/` is `app-release.apk`.

### Step 3: Install on the phone
1. Copy `app-release.apk` to the phone (USB cable, Google Drive, WhatsApp "Document", or email).
2. **If an older SheShield is installed, uninstall it first.** The database format changed, and a phone also refuses to update an app signed with a different key.
3. Tap the APK. When Android asks, allow **Install unknown apps** for the app you opened it from (Files, Chrome, WhatsApp...), then tap **Install**.
4. If **Play Protect** warns about an unknown app, tap **More details → Install anyway**. This happens with any app not from the Play Store.

### Step 4: Unlock SMS and Accessibility (Android 13+ when installed from a file)
Android blocks SMS and Accessibility for APKs installed from a file and shows **"App was denied access"** or **"Restricted setting"**. Installs from Android Studio over USB are not blocked, which is why SMS can work there but not from the APK. Unlock it once:
1. Open SheShield and tap **Allow** on the SMS row in Safety setup, so Android records the block.
2. Long-press the SheShield icon → **App info** (or Settings → Apps → SheShield SOS).
3. Tap **⋮** in the top-right corner → **Allow restricted settings** → confirm with your PIN or fingerprint.
4. Go back to Safety setup and tap **Allow** on SMS again. It now shows the normal permission dialog.
5. Do the same for **Volume-down x4 with app closed**: **Open** → Accessibility → Installed / Downloaded apps → **SheShield SOS** → On.

Until SMS is unlocked, an SOS opens your SMS app with every contact and the location link filled in, so one tap on Send still alerts everyone.

### Step 5: First-run setup on the phone
1. On the welcome dialog, enter your name and your first trusted contact, then tap **Save & continue setup**.
2. On **Safety setup**, tap each button until every row is green. Guardian mode switches on by itself as soon as the required rows are done.
3. **Battery:** allow "Run in background". On **ColorOS / Realme / Oppo, MIUI / Xiaomi, Vivo, OnePlus**, also open **Auto-start** from Safety setup and switch SheShield on, otherwise the phone may kill Guardian mode.
4. **Location:** choose **Precise**, then "Allow all the time", so tracking resumes after a restart.
5. Add more contacts under **Contacts** (up to 10). SMS, calls and the live location go to all of them.
6. Optional: long-press the home screen → **Widgets → SheShield SOS** to add the one-tap SOS widget.

### Step 6: Test it safely
Do one real test with a friend before you rely on it. See [Testing safely](#testing-safely) below, and don't test with 112.

### Step 7 (optional): Sign with your own key
The release APK is signed with the debug key so it installs out of the box. For a real release, use your own key:
1. Android Studio → **Build → Generate Signed App Bundle / APK → Create new...** and save the `.jks` file **outside** the project folder. Back it up: if you lose it you can never update the app.
2. Create `keystore.properties` in the project root (it is git-ignored, never commit it):
   ```properties
   storeFile=../keys/sheshield-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=sheshield
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Run `./gradlew assembleRelease` or `bundleRelease`. Gradle uses your key automatically when this file exists.

### Step 8 (optional): Publish on Google Play
1. Create a [Play Console](https://play.google.com/console) developer account (one-time US$25 fee and identity verification).
2. **Create app**, fill in the store listing, the privacy policy URL, **Data safety** (location, contacts, audio, photos and video are collected and shared with the user's chosen contacts), and the content rating.
3. Build an **App Bundle** (`./gradlew bundleRelease`) signed with your key, and enrol in **Play App Signing**.
4. New personal developer accounts must first run a **closed test with at least 12 testers for 14 days** before production access ([Google's rules](https://support.google.com/googleplay/android-developer/answer/14151465)).
5. **Restricted permissions:** Play only lets `SEND_SMS` and `CALL_PHONE` through a Permissions Declaration, and an app that isn't the default SMS app is often refused. For Play, plan a variant that opens the SMS app pre-filled (the fallback already in `SmsSender.openComposer`) instead of sending silently. Also declare the accessibility service use and the `specialUse` foreground service.
6. The app already targets API 36, which meets Play's [target API requirement](https://developer.android.com/google/play/requirements/target-sdk).

### Testing safely
- Set **Settings → Emergency number** to a friend's number, or turn off **Auto-call**, while testing. **Don't call 112 for tests.**
- On an emulator, set a location under *Extended controls → Location*. To test shake, use *Virtual sensors → Accelerometer*.
- Check **Logcat** with the filters `SosEngine`, `SafetyService`, `Lifecycle` and `OkHttp`.
- The default alert server is `https://httpbin.org/post`, which echoes your JSON back. You can see the request and response in Logcat under the `OkHttp` tag.

---

## ⚠️ Notes & limitations
- **Play Store policy:** `SEND_SMS` and `CALL_PHONE` are restricted permissions on Google Play. A Play release would need a policy declaration, or would have to switch to opening the SMS app (`ACTION_SENDTO`). Sideloaded and debug builds work as shown.
- **Power-button detection** counts screen on/off events, so it only works while Guardian mode is running. Some OEM ROMs (MIUI, ColorOS) kill background services, so ask users to disable battery optimisation for the app.
- **APK installed from a file (WhatsApp, Files, browser):** Android 13+ treats SMS and Accessibility as *restricted settings* for such apps and shows "App was denied access". Installs from Android Studio / ADB are exempt, which is why SMS worked there. Fix once: **App info → ⋮ → Allow restricted settings**, then allow SMS. The Safety setup screen walks through this. Until it's fixed, every SOS opens the SMS app (and a notification) with all contacts and the location link filled in, so one tap on Send still alerts everyone, and History shows why the SMS failed.
- **Volume-key trigger with the app closed** needs the SheShield accessibility service. On Android 13+ a sideloaded APK must first get **App info → ⋮ → Allow restricted settings**.
- After a reboot, Android 14+ doesn't allow restarting a location or microphone service, so the app shows a reminder notification instead.
- Helpline numbers are national (India) numbers verified at the time of writing. State-specific numbers can be added in `Helplines.all`.

## 💡 Ideas for extension
Video evidence (CameraX) · Firebase backend with a web dashboard for live tracking · nearby police stations (Maps SDK / Places) · Wear OS SOS tile · voice keyword trigger · multi-language UI (Hindi, Telugu, Odia).

---
*Educational project for the Wipro CoE "Android with Kotlin" track. Not affiliated with any police department or with the apps referenced above.*
