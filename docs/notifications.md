# Reminders

Alerts.sync serializes reconciliation within one process. It projects 31 calendar days and stores the next reminder per event. AlarmManager holds one pending broadcast for the earliest trigger. Exact access enables setExactAndAllowWhileIdle. Otherwise setAndAllowWhileIdle may be delayed. Device boot, time changes, timezone changes, package replacement and exact access grants trigger reconciliation. The local zone determines future wall times. Java time normalizes gaps and chooses the earlier offset in overlaps.

The receiver checks event state in Room before applying an action. Action identity includes the event UUID and command. Repeats and snooze use the configured minute interval until local midnight. The dose channel is high importance. A 12-hour periodic worker refreshes the projection and posts aggregate stock and expiry warnings. Channel sound belongs to Android settings.

Permission denial, disabled channels, Doze quotas, OEM power saving, force stop and exact access revocation can delay or suppress delivery. Diagnostics reports the persisted plan, not proof of OS scheduling or delivery. Test actions use a separate alarm. Notification contents may be visible on unlocked devices.

## 0.3.0 scheduling boundary

A schedule write generates slots inside its Room transaction using a fresh snapshot and the transaction start clock. This keeps a minute boundary during the write from skipping the first slot. Alerts.save serializes UI writes with receiver reconciliation. The UI awaits the scheduling attempt before closing. A scheduling error after commit leaves data intact and requests a unique repair job. A successful replacement uses the same pending broadcast without a cancellation gap. Android can still terminate the process between the database commit and alarm registration.

Private alarm_health preferences record the latest successful registration, requested trigger, actual scheduling mode, receiver entry, notification attempt and most recent error code and timestamp. They contain no event or person identifiers and are outside the archive. Compare times before opening the app if possible, since resume also reconciles. Alarm registration does not confirm delivery. Revoking exact access may kill the process and remove pending exact alarms until the next reconciliation.

## 0.3.1 background delivery

The alarm remains the primary trigger. Notification permission and exact alarm access are independent. The dose receiver and a unique one-time WorkManager recovery request share the same synchronized Room reconciliation. The recovery request is replaced for the next trigger plus two minutes or cancelled when no reminder remains. It can run later under Doze, quota or vendor restrictions. The periodic stock audit remains independent. No worker promises minute-level timing.

Previously a due event advanced to the next repeat before posting. The repeat now advances after NotificationManager accepts the call. A blocked post leaves the event due. The next alarm retries after 15 minutes or at an earlier future event. Reconciliation following a permission change can retry immediately. The notification tag remains the event UUID. A process death between posting and writing the repeat can cause another alert with the same tag.

Secret visibility previously suppressed the entire lock-screen notification. Private visibility now provides a generic public version without dose details or actions. Android controls whether private content, redacted content or nothing appears. Choose hidden sensitive content in system settings for shared devices.

Diagnostics distinguishes receiver entry, dose alarm entry, recovery worker and post attempt. Test alarms use a separate PendingIntent and the same channel. A test target records a request, not observed delivery. A blocked channel, battery saving, lack of exact access and background restrictions can coexist.

## 0.3.2 access and diagnostics

The five-page tutorial separates notification permission from exact alarms. Both are optional. Android 13 and newer can show the notification runtime prompt. Exact access uses the system settings page from Android 12 when needed. Resume triggers a new status check. No battery exemption request is made.

The reminder settings page is part of the main source set in every build. It keeps delivery controls visible and folds local technical timestamps into a disclosure. The 60-second test shares the alarm scheduler and dose channel but has its own PendingIntent and exits before intake reconciliation. Existing alarm and recovery timing are unchanged.
