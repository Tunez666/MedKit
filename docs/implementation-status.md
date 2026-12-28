# Implementation status

This branch is a pre-release build for evaluation. Do not rely on it as the sole reminder for essential medication. No store upload, release signing or merge has been performed.

## Implemented

* API 26 minimum, API 36 compile and target, Kotlin DSL and version catalog, Compose Material 3 themes, first-run DataStore preferences, five destinations and detail navigation.
* Room schema and upgrade path, medication and pack entry, expiry and opening limits, fractional units, stock adjustments, categories, locations, family profiles and archives.
* Daily, weekday, interval, finite, open-ended and manual courses. Snapshot history, explicit skip, reversal and manual re-entry. Transactional earliest-expiring allocation, package selection and shortfall records.
* Local alarm reconciliation, repeated notifications and actions, two channels, access diagnostics and periodic stock checks. Purchases never implicitly change stock.
* Password-protected local SAF archives, rollback validation, preferences, reset, privacy information and disabled Android cloud backup.

## Remaining release work

1. Run the entire device matrix in testing.md. Verify navigation state, keyboard, dialog scrolling, large text, tablet landscape, visual contrast and accessibility. Verify calendar, time, expiry precision and field validation on real devices. Current onboarding uses Material vector icons.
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

## 0.3.0 changes

Room stays at version 2. The archive format and application ID are unchanged. New databases receive five editable categories. Existing records are left in place. Medicine creation can commit the first physical pack and its ADD movement together or deliberately omit stock. Category and location creation commits independently so cancelling the outer editor keeps the newly created reference. Existing units stay locked, including for medicines without history.

The previous write callback could close the editor before scheduling started. Replacement cancelled the old alarm first. Future slots were generated using a second clock reading. The new path addresses these risks. The cause of the reported late notification cannot be established retrospectively without device traces. See notifications.md for the recovery window and testing.md for device acceptance.

Complex editors use navigation destinations with a fixed footer. Dates and times use selection controls. Stock totals distinguish physically present units from automatic allocation. Opened packs can be corrected without rewriting movements. The first three grouped dashboard warnings expand inline.

### Verification for 0.3.0

The final offline Gradle run passed testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, processReleaseMainManifest and lintDebug. All 27 JVM tests passed with no skips. Lint reported zero errors and 34 warnings covering dependency updates, extraction rules, unused resources, KTX suggestions, composable naming and collection state. The times editor replaces the list on each change. The APK signature matches the previous workspace debug build. Neither the APK nor the release merged manifest declares INTERNET.

The Compose journey waits for the selected category menu value after the sheet closes. An earlier assertion matched the editable text while the asynchronous save was still in progress. The test also dispatches synthetic IME insets. Five Robolectric native graphics configurations exercise the editor footer. Screens from these runs omit actual OEM system UI.

An injected clock advances from 13:34 to 13:35. The test checks AlarmManager registration, dispatches tick and the notification action through Alerts.sync, verifies a single debit after duplicate submission and restores 30 units on undo. Another test invokes the injected receiver directly without an activity. These are simulations. No emulator, connected test run, real clock delivery or physical upgrade was available. Validate those separately before release.

## 0.3.1 stock and delivery fixes

Room remains at schema 2. Undated packs now contribute to the automatic balance after dated stock. Unknown opening lifetime still blocks automatic use. Manual recording of a past intake from an expired pack requires explicit selection and a separate confirmation. The transaction verifies the quantity and expiry, preserving the original per-pack compensation path. Existing shortfall records are not changed retroactively.

Alarm reconciliation now advances repeats only for accepted posts and schedules one background recovery check for the nearest alarm. Diagnostics shows power status, a distinct dose alarm timestamp, test target and recovery runs. A generic public version enables redacted lock-screen display when allowed. Review notification privacy settings on shared devices. The exact cause of the reported device delay is unconfirmed. Follow the 0.3.1 device checks in testing.md. No network service, analytics, new dependencies or schema changes were added.

The final offline build passed testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, processReleaseMainManifest and lintDebug. All 31 JVM tests passed including Room rollback, exact pack reversal, undated fallback, explicit expired debit, bounded recurrence, simulated reboot, recovery work registration and cancellation, blocked posting and redaction. Lint reported zero errors and 35 warnings. The debug certificate matches the previous workspace build. INTERNET is absent from the debug APK and release merged manifest. No connected tests or physical background delivery trials were run.

## 0.3.2 final usability fixes

Version code 5 keeps Room schema 2, historical records, existing alarm scheduling and recovery jobs. The About page reads the build version. The 0.3.1 stock restrictions described in earlier sections are superseded. Stock is now the sum of positive quantities in sealed and open packs. No date or opening metadata blocks a debit. Warnings remain visible and independent. Manual choice limits the debit to that pack. Automatic order is specified in database.md. No historical shortfall is replayed.

The optional notification and exact-alarm steps are separate. Existing users can replay the tutorial from About. The reminder settings page remains in the main source set, with expandable local technical details. Its 60-second alarm uses the existing test command. Checks of synthetic records cover mixed packages, unknown lifetime after opening, expired stock through manual and notification paths, warning retention, undo, genuine shortages, duplicate submission and continued navigation with both permissions denied.

The owner reported successful device delivery for 0.3.1. Recheck 0.3.2 on devices before release. This environment has no connected phone or emulator. System permission prompts, returning from OEM settings, Doze delivery and upgrades remain device checks.

Final offline Gradle verification passed testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, processReleaseMainManifest, lintDebug and assembleRelease. All 34 JVM tests passed without skips. Android Lint reported zero errors and 35 warnings. The debug certificate matches the workspace 0.3.1 APK. Both APKs omit INTERNET. Static inspection of the unsigned release confirmed the reminder settings title, diagnostic code and build version. The release APK requires signing before installation.

## 0.3.3 closed-test candidate

Version code 6 retains Room schema 2 and the backup format. The dashboard prioritizes the next dose. Schedule cards describe recurrence, and the calendar separates navigation to today from the selected date. Permission steps prioritize granting access while allowing users to continue. Active medication details launch the existing schedule and intake editors with a preselected medication.

Manual intake records use the selected local minute for actualAt. Creation and movement timestamps still record entry time. Future entries are rejected. No prior history is rewritten. Synthetic tests cover independent scheduled events, duplicate submission, debit and reversal (10 → 9 → 10), and reopening persisted data.

Offline Gradle verification passed debug and unsigned release assembly, debug instrumentation APK compilation, release manifest processing, lintDebug (0 errors, 17 warnings) and all 37 JVM tests. Robolectric generated 42 screenshots. Compare these with hardware before distribution. The 0.3.2 schema and debug signing certificate match. An in-place device upgrade, OS permission dialogs, keyboard and system insets, and locked-screen delivery still require hardware verification.
