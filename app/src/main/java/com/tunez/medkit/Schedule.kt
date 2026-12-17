package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.res.stringResource as str
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import java.time.format.DateTimeFormatter

fun Snapshot.people() = profile.filter { it.archivedAt == null }.map { it.id to it.name }

fun Snapshot.drugs() = medication.filter { it.archivedAt == null }.map { it.id to it.name }

@Composable
fun Agenda(d: Snapshot) {
    val today = now().toLocalDate()
    var offset by rememberSaveable { mutableLongStateOf(0) }
    val day = today.plusDays(offset)
    val profile = Pick(str(R.string.profile), listOf("" to str(R.string.all_items)) + d.people())
    ScheduleForm(d, null)
    Manual(d)
    Heading(day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
    Row {
        Link("←") { offset-- }
        Link(str(R.string.today)) { offset = 0 }
        Link("→") { offset++ }
    }
    val events =
        d.intakeEvent
            .filter { it.status != "VOID" && (profile.isEmpty() || profile == it.profileId) }
            .sortedBy { it.scheduledAt ?: it.actualAt ?: it.createdAt }
    val history = Toggle(str(R.string.history), false)
    val visible =
        events.filter {
            if (history) it.status != "WAIT"
            else
                Instant.ofEpochMilli(it.scheduledAt ?: it.actualAt ?: it.createdAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate() == day
        }
    if (visible.isEmpty()) Text(str(R.string.no_entries))
    visible.forEach { e -> key(e.id) { Panel { Event(d, e) } } }
    Heading(str(R.string.schedules))
    d.medicationSchedule
        .filter { it.archivedAt == null && (profile.isEmpty() || it.profileId == profile) }
        .forEach { s -> key(s.id) { Panel { Plan(d, s) } } }
}

@Composable
fun Plan(d: Snapshot, s: MedicationSchedule) {
    val m = d.medication.single { it.id == s.medicationId }
    Text(
        m.name +
            " · " +
            d.profile.single { it.id == s.profileId }.name +
            " · " +
            s.quantity.display() +
            " " +
            s.unit
    )
    Text(s.startDate + " — " + (s.endDate ?: str(R.string.indefinite)))
    Text(
        if (s.recurrenceType == "PRN") str(R.string.as_needed)
        else d.scheduleTime.filter { it.scheduleId == s.id }.joinToString { it.localTime }
    )
    s.notes?.let { Text(it) }
    if (
        s.active &&
            s.recurrenceType == "PRN" &&
            now().toLocalDate().let {
                it >= LocalDate.parse(s.startDate) &&
                    (s.endDate == null || it <= LocalDate.parse(s.endDate))
            }
    )
        Manual(d, s)
    ScheduleForm(d, s)
    if (s.active) Confirm(str(R.string.pause)) { stop(s, false) }
    else
        Confirm(str(R.string.resume)) {
            schedule(
                s.copy(active = true),
                state.scheduleTime.filter { it.scheduleId == s.id }.map { it.localTime },
            )
        }
    Confirm(str(R.string.finish)) { stop(s, true) }
}

@Composable
fun ScheduleForm(d: Snapshot, s: MedicationSchedule?) {
    if (d.drugs().isEmpty()) {
        Text(str(R.string.add_first))
        return
    }
    val day = now().toLocalDate()
    Form(if (s == null) str(R.string.create_schedule) else str(R.string.edit_schedule)) {
        val med = Pick(str(R.string.drug), d.drugs(), s?.medicationId)
        val profile = Pick(str(R.string.profile), d.people(), s?.profileId)
        val unit = d.medication.single { it.id == med }.stockUnit
        val qty = Field(str(R.string.per_dose) + " · " + unit, s?.quantity?.display().orEmpty())
        val type =
            Pick(
                str(R.string.recurrence),
                listOf(
                    "DAILY" to str(R.string.daily),
                    "WEEK" to str(R.string.weekdays),
                    "INTERVAL" to str(R.string.every_n),
                    "PRN" to str(R.string.as_needed),
                ),
                s?.recurrenceType,
            )
        val config =
            when (type) {
                "WEEK" ->
                    Field(str(R.string.weekday_hint), s?.configuration.orEmpty()).replace(" ", "")
                "INTERVAL" -> Field(str(R.string.interval_days), s?.configuration.orEmpty())
                else -> ""
            }
        val start = Field(str(R.string.course_start), s?.startDate ?: day.toString())
        val end = Field(str(R.string.course_end), s?.endDate.orEmpty())
        val times =
            if (type == "PRN") emptyList()
            else
                Field(
                        str(R.string.times),
                        d.scheduleTime
                            .filter { it.scheduleId == s?.id }
                            .joinToString { it.localTime },
                    )
                    .split(",")
                    .map { it.trim() }
        val notes = Field(str(R.string.instruction), s?.notes.orEmpty())
        val notify = type != "PRN" && Toggle(str(R.string.notify_user), s?.notifyUser ?: true)
        val action: Changes.() -> Unit = {
            schedule(
                MedicationSchedule(
                    s?.id ?: uuid(),
                    med,
                    profile,
                    amount(qty),
                    unit,
                    type,
                    config,
                    start,
                    end.optional(),
                    notes.optional(),
                    s?.active ?: true,
                    notify,
                    createdAt = s?.createdAt ?: stamp,
                ),
                times,
            )
        }
        action
    }
}

@Composable
fun Manual(d: Snapshot, s: MedicationSchedule? = null) {
    if (d.drugs().isEmpty()) return
    Form(if (s == null) str(R.string.manual) else str(R.string.log_dose)) {
        val med = s?.medicationId ?: Pick(str(R.string.drug), d.drugs())
        val person = s?.profileId ?: Pick(str(R.string.profile), d.people())
        val m = d.medication.single { it.id == med }
        val qty = s?.quantity?.display() ?: Field(str(R.string.quantity) + " · " + m.stockUnit)
        val pack = Choose(d, m)
        val id = rememberSaveable { uuid() }
        val action: Changes.() -> Unit = {
            intake(
                IntakeEvent(
                    id,
                    s?.id,
                    med,
                    person,
                    quantity = amount(qty),
                    unit = m.stockUnit,
                    status = "WAIT",
                    medicationNameSnapshot = m.name,
                    profileNameSnapshot = state.profile.single { it.id == person }.name,
                    shortfall = false,
                    createdAt = stamp,
                ),
                "TAKEN",
                pack,
            )
        }
        action
    }
}

@Composable
fun Choose(d: Snapshot, m: Medication): String? {
    val time = now()
    Text(str(R.string.shortage_info))
    return Pick(
            str(R.string.pack),
            listOf("" to str(R.string.automatic)) +
                d.packs(m)
                    .filter { it.available(time) }
                    .map {
                        it.id to
                            listOfNotNull(
                                    it.batchNumber,
                                    it.expirationDate,
                                    it.remainingQuantity.display(),
                                    it.id.take(5),
                                )
                                .joinToString(" · ")
                    },
        )
        .optional()
}

@Composable
fun Event(d: Snapshot, e: IntakeEvent) {
    val time = now()
    Heading(e.medicationNameSnapshot)
    Text(e.profileNameSnapshot + " · " + e.quantity.display() + " " + e.unit)
    e.scheduledAt?.let { Text(it.date(time.zone)) }
    e.actualAt?.let { Text(str(R.string.actual) + " " + it.date(time.zone)) }
    if (e.status == "WAIT" || e.status == "UNKNOWN") {
        Text(if (e.status == "UNKNOWN") str(R.string.unmarked) else str(R.string.pending))
        Form(str(R.string.confirmed), true) {
            val pack = Choose(d, d.medication.single { it.id == e.medicationId })
            val action: Changes.() -> Unit = { intake(e, "TAKEN", pack) }
            action
        }
        Confirm(str(R.string.skip_step)) { intake(e, "SKIP") }
    } else {
        Text(
            when (e.status) {
                "TAKEN" -> str(R.string.confirmed)
                "SKIP" -> str(R.string.skipped)
                else -> str(R.string.cancelled)
            }
        )
        if (e.status != "CANCEL") {
            if (e.shortfall) Status(str(R.string.no_debit), true)
            Confirm(str(R.string.undo)) { undo(e) }
        }
    }
}
