# `chime-kit` — Amazon Chime SDK Library for Android

A modular, production-ready Android library wrapping **Amazon Chime SDK `0.25.5`**. It moves meeting lifecycle, foreground service management, Android 12–16 runtime permissions, audio device routing, proximity sensor handling, data messaging, call metrics, and network monitoring into a single reusable module—so consuming apps only wire credentials and UI.

---

## Architecture & Modules

```text
chime-kit-android/
├── chime-kit/              # Headless core engine, foreground service, permissions, models, callbacks & unit tests
├── chime-kit-ui/           # Optional drop-in XML/ViewBinding call screen, DiffUtil adapters & audio picker
├── chime-kit-screenshare/  # Optional manifest module for FOREGROUND_SERVICE_MEDIA_PROJECTION (Play-safe)
├── chime-kit-ml/           # Optional ML background blur & replacement wrapper (Chime ML 0.3.3)
└── sample/                 # Minimal demo app showing both Drop-In UI and Custom UI modes
```

| Module | Artifact ID | Responsibility |
|---|---|---|
| `:chime-kit` | `com.github.shtompa.chime-kit-android:core:v1.2.2` | `ChimeCallClient` facade, `ChimeCallService` foreground service, `ChimeScreenShareService`, `ChimeCallEngine`, `ChimePermissionHelper`, `AudioDeviceController`, `ProximityController`, `NetworkMonitor`, `ChimeVideoView`, data messages, screen share, live captions, call metrics, `StateFlow`/`SharedFlow` + `ChimeCallListener`. |
| `:chime-kit-ui` | `com.github.shtompa.chime-kit-android:ui:v1.2.2` | Optional `ChimeCallActivity`, `ChimeCallFragment`, `AudioDeviceBottomSheet`, `VideoTileAdapter` (`DiffUtil`), and `AudioDeviceAdapter` (`DiffUtil`). |
| `:chime-kit-screenshare` | `com.github.shtompa.chime-kit-android:screenshare:v1.2.2` | Optional manifest-only module that merges `FOREGROUND_SERVICE_MEDIA_PROJECTION` and registers `ChimeScreenShareService`. |
| `:chime-kit-ml` | `com.github.shtompa.chime-kit-android:ml:v1.2.2` | Optional `ChimeBackgroundFilters` factory, `ChimeBackgroundFilter`, and `ChimeBackgroundFilterController` wrapping Amazon Chime ML `0.3.3` background blur & replacement. |
| `:sample` | — | Reference app demonstrating both `ChimeCallActivity.launch(...)` and custom UI integration via `ChimeCallListener`. |

### Key Requirements
- **Minimum SDK:** API 24 (`Android 7.0`)
- **Compile / Target SDK:** API 36 (`Android 16`, requires AGP `8.9.0+`)
- **JDK / Kotlin JVM Target:** `17`
- **Amazon Chime SDK:** `software.aws.chimesdk:amazon-chime-sdk:0.25.5` (encapsulated inside `:chime-kit` — host apps never import AWS SDK classes directly; pulls `amazon-chime-sdk-media:0.25.4` transitively)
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

`ChimePermissionHelper` handles API 24–36 permission rules cleanly:
- **Required:** `RECORD_AUDIO`, plus `CAMERA` when `includeVideo = true`.
- **Recommended (graceful degradation):** `BLUETOOTH_CONNECT` (API 31+) and `POST_NOTIFICATIONS` (API 33+). Calls still connect if these are denied (`ChimePermissionResult.GrantedWithDegraded`).
- **Auto-merged manifest permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `MODIFY_AUDIO_SETTINGS`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, and `FOREGROUND_SERVICE_CAMERA` are declared in [`chime-kit/src/main/AndroidManifest.xml`](chime-kit/src/main/AndroidManifest.xml). (`FOREGROUND_SERVICE_PHONE_CALL` is opt-in—declare it and add `phoneCall` to `foregroundServiceType` in your app manifest only if you enable `usePhoneCallForegroundType = true` with a Telecom `ConnectionService`.)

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
binding.videoView.scalingType = ChimeVideoScalingType.ASPECT_FILL // FIT, ASPECT_FILL, ASPECT_BALANCED
client.bindVideoView(tile.tileId, binding.videoView)
// Pause/resume remote video to save bandwidth:
client.pauseRemoteVideoTile(tile.tileId)
client.resumeRemoteVideoTile(tile.tileId)
// Always unbind when the view is recycled or destroyed:
client.unbindVideoView(tile.tileId)
```

#### 4. Data Messages, Screen Share, Live Captions & Call Diagnostics

```kotlin
// Subscribe and send real-time UTF-8 data messages
client.subscribeToDataTopic("chat")
client.sendDataMessage("chat", "Hello from Android!")

// Screen sharing (requires :chime-kit-screenshare; pass single-use MediaProjection result)
client.startScreenShare(result.resultCode, result.data!!, maxBitRateKbps = 1500)
client.stopScreenShare()

// Virtual backgrounds (requires :chime-kit-ml; zero AWS SDK imports required)
val filters = ChimeBackgroundFilters(this)
client.setBackgroundFilter(filters.blur(radius = 10f))
client.setBackgroundFilter(filters.replacement(backgroundBitmap))
client.setBackgroundFilter(filters.none())

// Observe incoming messages via client.events:
//   is ChimeCallEvent.DataMessageReceived -> handle(event.message.text())
//   is ChimeCallEvent.ScreenShareStarted -> updateShareUi(true)
//   is ChimeCallEvent.ScreenShareStopped -> updateShareUi(false)

// Observe live captions & periodic call metrics
lifecycleScope.launch {
    repeatOnLifecycle(Lifecycle.State.STARTED) {
        launch { client.transcripts.collect { event -> renderCaptions(event) } }
        launch { client.metrics.collect { snapshot -> logMetrics(snapshot.values) } }
    }
}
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

### Option 1: JitPack (Recommended — Zero Auth)

In your project's `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

In your app's `build.gradle.kts` (use a release tag from `v1.2.2+` onward, or `main-SNAPSHOT`):

```kotlin
dependencies {
    implementation("com.github.shtompa.chime-kit-android:core:v1.2.2")
    implementation("com.github.shtompa.chime-kit-android:ui:v1.2.2")          // Optional drop-in UI
    implementation("com.github.shtompa.chime-kit-android:screenshare:v1.2.2") // Optional MediaProjection manifest
    implementation("com.github.shtompa.chime-kit-android:ml:v1.2.2")          // Optional background blur/replacement
}
```

### Option 2: Local Gradle Module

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

### Option 3: Maven Local

```bash
gradle :chime-kit:publishToMavenLocal :chime-kit-ui:publishToMavenLocal :chime-kit-screenshare:publishToMavenLocal :chime-kit-ml:publishToMavenLocal
```

```kotlin
dependencies {
    implementation("com.shtompa.chimekit:core:1.2.2")
    implementation("com.shtompa.chimekit:ui:1.2.2")          // Optional drop-in UI
    implementation("com.shtompa.chimekit:screenshare:1.2.2") // Optional MediaProjection manifest
    implementation("com.shtompa.chimekit:ml:1.2.2")          // Optional background blur/replacement
}
```

### APK Size Optimization

`:chime-kit` does not depend on `amazon-chime-sdk-machine-learning`. Omit `:chime-kit-ml` if you do not need background blur or replacement. If another dependency pulls it in transitively, exclude it explicitly:

```kotlin
implementation("com.github.shtompa.chime-kit-android:core:v1.2.2") {
    exclude(group = "software.aws.chimesdk", module = "amazon-chime-sdk-machine-learning")
}
```

### ProGuard / R8

No manual rules needed—[`chime-kit/consumer-rules.pro`](chime-kit/consumer-rules.pro) (and [`chime-kit-ml/consumer-rules.pro`](chime-kit-ml/consumer-rules.pro) when using `:chime-kit-ml`) are merged automatically when `isMinifyEnabled = true`.

---

## Logging & Diagnostics

Configure optional log forwarding and verbosity (default `ChimeLogLevel.WARN`) before or during a call:

```kotlin
client.setLogger(
    logger = { level, tag, message -> Log.d("App/$tag", "[$level] $message") },
    minLevel = ChimeLogLevel.INFO
)
```

---

## Build & Verification

Requires **JDK 17**, **Gradle `8.11.1`**, and **Android SDK API 36** (verified via `.github/workflows/android-ci.yml`; tagged releases attach AARs via `.github/workflows/release.yml`).

```bash
gradle :chime-kit:testDebugUnitTest :chime-kit-ui:testDebugUnitTest :chime-kit-ml:testDebugUnitTest
gradle :chime-kit:assembleRelease :chime-kit-ui:assembleRelease :chime-kit-screenshare:assembleRelease :chime-kit-ml:assembleRelease :sample:assembleDebug
```

> **Note:** Unit test suites cover state reduction/sorting, API 24–36 permission evaluation, proximity sensor cleanup, Flow-to-listener bridging (with error isolation), pending service command queueing, pre-flight credential validation, session status mapping, screen-share foreground gating, audio focus/mode restoration, network drop debouncing, call duration formatting, and ML background filter metadata. Run the commands above with JDK 17 and Android SDK 36 (or rely on GitHub Actions CI).
