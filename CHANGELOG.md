# Changelog

All notable changes to `chime-kit-android` are documented here.
This project follows [Conventional Commits](https://www.conventionalcommits.org/) and [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- Pre-flight credential validation (`ChimeCredentialsValidator`) emitting `ChimeCallErrorCode.INVALID_CREDENTIALS` before starting `ChimeCallService` (PR #16).
- `ChimeSessionStatusMapper` mapping Amazon Chime `MeetingSessionStatusCode` values to `ChimeEndReason` and `ChimeCallError` (PR #16).
- `ChimeLogger` / `ChimeLogLevel` with `ChimeCallClient.setLogger(logger, minLevel)` defaulting to `WARN` (PR #16).
- Defaulted `width` and `height` fields on `ChimeVideoTile`, populated from `onVideoTileSizeChanged` (PR #16).
- `ChimeCallDurationFormatter` (`MM:SS` / `HH:MM:SS`, `Locale.US`) and `:chime-kit-ui:testDebugUnitTest` in Android CI (PR #17).
- `ChimeCallFragment.REQUEST_KEY_CALL_ENDED` / `RESULT_KEY_REASON` Fragment Result API for non-destructive call-end handling in embedded hosts (PR #17).
- Picture-in-Picture mode (`onUserLeaveHint` / `onPictureInPictureModeChanged`), `enableEdgeToEdge()`, RTL-safe window insets, `?attr/chimeCall*` theming with `ChimeUiThemeHelper`, `48dp` touch targets, `contentDescription` labels, active-speaker border, and mute badge in `:chime-kit-ui` (PR #17).
- Zero-AWS-SDK `ChimeVideoFilterProvider` / `ChimeCallClient.setBackgroundFilter(...)` bridge in `:chime-kit` and `ChimeBackgroundFilters` factory in `:chime-kit-ml` with `consumer-rules.pro` and `noCompress += "tflite"` (PR #18).
- Centralized `chimeKitGroupId`, `chimeKitVersion`, and `chimeKitVersionCode` in `gradle.properties`.

### Fixed
- Isolated exceptions thrown by individual `ChimeCallListener` implementations, dispatched initial state on the configured dispatcher, and skipped duplicate initial `StateFlow` seed emissions (PR #16).
- Queued service actions via `PendingServiceActionQueue` while `ChimeCallService` is binding, guarded background `endCall()`, and unbound automatically on `CallEnded` (PR #16).
- Fixed screen-share foreground service start race on Android 14+ with `awaitForeground()`, added a dedicated Stop Sharing notification synced in-process, and switched `stop()` to `stopService()` (PR #16).
- Preserved existing participant metadata on `onAttendeesJoined`, guarded dynamic `setCameraEnabled(true)` with `CAMERA` permission + camera FGS upgrade failure handling, and cleared `engine` on self-stop (PR #16).
- Added voice-communication `AudioFocus` request/abandon and restored the prior `AudioManager.mode` in `AudioDeviceController` (PR #16).
- Debounced transient `NetworkMonitor` drops (1500 ms) and emitted `ConnectionRestored` when recovering from `LOST` to `GOOD` (PR #16).
- Updated `AudioDeviceBottomSheet` live from `callState`, added `FLAG_ACTIVITY_NEW_TASK` for non-Activity `ChimeCallActivity.launch()`, moved hardcoded UI strings to `strings.xml`, and deterministically unbound video tiles on `onDetachedFromRecyclerView` (PR #17).
- Ordered `stopLocalVideo()` before detaching old video processors and returned the active `VideoSource?` from `ChimeBackgroundFilterController.apply()` (PR #18).

### Changed
- Bumped Kotlin from `2.0.21` to `2.1.21` (PR #15), Coroutines to `1.10.2` (PR #11), Turbine to `1.2.1` (PR #7), and AndroidX dependencies (PR #10).

## [1.2.2]
- Shortened Maven/JitPack artifact IDs to `core`, `ui`, `screenshare`, and `ml`.
- Added JitPack configuration, GitHub Actions CI/release/security/CodeQL workflows, Dependabot, `CODEOWNERS`, and `SECURITY.md`.
