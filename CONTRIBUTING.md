# Contributing to `chime-kit-android`

## Prerequisites
- **JDK 17**
- **Gradle `8.11.1`** (this repo does not yet commit a Gradle wrapper; run `gradle` directly or open in Android Studio)
- **Android SDK API 36** (`platforms;android-36`, `build-tools;36.0.0`)

## Branch & PR Workflow
1. Branch from `main` using a lowercase prefix and kebab-case slug (`feat/...`, `fix/...`, `refactor/...`, `docs/...`, `test/...`, `chore/...`).
2. Keep each PR focused on one coherent change.
3. Write atomic [Conventional Commits](https://www.conventionalcommits.org/) (`<type>(<optional-scope>): <summary>`). Keep the PR title in the same format (enforced by `.github/workflows/pr-quality.yml`).
4. Do not commit secrets, keystores, `.env*`, or `local.properties`.

## Local Checks
Run the same checks enforced by `.github/workflows/android-ci.yml`:

```bash
gradle :chime-kit:testDebugUnitTest :chime-kit-ui:testDebugUnitTest :chime-kit-ml:testDebugUnitTest
gradle :chime-kit:assembleRelease :chime-kit-ui:assembleRelease :chime-kit-screenshare:assembleRelease :chime-kit-ml:assembleRelease :sample:assembleDebug
gradle lintDebug --continue
```

## Versioning
Update `chimeKitVersion` (and `chimeKitVersionCode` for `:sample`) in `gradle.properties`. Do not hardcode versions in module `build.gradle.kts` files.

## Library Design Rules
- Keep AWS Chime SDK types out of public `:chime-kit` signatures and host-facing `:chime-kit-ml` factories.
- Do not add `amazon-chime-sdk-machine-learning` to `:chime-kit` or `FOREGROUND_SERVICE_MEDIA_PROJECTION` to `:chime-kit`'s manifest.
- Add JVM unit tests for new pure logic and state transitions.
- Document new public APIs in KDoc and `README.md`.
- Security vulnerabilities should be reported per [.github/SECURITY.md](.github/SECURITY.md).
