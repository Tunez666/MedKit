# Reminders

Alerts.sync serializes reconciliation within one process. It projects 31 calendar days and stores the next reminder per event. AlarmManager holds one pending broadcast for the earliest trigger. Exact access enables setExactAndAllowWhileIdle. Otherwise setAndAllowWhileIdle may be delayed. Device boot, time changes, timezone changes, package replacement and exact access grants trigger reconciliation. The local zone determines future wall times. Java time normalizes gaps and chooses the earlier offset in overlaps.

The receiver checks event state in Room before applying an action. Action identity includes the event UUID and command. Repeats and snooze use the configured minute interval until local midnight. The dose channel is high importance. A 12-hour periodic worker refreshes the projection and posts aggregate stock and expiry warnings. Channel sound belongs to Android settings.

Permission denial, disabled channels, Doze quotas, OEM power saving, force stop and exact access revocation can delay or suppress delivery. Diagnostics reports the persisted plan, not proof of OS scheduling or delivery. Test actions use a separate alarm. Notification contents may be visible on unlocked devices.

## 0.3.0 scheduling boundary

A schedule write generates slots inside its Room transaction using a fresh snapshot and the transaction start clock. This keeps a minute boundary during the write from skipping the first slot. Alerts.save serializes UI writes with receiver reconciliation. The UI awaits the scheduling attempt before closing. A scheduling error after commit leaves data intact and requests a unique repair job. A successful replacement uses the same pending broadcast without a cancellation gap. Android can still terminate the process between the database commit and alarm registration.

Private alarm_health preferences record the latest successful registration, requested trigger, actual scheduling mode, receiver entry, notification attempt and most recent error code and timestamp. They contain no event or person identifiers and are outside the archive. Compare times before opening the app if possible, since resume also reconciles. Alarm registration does not confirm delivery. Revoking exact access may kill the process and remove pending exact alarms until the next reconciliation.
