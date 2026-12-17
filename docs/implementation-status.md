# Implementation status

This branch is a pre-release build for evaluation. Do not rely on it as the sole reminder for essential medication. No store upload, release signing or merge has been performed.

## Implemented

* API 26 minimum, API 36 compile and target, Kotlin DSL and version catalog, Compose Material 3 themes, first-run DataStore preferences, five destinations and detail navigation.
* Room schema and upgrade path, medication and pack entry, expiry and opening limits, fractional units, stock adjustments, categories, locations, family profiles and archives.
* Daily, weekday, interval, finite, open-ended and manual courses. Snapshot history, explicit skip, reversal and manual re-entry. Transactional earliest-expiring allocation, package selection and shortfall records.
* Local alarm reconciliation, repeated notifications and actions, two channels, access diagnostics and periodic stock checks. Purchases never implicitly change stock.
* Password-protected local SAF archives, rollback validation, preferences, reset, privacy information and disabled Android cloud backup.

## Remaining release work

1. Run the entire device matrix in testing.md. Verify navigation state, keyboard, dialog scrolling, large text, tablet landscape, visual contrast and accessibility. Replace free text ISO date and time entry with localized pickers and inline field-specific errors. Current onboarding uses Material vector icons.
2. Validate real delivery and recovery on OEM devices. Clock changes recalculate future slots. The 31-day projection depends on subsequent app launches or periodic work. A long suspension can leave gaps. No reminder is guaranteed. Stock warnings are combined. Check exact alarm eligibility and RuStore notification requirements.
3. Improve schedule lifecycle UX. Completion and archival share an action, corrections require cancellation then re-entry, manual entries use the current time, and timing for past unrecorded doses is not reconstructed. Package metadata editing preserves quantities and movement history. Unit changes are blocked after creation.
4. Introduce paginated history, split the shared ViewModel and extract remaining display projections from Compose. Measure memory and responsiveness with large archives. Benchmark broadcast execution before broad distribution.
5. Exercise SAF on multiple providers including interrupted writes, device rotation, app death, cancellation and insufficient storage. The archive uses a whole-file limit of 8 MiB. Onboarding completion is local to the device. Database storage relies on Android sandboxing and device encryption. Confirm data deletion and restoration on hardware.
6. Review Russian copy and medical disclaimers. Prepare a public privacy policy matching the release binary, listing assets, support contacts, accessibility checks and signed release QA. Keep the release keystore outside Git, test upgrades, inspect the signed manifest and verify the current RuStore rules before submission.

## Initial verification before the UI refinement

Gradle 8.13, JDK 17, SDK 36 and Build Tools 35.0.0 ran testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, processReleaseMainManifest and lintDebug together successfully. The final run used the offline Gradle cache and locally downloaded Robolectric instrumented jars. Lint reported zero errors and 19 warnings about available updates and API-specific extraction rules.

All 14 JVM tests passed, including six Room tests, four arithmetic and calendar tests, archive encryption and tampering, two startup and alarm checks and one Compose journey on Robolectric. The journey skips onboarding, creates a medication and fractional pack, logs and cancels a manual intake and visits all tabs. The migration test constructs version 1 from exported SQL and verifies retained data after upgrading to version 2.

The debug APK signature verified with apksigner. Both the debug APK and release merged manifest omit INTERNET. WorkManager contributes ACCESS_NETWORK_STATE, WAKE_LOCK and FOREGROUND_SERVICE. No emulator or physical device was available. The separate instrumentation APK was built but connected tests, real notification delivery, performance profiling, release builds and RuStore submission were not run.

## UI refinement verification

The feature/ui-refinement branch keeps the database schema, dependencies, application ID, notification implementation and archive cipher unchanged. The new package metadata command validates the original record before updating its descriptive fields. The remaining app changes are confined to UI and resources.

The final offline Gradle run completed testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, processReleaseMainManifest and lintDebug successfully. All 20 JVM tests passed including seven ledger tests, five native graphics layout tests and the Compose journey covering manual intake, cancellation and password validation. Lint reported zero errors and 19 warnings about dependency versions and Android extraction rules. The APK signature matches the previous workspace debug package. INTERNET remains absent.

Robolectric produced 30 images covering five tabs and backup on two portrait phones, a landscape phone, a tablet and a compact 1.6 font scale configuration. Selected renders were visually reviewed. Real keyboard behavior, bottom-sheet gestures, device insets, TalkBack and the system document picker still need device acceptance. No emulator or physical device was connected.
