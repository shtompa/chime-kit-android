# `chime-kit` — Amazon Chime SDK Library for Android

A modular, production-ready Android library wrapping **Amazon Chime SDK `0.25.4`**. It moves meeting lifecycle, foreground service management, Android 12–15 runtime permissions, audio device routing, proximity sensor handling, and network monitoring into a single reusable module—so consuming apps only wire credentials and UI.

---

## Architecture & Modules

```text
chime-kit-android/
├── chime-kit/       # Headless core engine, foreground service, permissions, models, callbacks & unit tests
├── chime-kit-ui/    # Optional drop-in XML/ViewBinding call screen, DiffUtil adapters & audio picker
└── sample/          # Minimal demo app showing both Drop-In UI and Custom UI modes
```

| Module | Artifact ID | Responsibility |
|---|---|---|
| `:chime-kit` | `com.shtompa.chimekit:chime-kit:1.0.0` | `ChimeCallClient` facade, `ChimeCallService` foreground service, `ChimeCallEngine`, `ChimePermissionHelper`, `AudioDeviceController`, `ProximityController`, `NetworkMonitor`, `ChimeVideoView`, `StateFlow`/`SharedFlow` + `ChimeCallListener`. |
| `:chime-kit-ui` | `com.shtompa.chimekit:chime-kit-ui:1.0.0` | Optional `ChimeCallActivity`, `ChimeCallFragment`, `AudioDeviceBottomSheet`, `VideoTileAdapter` (`DiffUtil`), and `AudioDeviceAdapter` (`DiffUtil`). |
| `:sample` | — | Reference app demonstrating both `ChimeCallActivity.launch(...)` and custom UI integration via `ChimeCallListener`. |

### Key Requirements
- **Minimum SDK:** API 24 (`Android 7.0`)
- **Compile / Target SDK:** API 35 (`Android 15`)
- **JDK / Kotlin JVM Target:** `17`
- **Amazon Chime SDK:** `software.aws.chimesdk:amazon-chime-sdk:0.25.4` (encapsulated inside `:chime-kit` — host apps never import AWS SDK classes directly)
- **Zero DI framework required:** No Hilt, Dagger, or Koin dependencies inside `:chime-kit` or `:chime-kit-ui`.

---

## Quick Start

### Option A: Drop-In Call Screen (`:chime-kit-ui`) — 5 Lines

`ChimeCallActivity` automatically requests permissions, shows rationale or App Settings dialogs when denied, starts `ChimeCallService` in the background, renders video tiles, and closes cleanly when the call ends.

```kotlin
// Reference: sample/src/main/kotlin/com/chimekit/sample/MainActivity.kt
val credentials = ChimeMeetingCredentials(
    meetingId = meeting.meetingId,
    externalMeetingId = meeting.externalMeetingId,
    mediaRegion = meeting.mediaRegion,
    mediaPlacement = ChimeMediaPlacement(
        audioHostUrl = placement.audioHostUrl,
        audioFallbackUrl = placement.audioFallbackUrl,
        signalingUrl = placement.signalingUrl,
        turnControlUrl = placement.turnControlUrl
    ),
    attendeeId = attendee.attendeeId,
    externalUserId = attendee.externalUserId,
    joinToken = attendee.joinToken
)

ChimeCallActivity.launch(
    context = this,
    credentials = credentials,
    config = ChimeCallConfig(
        enableVideo = true,
        enableVoiceFocus = true
    )
)
```

### Option B: Custom UI (`:chime-kit` only)

#### 1. Request Permissions (Built-In)

`ChimePermissionHelper` handles API 24–35 permission rules cleanly:
- **Required:** `RECORD_AUDIO`, plus `CAMERA` when `includeVideo = true`.
- **Recommended (graceful degradation):** `BLUETOOTH_CONNECT` (API 31+) and `POST_NOTIFICATIONS` (API 33+). Calls still connect if these are denied (`ChimePermissionResult.GrantedWithDegraded`).
- **Auto-merged manifest permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `MODIFY_AUDIO_SETTINGS`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_CAMERA`, and `FOREGROUND_SERVICE_PHONE_CALL` are already declared in [`chime-kit/src/main/AndroidManifest.xml`](chime-kit/src/main/AndroidManifest.xml).

```kotlin
// Reference: chime-kit/src/main/kotlin/com/chimekit/permission/ChimePermissionHelper.kt
private val permissionLauncher = ChimePermissionHelper.createLauncher(
    caller = this,
    includeVideo = true
) { result ->
    when (result) {
        is ChimePermissionResult.AllGranted,
        is ChimePermissionResult.GrantedWithDegraded -> {
            client.startCall(credentials, ChimeCallConfig(enableVideo = true))
        }
        is ChimePermissionResult.Denied -> showRationaleDialog()
        is ChimePermissionResult.PermanentlyDenied -> ChimePermissionHelper.openAppSettings(this)
    }
}
```

#### 2. Receive UI Updates (Callback or Flow)

Use **either** main-thread callbacks (`ChimeCallListener`) **or** Kotlin `StateFlow`/`SharedFlow`:

```kotlin
// Callback style (Reference: sample/src/main/kotlin/com/chimekit/sample/CustomCallActivity.kt)
val client = ChimeCallClient.getInstance(this)
client.addListener(object : ChimeCallListener {
    override fun onStateChanged(state: ChimeCallState) { render(state) }
    override fun onVideoTilesChanged(tiles: List<ChimeVideoTile>) { updateTiles(tiles) }
    override fun onEvent(event: ChimeCallEvent) { handleEvent(event) }
    override fun onError(error: ChimeCallError) { showError(error.message) }
})
```

```kotlin
// Coroutines / Flow style (Reference: chime-kit-ui/src/main/kotlin/com/chimekit/ui/ChimeCallFragment.kt)
lifecycleScope.launch {
    repeatOnLifecycle(Lifecycle.State.STARTED) {
        launch { client.callState.collect { state -> render(state) } }
        launch { client.events.collect { event -> handleEvent(event) } }
    }
}
```

#### 3. Render Video Without AWS SDK Imports

```xml
<com.chimekit.view.ChimeVideoView
    android:id="@+id/videoView"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

```kotlin
// Reference: chime-kit/src/main/kotlin/com/chimekit/view/ChimeVideoView.kt
client.bindVideoView(tile.tileId, binding.videoView)
// Always unbind when the view is recycled or destroyed:
client.unbindVideoView(tile.tileId)
```

---

## Background Call Service Guarantees

[`ChimeCallService`](chime-kit/src/main/kotlin/com/chimekit/service/ChimeCallService.kt) owns the active `ChimeCallEngine` lifecycle—not an `Activity` or `Fragment`:
- **Survives backgrounding & rotation:** Locking the screen, switching apps, or rotating the device does not drop the call.
- **Android 14+ foreground service compliance:** Dynamically computes `ServiceInfo.FOREGROUND_SERVICE_TYPE_*` flags based on actually granted runtime permissions (`MICROPHONE`, `CAMERA` when video is enabled and granted, and optional `PHONE_CALL` only when `ChimeCallConfig.usePhoneCallForegroundType = true`).
- **Safe restart policy:** Uses `START_NOT_STICKY` so the OS never restarts an ended call with a null intent.
- **Ongoing notification controls:** [`ChimeCallNotificationFactory`](chime-kit/src/main/kotlin/com/chimekit/service/ChimeCallNotificationFactory.kt) creates a low-importance channel (`chime_kit_call_channel`) with **Mute/Unmute** and **End Call** actions using `FLAG_IMMUTABLE` pending intents.
- **Pre-flight permission guard:** [`ChimeCallClient.startCall`](chime-kit/src/main/kotlin/com/chimekit/ChimeCallClient.kt) checks required permissions before calling `startForegroundService(...)`, preventing Android 14 `SecurityException` crashes.

---

## Source Code & Test Reference

| Component | Source File | Unit Tests |
|---|---|---|
| Public Facade | [`ChimeCallClient.kt`](chime-kit/src/main/kotlin/com/chimekit/ChimeCallClient.kt) | — |
| Foreground Service | [`ChimeCallService.kt`](chime-kit/src/main/kotlin/com/chimekit/service/ChimeCallService.kt) | — |
| Notification Builder | [`ChimeCallNotificationFactory.kt`](chime-kit/src/main/kotlin/com/chimekit/service/ChimeCallNotificationFactory.kt) | — |
| Chime SDK Engine | [`ChimeCallEngine.kt`](chime-kit/src/main/kotlin/com/chimekit/internal/ChimeCallEngine.kt) | — |
| Pure State Reducer | [`ChimeCallStateReducer.kt`](chime-kit/src/main/kotlin/com/chimekit/state/ChimeCallStateReducer.kt) | [`ChimeCallStateReducerTest.kt`](chime-kit/src/test/kotlin/com/chimekit/state/ChimeCallStateReducerTest.kt) |
| Permission System | [`ChimePermissions.kt`](chime-kit/src/main/kotlin/com/chimekit/permission/ChimePermissions.kt), [`ChimePermissionHelper.kt`](chime-kit/src/main/kotlin/com/chimekit/permission/ChimePermissionHelper.kt) | [`ChimePermissionHelperTest.kt`](chime-kit/src/test/kotlin/com/chimekit/permission/ChimePermissionHelperTest.kt) |
| Audio Device Routing | [`AudioDeviceController.kt`](chime-kit/src/main/kotlin/com/chimekit/internal/AudioDeviceController.kt) | — |
| Proximity Sensor | [`ProximityController.kt`](chime-kit/src/main/kotlin/com/chimekit/internal/ProximityController.kt) | [`ProximityControllerTest.kt`](chime-kit/src/test/kotlin/com/chimekit/internal/ProximityControllerTest.kt) |
| Network Monitor | [`NetworkMonitor.kt`](chime-kit/src/main/kotlin/com/chimekit/internal/NetworkMonitor.kt) | — |
| Flow → Listener Bridge | [`ChimeCallListenerBridge.kt`](chime-kit/src/main/kotlin/com/chimekit/internal/ChimeCallListenerBridge.kt) | [`ChimeCallListenerBridgeTest.kt`](chime-kit/src/test/kotlin/com/chimekit/internal/ChimeCallListenerBridgeTest.kt) |
| Video Surface Wrapper | [`ChimeVideoView.kt`](chime-kit/src/main/kotlin/com/chimekit/view/ChimeVideoView.kt) | — |
| Drop-In UI | [`ChimeCallActivity.kt`](chime-kit-ui/src/main/kotlin/com/chimekit/ui/ChimeCallActivity.kt), [`ChimeCallFragment.kt`](chime-kit-ui/src/main/kotlin/com/chimekit/ui/ChimeCallFragment.kt) | — |

---

## Importing Into Another Android Project

### Option 1: Local Gradle Module

In your app's `settings.gradle.kts`:

```kotlin
include(":chime-kit", ":chime-kit-ui")
project(":chime-kit").projectDir = file("/path/to/chime-kit-android/chime-kit")
project(":chime-kit-ui").projectDir = file("/path/to/chime-kit-android/chime-kit-ui")
```

In your app's `build.gradle.kts`:

```kotlin
dependencies {
    implementation(project(":chime-kit"))
    implementation(project(":chime-kit-ui")) // Optional drop-in UI
}
```

### Option 2: Maven Local

```bash
./gradlew :chime-kit:publishToMavenLocal :chime-kit-ui:publishToMavenLocal
```

```kotlin
dependencies {
    implementation("com.shtompa.chimekit:chime-kit:1.0.0")
    implementation("com.shtompa.chimekit:chime-kit-ui:1.0.0") // Optional drop-in UI
}
```

### ProGuard / R8

No manual rules needed—[`chime-kit/consumer-rules.pro`](chime-kit/consumer-rules.pro) is merged automatically into consuming apps when `isMinifyEnabled = true`.

---

## Build & Verification

Requires **JDK 17** and **Android SDK API 35**.

```bash
./gradlew :chime-kit:testDebugUnitTest
./gradlew :chime-kit:assembleRelease :chime-kit-ui:assembleRelease :sample:assembleDebug
```

> **Note:** Unit test suites exist for state reduction/sorting, API 24–35 permission evaluation, idempotent proximity sensor cleanup, and Flow-to-listener bridging. Run the Gradle commands above in Android Studio or CI with JDK 17 and Android SDK 35 to compile and verify the AARs and test results (the authoring machine did not have a JDK or Android SDK installed).
