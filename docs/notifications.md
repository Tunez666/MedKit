# Reminders

Alerts.sync serializes reconciliation within one process. It projects 31 calendar days and stores the next reminder per event. AlarmManager holds one pending broadcast for the earliest trigger. Exact access enables setExactAndAllowWhileIdle. Otherwise setAndAllowWhileIdle may be delayed. Device boot, time changes, timezone changes, package replacement and exact access grants trigger reconciliation. The local zone determines future wall times. Java time normalizes gaps and chooses the earlier offset in overlaps.

The receiver checks event state in Room before applying an action. Action identity includes the event UUID and command. Repeats and snooze use the configured minute interval until local midnight. The dose channel is high importance. A 12-hour periodic worker refreshes the projection and posts aggregate stock and expiry warnings. Channel sound belongs to Android settings.

Permission denial, disabled channels, Doze quotas, OEM power saving, force stop and exact access revocation can delay or suppress delivery. Diagnostics reports the persisted plan, not proof of OS scheduling or delivery. Test actions use a separate alarm. Notification contents may be visible on unlocked devices.
