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
        val db = Room.inMemoryDatabaseBuilder(app, Cabinet::class.java).allowMainThreadQueries().build()
        try {
            val repo = Repository(db, Clock.systemUTC())
            val m = Medication(name = "M", dosageForm = "F", stockUnit = "U",
                lowStockThreshold = 0, createdAt = 1)
            repo.write {
                initialize("P")
                medication(m)
            }
            repo.write {
                schedule(MedicationSchedule(medicationId = m.id, profileId = state.profile.single().id,
                    quantity = 1000, unit = "U", recurrenceType = "DAILY", configuration = "",
                    startDate = now.toLocalDate().plusDays(1).toString(), active = true,
                    notifyUser = true, createdAt = stamp), listOf("10:00"))
            }
            repeat(2) { Alerts.sync(app, repo) }
            val alarm = Shadows.shadowOf(manager).scheduledAlarms
            assertEquals(1, alarm.count { it.operation?.savedIntentAction() == "tick" })
            assertEquals(2, app.getSystemService(NotificationManager::class.java)
                .notificationChannels.count { it.id in listOf("stock", "dose") })
        } finally {
            db.close()
        }
    }

    private fun android.app.PendingIntent.savedIntentAction() = Shadows.shadowOf(this).savedIntent.action
}
