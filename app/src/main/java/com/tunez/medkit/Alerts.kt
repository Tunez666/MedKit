package com.tunez.medkit

import android.app.*
import android.content.*
import android.os.*
import android.provider.Settings
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.stringResource as str
import androidx.core.net.toUri
import androidx.navigation.compose.*
import androidx.work.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import dagger.hilt.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.*
import javax.inject.Inject
import kotlinx.coroutines.*

private fun Context.trace() = getSharedPreferences("alarm_health", Context.MODE_PRIVATE)

object Alerts {
    private fun error(c: Context, code: String) {
        c.trace()
            .edit()
            .putString("error", code)
            .putLong("errorTime", System.currentTimeMillis())
            .apply()
    }

    @Synchronized
    fun save(c: Context, repo: Repository, action: Changes.() -> Unit): Boolean {
        repo.write(action)
        return reconcile(c, repo)
    }

    fun reconcile(c: Context, repo: Repository): Boolean =
        try {
            sync(c, repo)
            true
        } catch (_: Exception) {
            error(c, "plan")
            repair(c)
            false
        }

    private fun repair(c: Context) {
        runCatching {
            WorkManager.getInstance(c)
                .enqueueUniqueWork(
                    "repair",
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequest.Builder(Audit::class.java).build(),
                )
        }
    }

    fun receiverFailure(c: Context) {
        error(c, "receiver")
        repair(c)
    }

    fun notificationsAllowed(c: Context) =
        c.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED)

    fun enabled(c: Context): Boolean {
        val manager = c.getSystemService(NotificationManager::class.java)
        return notificationsAllowed(c) &&
            manager.getNotificationChannel(DOSE)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    const val DOSE = "dose"
    const val STOCK = "stock"

    fun exact(c: Context) =
        Build.VERSION.SDK_INT < 31 ||
            c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun channels(c: Context) {
        c.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(
                listOf(
                    NotificationChannel(
                        DOSE,
                        c.getString(R.string.dose),
                        NotificationManager.IMPORTANCE_HIGH,
                    ),
                    NotificationChannel(
                        STOCK,
                        c.getString(R.string.stock),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            )
    }

    private fun intent(c: Context, command: String, id: String = "") =
        PendingIntent.getBroadcast(
            c,
            0,
            Intent(c, ReminderReceiver::class.java)
                .setAction(command)
                .setData(("medkit://event/" + id).toUri()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun alarm(c: Context, whenAt: Long?, command: String = "tick") {
        val manager = c.getSystemService(AlarmManager::class.java)
        val pending = intent(c, command)
        val trace = c.trace()
        if (whenAt == null) {
            manager.cancel(pending)
            if (command == "tick") trace.edit().remove("next").remove("mode").apply()
            return
        }
        // AlarmManager replaces the matching PendingIntent atomically.
        var precise = exact(c)
        try {
            if (precise)
                try {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
                } catch (_: SecurityException) {
                    precise = false
                    error(c, "denied")
                }
            if (!precise) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            if (command == "test") trace.edit().putLong("testTarget", whenAt).apply()
            if (command == "tick")
                trace
                    .edit()
                    .putLong("planned", System.currentTimeMillis())
                    .putLong("next", whenAt)
                    .putString("mode", if (precise) "exact" else "approx")
                    .apply()
        } catch (e: Exception) {
            error(c, "plan")
            if (command == "tick") {
                trace.edit().remove("next").remove("mode").apply()
                throw e
            }
        }
    }

    // A best-effort recovery path for delayed or lost broadcasts. Never posts directly.
    private fun recovery(c: Context, target: Long?, now: Long) {
        runCatching {
                val work = WorkManager.getInstance(c)
                if (target == null) work.cancelUniqueWork("dose-recovery")
                else
                    work.enqueueUniqueWork(
                        "dose-recovery",
                        ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequest.Builder(Recovery::class.java)
                            .setInitialDelay(
                                (target - now).coerceAtLeast(0) + 120000,
                                java.util.concurrent.TimeUnit.MILLISECONDS,
                            )
                            .build(),
                    )
            }
            .onFailure { error(c, "recovery") }
    }

    fun show(
        c: Context,
        message: String,
        event: IntakeEvent? = null,
        channel: String = DOSE,
        tag: String = channel,
    ): Boolean {
        channels(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        c.trace().edit().putLong("attempt", System.currentTimeMillis()).apply()
        if (
            !nm.areNotificationsEnabled() ||
                nm.getNotificationChannel(channel)?.importance ==
                    NotificationManager.IMPORTANCE_NONE ||
                (Build.VERSION.SDK_INT >= 33 &&
                    c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED)
        ) {
            error(c, "blocked")
            return false
        }
        val builder =
            Notification.Builder(c, channel)
                .setSmallIcon(R.drawable.kit)
                .setContentTitle(c.getString(R.string.app_name))
                .setContentText(message)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    Notification.Builder(c, channel)
                        .setSmallIcon(R.drawable.kit)
                        .setContentTitle(c.getString(R.string.app_name))
                        .setContentText(c.getString(R.string.private_reminder))
                        .build()
                )
                .setContentIntent(
                    PendingIntent.getActivity(
                        c,
                        0,
                        Intent(c, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    )
                )
        if (event != null)
            for ((cmd, label) in
                listOf(
                    "TAKEN" to R.string.taken,
                    "later" to R.string.later,
                    "SKIP" to R.string.skip,
                )) builder.addAction(
                Notification.Action.Builder(
                        null as android.graphics.drawable.Icon?,
                        c.getString(label),
                        intent(c, cmd, event.id),
                    )
                    .build()
            )
        try {
            nm.notify(event?.id ?: tag, 1, builder.build())
            return true
        } catch (_: RuntimeException) {
            error(c, "send")
            return false
        }
    }

    @Synchronized
    fun sync(
        c: Context,
        repo: Repository,
        command: String = "",
        id: String? = null,
        check: Boolean = false,
    ) {
        channels(c)
        if (command == "test") {
            show(c, c.getString(R.string.test))
            return
        }
        repo.write {
            initializeDevice(c)
            refresh(
                command == Intent.ACTION_TIMEZONE_CHANGED || command == Intent.ACTION_TIME_CHANGED
            )
            state.intakeEvent
                .find {
                    it.id == id &&
                        it.status == "WAIT" &&
                        (it.scheduledAt ?: Long.MAX_VALUE) <= stamp
                }
                ?.let {
                    when (command) {
                        "later" -> defer(it)
                        "TAKEN",
                        "SKIP" -> intake(it, command)
                    }
                }
        }
        val nm = c.getSystemService(NotificationManager::class.java)
        val time = repo.now()
        val data = repo.database.ledger().snapshot()
        val pending = data.intakeEvent.filter { it.status == "WAIT" && it.reminderAt != null }
        val ids = pending.map { it.id }.toSet()
        nm.activeNotifications.forEach {
            if (it.tag == id || it.tag?.length == 36 && it.tag !in ids) nm.cancel(it.tag, it.id)
        }
        if (data.intakeEvent.any { it.id == id && it.shortfall })
            show(c, c.getString(R.string.shortage), channel = STOCK, tag = "short")
        val due = pending.filter { it.reminderAt!! <= time.toInstant().toEpochMilli() }
        if (due.isNotEmpty()) {
            val posted =
                due.filter {
                    show(
                        c,
                        it.medicationNameSnapshot +
                            " · " +
                            it.profileNameSnapshot +
                            " · " +
                            it.quantity.display() +
                            " " +
                            it.unit,
                        it,
                    )
                }
            if (posted.isNotEmpty())
                repo.write {
                    posted.forEach { e -> state.intakeEvent.find { it == e }?.let { defer(it) } }
                }
        }
        val stamp = time.toInstant().toEpochMilli()
        // Preserve failed events as due for permission recovery without a tight alarm loop.
        val next =
            repo.database
                .ledger()
                .intakeEvent()
                .mapNotNull { it.reminderAt }
                .minOfOrNull { if (it <= stamp) stamp + 900000L else it }
        recovery(c, next, stamp)
        alarm(c, next)
        if (check) {
            val days = data.preferencesRow.single().warningDays
            val warnings =
                data.medication
                    .filter { it.archivedAt == null }
                    .count { m ->
                        data.packs(m).physical() <= m.lowStockThreshold ||
                            data.packs(m).any { it.needsReview(time.plusDays(days)) }
                    }
            if (warnings > 0) show(c, c.getString(R.string.review, warnings), channel = STOCK)
            else nm.cancel(STOCK, 1)
        }
    }
}

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: Repository

    override fun onReceive(context: Context, intent: Intent) {
        val received = System.currentTimeMillis()
        context
            .trace()
            .edit()
            .putLong("received", received)
            .apply {
                if (intent.action == "tick") putLong("tick", received)
                if (intent.action == "test") remove("testTarget")
            }
            .apply()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Alerts.sync(
                    context.applicationContext,
                    repo,
                    intent.action.orEmpty(),
                    intent.data?.lastPathSegment,
                )
            } catch (_: Exception) {
                Alerts.receiverFailure(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerDependencies {
    fun repository(): Repository
}

class Recovery(c: Context, params: WorkerParameters) : Worker(c, params) {
    override fun doWork(): Result {
        val c = applicationContext
        c.trace().edit().putLong("recovery", System.currentTimeMillis()).apply()
        return try {
            val repo =
                EntryPointAccessors.fromApplication(c, WorkerDependencies::class.java).repository()
            Alerts.sync(c, repo)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

class Audit(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val repo =
            EntryPointAccessors.fromApplication(applicationContext, WorkerDependencies::class.java)
                .repository()
        return try {
            Alerts.sync(applicationContext, repo, check = true)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

@Composable
fun Diagnostics(d: Snapshot) {
    val c = owner()
    val nm = c.getSystemService(NotificationManager::class.java)
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val version = accessVersion(c)
    var permissionRefresh by remember { mutableIntStateOf(0) }
    key(version, permissionRefresh) {
        val yes = str(R.string.enabled)
        val no = str(R.string.disabled)
        Text(str(R.string.notifications) + " · " + if (Alerts.notificationsAllowed(c)) yes else no)
        if (!Alerts.enabled(c)) Status(str(R.string.no_notifications))
        Permission { permissionRefresh++ }
        Link(str(R.string.notification_settings)) {
            c.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            )
        }
        ExactAccess()
        nm.notificationChannels.forEach { ch ->
            if (ch.importance == 0) Hint(str(R.string.channel_off))
            Link(ch.name.toString() + " · " + if (ch.importance == 0) no else yes) {
                c.startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ch.id)
                )
            }
        }
        val power = c.getSystemService(PowerManager::class.java)
        Text(str(R.string.power_save) + " · " + if (power.isPowerSaveMode) yes else no)
        Text(
            str(R.string.power_exempt) +
                " · " +
                if (power.isIgnoringBatteryOptimizations(c.packageName)) yes else no
        )
        Link(str(R.string.app_power)) {
            c.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    ("package:" + c.packageName).toUri(),
                )
            )
        }
        if (Build.VERSION.SDK_INT >= 28)
            Text(
                str(R.string.background_limit) +
                    " · " +
                    if (c.getSystemService(ActivityManager::class.java).isBackgroundRestricted) yes
                    else no
            )
        Text(
            str(R.string.next_reminder) +
                " · " +
                (d.intakeEvent
                    .mapNotNull { it.reminderAt }
                    .minOrNull()
                    ?.date(ZoneId.systemDefault()) ?: str(R.string.none))
        )
        if (
            power.isPowerSaveMode ||
                (Build.VERSION.SDK_INT >= 28 &&
                    c.getSystemService(ActivityManager::class.java).isBackgroundRestricted)
        )
            Hint(str(R.string.background_info))
        Hint(str(R.string.delivery_warning))
        Link(str(R.string.test_now)) { Alerts.show(c, c.getString(R.string.test)) }
        Link(str(R.string.test_later)) {
            Alerts.alarm(c, System.currentTimeMillis() + 60000, "test")
        }
        Link(str(R.string.technical_info) + if (expanded) " ▴" else " ▾") { expanded = !expanded }
        AlarmHealth(c, expanded)
    }
}

@Composable
private fun AlarmHealth(c: Context, expanded: Boolean) {
    val prefs = remember(c) { c.trace() }
    var values by remember { mutableStateOf(prefs.all) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ -> values = p.all }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val none = str(R.string.no_data)
    fun date(key: String) = (values[key] as? Long)?.date(ZoneId.systemDefault()) ?: none
    if (values.containsKey("testTarget"))
        Text(str(R.string.test_target) + " · " + date("testTarget"))
    if (!expanded) return
    Panel {
        Heading(str(R.string.diagnostic_info))
        for ((label, key) in
            listOf(
                R.string.alarm_plan to "planned",
                R.string.alarm_next to "next",
                R.string.alarm_receive to "received",
                R.string.last_tick to "tick",
                R.string.last_recovery to "recovery",
                R.string.alarm_send to "attempt",
            )) {
            Hint(str(label))
            Text(date(key))
        }

        Hint(str(R.string.alarm_mode))
        Text(
            when (values["mode"]) {
                "exact" -> str(R.string.exact_mode)
                "approx" -> str(R.string.inexact_mode)
                else -> none
            }
        )
        Hint(str(R.string.alarm_failure))
        val status =
            when (values["error"]) {
                "recovery" -> R.string.recovery_failed
                "receiver" -> R.string.receiver_failed
                "plan" -> R.string.alarm_failed
                "send" -> R.string.send_failed
                "denied" -> R.string.alarm_denied
                "blocked" -> R.string.no_notifications
                else -> null
            }
        Text(if (status == null) none else date("errorTime") + " · " + str(status))
    }
}

@Composable
fun accessVersion(c: MainActivity): Int {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(c) {
        val observer =
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) version++
            }
        c.lifecycle.addObserver(observer)
        onDispose { c.lifecycle.removeObserver(observer) }
    }
    return version
}

@Composable
fun ExactAccess(primary: Boolean = false) {
    val c = owner()
    Text(
        if (Build.VERSION.SDK_INT < 31) str(R.string.exact_legacy)
        else if (Alerts.exact(c)) str(R.string.exact_yes) else str(R.string.exact_no)
    )
    if (Build.VERSION.SDK_INT >= 31 && !Alerts.exact(c))
        AccessButton(str(R.string.exact_open), primary) {
            val intent =
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    ("package:" + c.packageName).toUri(),
                )
            try {
                c.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.data))
            }
        }
}
