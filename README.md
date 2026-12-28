# MedKit

An offline Russian-language household medication organizer for Android 8 and later. Track packages separately, record family intake, manage local reminders and maintain a shopping list. The app does not prescribe medicine or recommend doses.

## MVP 0.3.3 · Android 8.0+

[Download the test APK](https://github.com/Tunez666/MedKit/releases/tag/v0.3.3) · [Release notes](docs/release-0.3.3.md) · [Testing guide](docs/testing.md)

| Next dose | Medication details | Manual intake |
| --- | --- | --- |
| ![Dashboard](docs/screens/home-active.png) | ![Medication](docs/screens/detail.png) | ![Intake](docs/screens/manual.png) |

*Robolectric screenshots with synthetic data. Use the debug APK for testing only.*

## How it works

The app records an intake and its stock movements in one Room transaction. Repeated confirmations of the same event cannot debit stock twice. Undo restores the original packages, even when a dose spans several packages.

AlarmManager schedules reminders. WorkManager handles periodic checks. The app runs without the Android INTERNET permission.

## Try it

1. Add a medication and its first package. Expiration warnings are separate from stock accounting.
2. Create a reminder from the medication card. Long-press a scheduled intake to edit its recurring schedule.
3. Record an intake from a notification or enter its actual time manually. Undoing the entry restores the debited quantities to the original packages.

MedKit stores records locally and requires no account. Export a password-protected backup before changing devices. Android background restrictions can delay reminders. Use the built-in reminder test to check delivery on your device.

## Development

Use Android Studio compatible with Android Gradle Plugin 8.11.1, JDK 17, Android SDK Platform 36, Build Tools 35.0.0 and Platform Tools. Open the directory containing settings.gradle.kts. Set the Gradle JDK to 17, sync and select the app run configuration. Use a disposable device or emulator on API 26 or higher. Dependency downloads require a connection during initial development setup.

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
./gradlew processReleaseMainManifest lintDebug
```

Windows users can substitute gradlew.bat. A debug package is for testing only. Uninstalling an existing installation deletes private records. Back up before changing signing keys.

## Stack and documentation

Kotlin, Compose Material 3, Navigation Compose, Hilt, Room, Flow, DataStore, AlarmManager and WorkManager. Gradle wrapper and the version catalog pin build inputs.

* [Architecture](docs/architecture.md)
* [Database and ER diagram](docs/database.md)
* [Design system](docs/design-system.md)
* [Notifications](docs/notifications.md)
* [Backups](docs/backup.md)
* [Testing](docs/testing.md)
* [Implementation status and release checks](docs/implementation-status.md)
* [Roadmap](docs/roadmap.md)
