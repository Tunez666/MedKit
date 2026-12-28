# Verification

Run the following tasks with JDK 17. Robolectric uses Android 14 JVM artifacts from Maven Central. For connected tests start from fresh test app data and attach a disposable device. Never clear a real household database for a test.

```sh
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest processReleaseMainManifest
./gradlew connectedDebugAndroidTest
./gradlew lintDebug
```

Review app/build/reports/tests/testDebugUnitTest/index.html and the merged release manifest. Check the final signed APK permissions with aapt dump permissions.

## Manual acceptance matrix

1. On fresh install traverse all five pages, navigate back, deny permissions and finish. Relaunch into Home. Repeat with Skip and with tutorial replay.
2. In airplane mode add two packs, half units and separate locations. Search by ingredient. Restart and verify data. Remove a category and location without losing stock.
3. Enter a printed month ending in February, open at month end, test hour, day and month boundaries. Verify unknown opening lifetime warnings and successful accounting.
4. Create two profiles and overlapping daily, weekday, interval and as-needed courses. Pause, edit and archive. Compare registered history and stock movements before and after each operation.
5. Confirm from a notification and from the app concurrently. Verify a single debit, snooze identity, cancellation, insufficient stock warning, undo and an expired pack.
6. Reboot after scheduling. Test lock screen, battery saver, Doze, clock jump, DST, timezone changes, denied exact access, revoked notification permission and muted channels. Inspect diagnostics and compare actual delivery with stored times.
7. Mark a purchase complete. Ensure stock changes only after confirming the pack. Check deletion and clearing.
8. Export to a local provider. Test incorrect password, truncation, invalid schema, insufficient free space and successful restore on a fresh install. Check reminder recalculation. Delete a disposable dataset and confirm exports remain separate.
9. On phones and tablets test both orientations, dark, light and system themes, 200 percent font scale, TalkBack, keyboard and inset handling.
10. Exercise API 26, 31, 33 and 36 and representative OEM power managers. Benchmark cold start, large history, receiver runtime, archive memory use and scrolling in a release-like build.

## UI refinement regression matrix

LayoutTest uses native Robolectric graphics at API 34. It navigates to the five root destinations and backup, then writes PNGs into app/build/reports/screens. The dark phone and tablet use night resources. The large text test overrides Compose density with a 1.6 font scale. Renderings are inspection aids. There is no golden-image comparison and no OEM keyboard in these tests.

On hardware exercise every editor with Gboard or another installed keyboard, especially in landscape. Verify the last field, confirmation and close actions remain reachable. Test compact sheet taps and swipes, fast double taps, transient rotation during save, hardware Back and gesture navigation. Check the filter sheet with many places, long names and archived records. Review TalkBack focus order, 200 percent fonts and edge insets. Test SAF cancellation, rejected passwords, destructive prompts and rotation while a document picker is open.

## 0.3.0 device regression

Use disposable records. Upgrade in place after making an encrypted backup. Verify previous history and deleted categories. On a fresh install add a new category and storage place inline and check that all fields survive. Repeat with duplicate names, no stock, unknown expiry and an already opened pack. Correct opening details and inspect movements.

On a compact phone try gesture and three-button navigation with the keyboard open, including landscape and enlarged fonts. Check the header, last field and full submit button on medicine, pack and course editors. Tap submit twice. Confirm one save.

Create 30 tablets with valid expiry, schedule one tablet a few minutes ahead and record diagnostics. Repeat separately in the foreground, after Home, after swiping from recents, locked, under battery saver, after reboot and unlock, and without exact access. Also change zone and clock and deny then restore notification access. Compare receiver and post times with the observed notification. Avoid opening the activity until the trigger has passed. Force stop is a distinct negative control requiring manual relaunch.

Snooze once. Confirm from the notification and race a second confirmation in the UI. Expect one taken event, one debit and 29 tablets. Undo once for 30 and one linked compensation. Repeat with fractional amounts, multiple deadlines, unknown opening life, expired packs and insufficient stock.

## 0.3.1 device checks (historical, superseded for expiry)

1. Use a disposable medicine with 15 sealed capsules and no printed date. Expect a warning and 15 available. Record one twice for the same event, check 14 and one USE, then undo for 15. Add dated stock and repeat across a pack boundary. Verify FEFO and each restored package ID.
2. With only expired stock, normal confirmation must not debit. In a separate event select the expired pack, try saving without confirmation, then confirm only a previously recorded test intake. Verify the debit and undo. Never use real medication for testing.
3. Record diagnostics before leaving the app. Check notification and dose channel access, exact alarms, battery saver, background limits and last registered alarm. Schedule a 60-second test, press Home, lock the device and wait without reopening. Repeat with a real test course, independently of the test alarm. Note the clock when the alert becomes visible.
4. Compare dose alarm entry, recovery and post attempt with the intended time. A receiver call from the test or reboot is not a dose alarm. Repeat with exact access off, muted channel then re-enabled, removal from recents, battery saver, reboot and unlock, and course edit and archival. Check the original alert is gone. Force stop is a separate control. Record Android version and device model, omitting personal data.

## 0.3.2 final device regression

Use synthetic records only. Upgrade in place from 0.3.1 and compare history and balances. Repeat with a fresh install. Check separate permission steps, skip, back, decline, grant and replay. On API 26–30 expect no runtime request, on API 31–32 only exact access, on API 33+ both where missing. Return from Settings and verify the actual current status.

Record 15 units and confirm a single unit twice for the same event. Expect 14 and one debit, then 15 after undo. Repeat separately for undated, expired and opened packs with unspecified lifetime. Verify warnings remain independent of balances. Check manual choice, mixed-pack allocation, shortage and disposal. Recheck the same event through notification actions.

In the release variant open the reminder settings. Verify channels, battery limits, collapsed technical details and updated status after changing access. Run the 60-second test while locked and verify unchanged intake history and stock. Then test a scheduled reminder with the UI closed, after reboot, with battery saver and without exact access.

## 0.3.3 closed-test matrix

Use synthetic records and an encrypted backup. Keep the 0.3.2 installation in place. Record package totals, a past manual intake, a scheduled event, history, a family profile, purchases and reminder settings. Upgrade with the same signing identity. Verify each value before making changes, reopen the app, export and restore to a disposable database. Do not uninstall or clear real app data to resolve a signature conflict.

1. On fresh install and tutorial replay check both permission pages. Test grant, decline, skip, return from system settings and pre-granted access. The primary button requests only missing access. Check API 26, 31, 33 and 36.
2. On Home confirm that the next intake precedes all five metrics. Try empty stock, stock without a course, and an active course. Check portrait, landscape, large font and both themes.
3. Create two medicines and open the second detail. Start both editors there and verify medicine selection, profile choice and return after saving. Check archived detail has neither shortcut. Verify daily, Mon/Wed/Fri, every three days and as-needed labels, sorted times and pause state.
4. Change the selected day. Use the separate return-to-today action. Log one unit from yesterday starting at ten. Verify nine, yesterday's actual time, a current movement timestamp and no change to pending events. Retry and undo for ten. Try future input, clock changes, DST transitions and manual package choice.
5. Repeat the lock-screen and reboot checks from 0.3.2. Test the 60-second command separately from a scheduled event. Confirm from a notification and verify exactly one debit.
