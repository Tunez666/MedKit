package com.tunez.medkit

import android.app.AlarmManager
import android.app.NotificationManager
import android.os.Looper
import androidx.room.Room
import com.tunez.medkit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmokeTest {
    @Test
    fun receiverInjectsWithoutActivity() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val receiver = ReminderReceiver()
        receiver.onReceive(app, android.content.Intent("test"))
        assertNotNull(receiver.repo)
        val manager = app.getSystemService(NotificationManager::class.java)
        val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
        while (manager.activeNotifications.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10)
        }
        assertTrue(manager.activeNotifications.any { it.tag == Alerts.DOSE })
        val trace = app.getSharedPreferences("alarm_health", 0)
        assertTrue(trace.contains("received") && trace.contains("attempt"))
    }

    @Test
    fun launchActivity() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertTrue(controller.get().window.decorView.isShown)
        controller.pause().stop().destroy()
    }

    @Test
    fun repeatedReconciliationUsesOneAlarm() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(AlarmManager::class.java)
        val db =
            Room.inMemoryDatabaseBuilder(app, Cabinet::class.java).allowMainThreadQueries().build()
        try {
            val repo = Repository(db, Clock.systemUTC())
            val m =
                Medication(
                    name = "M",
                    dosageForm = "F",
                    stockUnit = "U",
                    lowStockThreshold = 0,
                    createdAt = 1,
                )
            repo.write {
                initialize("P")
                medication(m)
            }
            repo.write {
                schedule(
                    MedicationSchedule(
                        medicationId = m.id,
                        profileId = state.profile.single().id,
                        quantity = 1000,
                        unit = "U",
                        recurrenceType = "DAILY",
                        configuration = "",
                        startDate = now.toLocalDate().plusDays(1).toString(),
                        active = true,
                        notifyUser = true,
                        createdAt = stamp,
                    ),
                    listOf("10:00"),
                )
            }
            repeat(2) { Alerts.sync(app, repo) }
            Alerts.alarm(app, null)
            Alerts.sync(app, repo, android.content.Intent.ACTION_BOOT_COMPLETED)
            val alarm = Shadows.shadowOf(manager).scheduledAlarms
            assertEquals(1, alarm.count { it.operation?.savedIntentAction() == "tick" })
            val work = androidx.work.WorkManager.getInstance(app)
            fun pendingChecks() =
                work
                    .getWorkInfosForUniqueWork("dose-recovery")
                    .get(5, java.util.concurrent.TimeUnit.SECONDS)
                    .count { !it.state.isFinished }
            assertEquals(1, pendingChecks())
            assertTrue(Alerts.save(app, repo) { stop(state.medicationSchedule.single(), true) })
            assertEquals(0, pendingChecks())
            assertTrue(
                Shadows.shadowOf(manager).scheduledAlarms.none {
                    it.operation?.savedIntentAction() == "tick"
                }
            )
            assertEquals(
                2,
                app.getSystemService(NotificationManager::class.java).notificationChannels.count {
                    it.id in listOf("stock", "dose")
                },
            )
        } finally {
            db.close()
        }
    }

    private fun android.app.PendingIntent.savedIntentAction() =
        Shadows.shadowOf(this).savedIntent.action

    @Test
    fun dueAlarmAndActionWithoutActivity() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(AlarmManager::class.java)
        val db =
            Room.inMemoryDatabaseBuilder(app, Cabinet::class.java).allowMainThreadQueries().build()
        try {
            val start = LocalDate.of(2030, 5, 8).atTime(13, 34).atZone(ZoneId.systemDefault())
            val repo = Repository(db, Clock.fixed(start.toInstant(), start.zone))
            val m =
                Medication(
                    name = "Test",
                    dosageForm = "Tablet",
                    stockUnit = "u",
                    lowStockThreshold = 0,
                    createdAt = 1,
                )
            repo.write { initializeDevice(app) }
            val categories = db.ledger().category()
            assertEquals(5, categories.size)
            repo.write { category(categories.first(), true) }
            repo.write { initializeDevice(app) }
            assertEquals(4, db.ledger().category().size)
            repo.write {
                createMedication(
                    m,
                    MedicationPackage(
                        medicationId = m.id,
                        initialQuantity = 30000,
                        remainingQuantity = 30000,
                        expirationDate = "2029-12",
                        expirationPrecision = "MONTH",
                        status = "SEALED",
                        createdAt = stamp,
                    ),
                )
            }
            org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
            assertTrue(
                Alerts.save(app, repo) {
                    schedule(
                        MedicationSchedule(
                            medicationId = m.id,
                            profileId = state.profile.single().id,
                            quantity = 1000,
                            unit = "u",
                            recurrenceType = "DAILY",
                            configuration = "",
                            startDate = start.toLocalDate().toString(),
                            active = true,
                            notifyUser = true,
                            createdAt = stamp,
                        ),
                        listOf("13:35"),
                    )
                }
            )
            val trace = app.getSharedPreferences("alarm_health", 0)
            assertEquals("approx", trace.getString("mode", null))
            org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
            Alerts.sync(
                app,
                repo,
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            )
            assertEquals("exact", trace.getString("mode", null))
            val tick =
                Shadows.shadowOf(manager).scheduledAlarms.single {
                    it.operation?.savedIntentAction() == "tick"
                }
            assertEquals(start.plusMinutes(1).toInstant().toEpochMilli(), tick.triggerAtMs)
            val beforeTest = db.ledger().snapshot()
            Alerts.sync(app, repo, "test")
            assertEquals(beforeTest, db.ledger().snapshot())
            val due = Repository(db, Clock.fixed(start.plusMinutes(1).toInstant(), start.zone))
            Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            Alerts.sync(app, due, "tick")
            assertEquals(
                tick.triggerAtMs,
                db.ledger().intakeEvent().mapNotNull { it.reminderAt }.min(),
            )
            Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            repeat(2) { Alerts.sync(app, due, "tick") }
            val event = db.ledger().intakeEvent().minBy { it.scheduledAt!! }
            val nm = app.getSystemService(NotificationManager::class.java)
            val n = nm.activeNotifications.single { it.tag == event.id }
            val public = requireNotNull(n.notification.publicVersion)
            assertEquals(
                app.getString(R.string.private_reminder),
                public.extras.getCharSequence(android.app.Notification.EXTRA_TEXT),
            )
            assertTrue(public.actions.isNullOrEmpty())
            val action = Shadows.shadowOf(n.notification.actions.first().actionIntent).savedIntent
            assertEquals("TAKEN", action.action)
            assertEquals(event.id, action.data?.lastPathSegment)
            repeat(2) { Alerts.sync(app, due, action.action!!, action.data?.lastPathSegment) }
            val state = db.ledger().snapshot()
            assertEquals(29000L, state.medicationPackage.single().remainingQuantity)
            assertEquals(
                -1000L,
                state.stockMovement.single { it.intakeEventId == event.id }.quantityDelta,
            )
            due.write { undo(state.intakeEvent.single { it.status == "TAKEN" }) }
            assertEquals(30000L, db.ledger().medicationPackage().single().remainingQuantity)
            assertEquals(1, db.ledger().stockMovement().count { it.movementType == "UNDO" })
            assertFalse(trace.all.toString().contains(m.name))
        } finally {
            db.close()
        }
    }
}
