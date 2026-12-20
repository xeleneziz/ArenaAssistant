# Arena Assistant — project context

**Current release:** 0.1
**Android application ID:** `com.arena.assistant`
**Working branch:** `arena/0e87c851-arenaassistant`
**Last updated:** 2026-12-20

## Product scope

Standalone Russian-language Android companion with a floating overlay, locally stored match statistics, and general tactical tips. It must not modify the original game's APK or claim to read game state. Target device is HONOR X9c Smart / Android 15; portrait layout; target SDK 35, min SDK 26, JDK 17.

## Implemented in the repository

- Kotlin Android application with Gradle Kotlin DSL, Gradle Wrapper, Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin Android plugin 2.0.21, compile/target SDK 35, min SDK 26, Java/Kotlin bytecode target 17.
- Dark Russian UI locked to portrait orientation, with home, settings, and statistics screens; vector robot launcher art.
- Main screen for overlay permission, start/stop, app status, and quick stats.
- `OverlayService` using `WindowManager` and `TYPE_APPLICATION_OVERLAY`. It shows a movable, position-persistent bubble and an expandable panel; size and opacity are adjustable and stored locally.
- Foreground-service notification with Android 14+ `specialUse` service type and declared special-use subtype.
- Manual match recording (win/loss and signed trophy delta), local history, win rate, and confirmed reset using `SharedPreferences`. Invalid trophy input is validated without closing the dialog. Session duration refreshes while the statistics screen is visible; the selected screen survives activity recreation, and system Back returns to the home screen.
- Honest v0.1 limitation: match results are entered by the user; no OCR, screen capture, game integration, or game APK modification.
- GitHub Actions workflow builds a debug APK on pushes to the current working branch, pull requests targeting `main`, and manual `workflow_dispatch`; it installs JDK 17 and Android SDK 35 components and uploads the APK as a 14-day artifact. Actions are pinned to current major lines (checkout v7, setup-java v6, setup-android v4.0.4, upload-artifact v7) compatible with GitHub's Node 24 runner.

## Build

```sh
./gradlew --no-daemon assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Environment verification status

- Gradle wrapper scripts, wrapper properties, and `gradle-wrapper.jar` are present; Linux `gradlew` file mode is executable (`100755` in the working tree).
- Manifest XML parses successfully. Static assertions confirm `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `specialUse`, and the required subtype property.
- Workflow YAML parses successfully; checks confirm the current-branch push trigger, PR-to-main trigger, manual trigger, JDK 17 setup, SDK/build-tools 35 installation, and APK artifact upload.
- Compatibility configuration was checked: AGP 8.7.3 pairs with Gradle 8.9 and JDK 17; Kotlin plugin is 2.0.21 with JVM target 17.
- Linux wrapper script has mode `755`; `gradle-wrapper.jar` is a valid ZIP/JAR with `GradleWrapperMain`.
- `git diff --check` passes.
- No system JDK or Android `sdkmanager` is preinstalled. For the requested isolated check, a Temurin 17.0.9 Java runtime was installed under `/tmp` from PyPI (`jdk4py`; this package provides a runtime, not a full compiler JDK). `./gradlew --no-daemon assembleDebug` was attempted with it but stopped before Gradle configuration: the wrapper could not fetch Gradle 8.9 from `services.gradle.org` because the sandbox network rejected the TLS connection. No local APK was produced.
- The first GitHub Actions attempt installed JDK 17 but failed during `Set up Android SDK`; the later steps were skipped. The runner annotations reported the legacy Node 20 action lines were being forced onto Node 24, so the workflow actions were upgraded to Node 24-compatible releases.
- The follow-up PR CI run **passed** all steps: JDK 17 setup, Android SDK setup, SDK/build-tools 35 install, `assembleDebug`, and artifact upload. Run: [50612278202](https://github.com/xeleneziz/ArenaAssistant/actions/runs/50612278202). Artifact `arena-assistant-debug-apk` is present (837,879 bytes; expires 2027-01-03). This is a successful GitHub CI APK build; the local sandbox still cannot fetch the Gradle distribution, so a local build was not completed.

## Follow-up

1. Check GitHub Actions build result and download/install the uploaded debug APK on the target HONOR device.
2. Exercise overlay permission flow, foreground notification, drag bounds/position persistence, settings, manual match entry, and stop/restart on Android 15 / HONOR battery-management settings.
3. Add automated tests and signed release packaging only after debug APK validation.
