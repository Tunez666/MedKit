package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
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
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var profile by rememberSaveable { mutableStateOf("") }
    val history = tab == 2
    val events =
        d.intakeEvent
            .filter { it.status != "VOID" && (profile.isEmpty() || profile == it.profileId) }
            .sortedBy { it.scheduledAt ?: it.actualAt ?: it.createdAt }
    val visible =
        events.filter {
            if (history) it.status != "WAIT"
            else
                Instant.ofEpochMilli(it.scheduledAt ?: it.actualAt ?: it.createdAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate() == day
        }
    val plans =
        d.medicationSchedule
            .filter { it.archivedAt == null && (profile.isEmpty() || it.profileId == profile) }
            .sortedByDescending { it.active }
    val editable = plans.mapTo(mutableSetOf()) { it.id }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Gap.base),
        verticalArrangement = Arrangement.spacedBy(Gap.md),
    ) {
        item { PageTitle(str(R.string.intake)) }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            ) {
                listOf(str(R.string.day), str(R.string.schedules), str(R.string.history))
                    .forEachIndexed { i, title ->
                        FilterChip(tab == i, { tab = i }, { Text(title) })
                    }
            }
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            ) {
                (listOf("" to str(R.string.all_items)) + d.people()).forEach { (key, name) ->
                    SuggestionChip(
                        onClick = { profile = key },
                        label = { Text(name) },
                        icon =
                            if (key == profile) {
                                { Icon(Icons.Default.Check, null) }
                            } else null,
                    )
                }
            }
        }
        if (tab == 0)
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { offset-- }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, str(R.string.earlier))
                        }
                        Column(
                            Modifier.weight(1f).padding(Gap.sm),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Heading(day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
                            if (offset != 0L) Link(str(R.string.return_today)) { offset = 0 }
                            else
                                Text(
                                    str(R.string.today),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                        }
                        IconButton(onClick = { offset++ }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                str(R.string.later_day),
                            )
                        }
                    }
                }
            }
        if (!history)
            item {
                ScheduleForm(d, null)
                Manual(d)
            }
        if (tab == 1) {
            if (plans.isEmpty())
                item {
                    EmptyState(
                        Icons.Default.DateRange,
                        str(R.string.no_entries),
                        str(R.string.no_plans),
                    )
                }
            items(plans, key = { it.id }) { s -> Panel(editOnHold(s.id)) { Plan(d, s) } }
        } else {
            if (visible.isEmpty())
                item {
                    EmptyState(
                        Icons.Default.DateRange,
                        str(R.string.no_entries),
                        str(if (history) R.string.no_history else R.string.no_day),
                    )
                }
            items(visible.reversed().takeIf { history } ?: visible, key = { it.id }) { e ->
                val id = e.scheduleId?.takeIf { it in editable }
                Panel(if (id != null) editOnHold(id) else Modifier) { Event(d, e) }
            }
        }
    }
}

private fun scheduleRoute(id: String?, drug: String? = null) =
    "schedule/" + (drug ?: "-") + "/" + (id ?: "new")

@Composable
private fun editOnHold(id: String): Modifier {
    val router = LocalRouter.current
    val label = str(R.string.edit_schedule)
    fun edit() {
        router.navigate("editor/" + scheduleRoute(id)) { launchSingleTop = true }
    }
    return Modifier
        .pointerInput(id, router) { detectTapGestures(onLongPress = { edit() }) }
        .semantics {
            onLongClick(label) {
                edit()
                true
            }
        }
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
    if (!s.active) Hint(str(R.string.state_paused))
    Text(
        LocalDate.parse(s.startDate).pretty() +
            " — " +
            (s.endDate?.let { LocalDate.parse(it).pretty() } ?: str(R.string.indefinite))
    )
    val repetition =
        when (s.recurrenceType) {
            "PRN" -> str(R.string.as_needed)
            "WEEK" -> {
                val names = androidx.compose.ui.res.stringArrayResource(R.array.week_short)
                val days = s.configuration.split(",").map { it.toInt() }.distinct().sorted()
                str(R.string.selected_weekdays, days.joinToString { names[it - 1] })
            }
            "INTERVAL" -> {
                val n = s.configuration.toInt()
                when {
                    n == 1 -> str(R.string.each_day)
                    n % 100 in 11..14 -> str(R.string.repeat_days, n)
                    n % 10 == 1 -> str(R.string.repeat_one, n)
                    n % 10 in 2..4 -> str(R.string.repeat_few, n)
                    else -> str(R.string.repeat_days, n)
                }
            }
            else -> str(R.string.each_day)
        }
    Heading(repetition)
    if (s.recurrenceType != "PRN")
        Text(
            d.scheduleTime
                .filter { it.scheduleId == s.id }
                .sortedBy { it.localTime }
                .joinToString { it.localTime }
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
fun ScheduleForm(d: Snapshot, s: MedicationSchedule?, initialDrug: String? = null) {
    if (d.drugs().isEmpty()) {
        Text(str(R.string.add_first))
        return
    }
    val day = now().toLocalDate()
    Form(
        if (initialDrug != null) str(R.string.new_reminder)
        else if (s == null) str(R.string.create_schedule) else str(R.string.edit_schedule),
        primary = s == null,
        destination = scheduleRoute(s?.id, initialDrug),
        saveLabel = if (s == null) R.string.create_schedule else R.string.save,
    ) {
        Heading(str(R.string.details))
        val med = pick(str(R.string.drug), d.drugs(), s?.medicationId ?: initialDrug)
        val profile = pick(str(R.string.profile), d.people(), s?.profileId)
        val unit = d.medication.single { it.id == med }.stockUnit
        val qty =
            field(
                str(R.string.per_dose) + " · " + unit,
                s?.quantity?.display().orEmpty(),
                required = true,
                decimal = true,
            )
        Heading(str(R.string.timing))
        val type =
            pick(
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
                    weekdays(s?.takeIf { it.recurrenceType == "WEEK" }?.configuration.orEmpty())
                "INTERVAL" -> {
                    Hint(str(R.string.interval_hint))
                    field(
                        str(R.string.interval_days),
                        s?.takeIf { it.recurrenceType == "INTERVAL" }?.configuration.orEmpty(),
                        required = true,
                        format = InputFormat.Integer,
                    )
                }
                else -> ""
            }
        val start =
            requireNotNull(
                dateField(
                    str(R.string.course_start),
                    s?.startDate?.let { LocalDate.parse(it) } ?: day,
                )
            )
        val indefinite = toggle(str(R.string.no_end), s?.endDate == null)
        val end =
            if (indefinite) null
            else
                dateField(
                    str(R.string.course_end),
                    s?.endDate?.let { LocalDate.parse(it) } ?: start,
                )
        validation(if (end != null && end < start) R.string.end_invalid else null)
        val times =
            if (type == "PRN") emptyList()
            else timesField(d.scheduleTime.filter { it.scheduleId == s?.id }.map { it.localTime })
        val notes = field(str(R.string.instruction), s?.notes.orEmpty())
        val notify = type != "PRN" && toggle(str(R.string.notify_user), s?.notifyUser ?: true)
        if (notify) {
            val context = owner()
            if (!Alerts.enabled(context)) Status(str(R.string.no_notifications))
            if (!Alerts.exact(context)) Status(str(R.string.exact_no))
        }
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
                    start.toString(),
                    end?.toString(),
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
fun Manual(d: Snapshot, s: MedicationSchedule? = null, initialDrug: String? = null) {
    if (d.drugs().isEmpty()) return
    Form(
        if (s == null && initialDrug == null) str(R.string.manual) else str(R.string.log_dose),
        destination = if (s == null) "manual/" + (initialDrug ?: "-") + "/new" else null,
    ) {
        val med = s?.medicationId ?: pick(str(R.string.drug), d.drugs(), initialDrug)
        val person = s?.profileId ?: pick(str(R.string.profile), d.people())
        val m = d.medication.single { it.id == med }
        val qty =
            s?.quantity?.display()
                ?: field(
                    str(R.string.quantity) + " · " + m.stockUnit,
                    required = true,
                    decimal = true,
                )
        val current = now()
        val date = requireNotNull(dateField(str(R.string.actual_date), current.toLocalDate()))
        var clock by rememberSaveable {
            mutableStateOf(current.toLocalTime().withSecond(0).withNano(0).toString())
        }
        TimeChoice(str(R.string.actual_time, clock), LocalTime.parse(clock)) {
            clock = it.toString()
        }
        val local = date.atTime(LocalTime.parse(clock))
        val actual = ZonedDateTime.ofLocal(local, current.zone, current.offset)
        validation(
            when {
                actual.toLocalDateTime() != local -> R.string.invalid_clock
                actual.isAfter(current) -> R.string.future_intake
                else -> null
            }
        )
        val pack = choose(d, m)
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
                manualAt = actual.toInstant().toEpochMilli(),
            )
        }
        action
    }
}

@Composable
private fun choose(d: Snapshot, m: Medication): String? =
    key(m.id) {
        val time = now()
        val packs = d.packs(m).filter { it.hasStock() }
        Hint(str(R.string.shortage_info))
        if (packs.any { it.expired(time) || it.unknownDeadline() }) Hint(str(R.string.accounting))
        val options =
            packs
                .sortedBy { it.expired(time) }
                .mapIndexed { index, p ->
                    p.id to
                        listOfNotNull(
                                str(R.string.pack) + " №" + (index + 1),
                                p.batchNumber,
                                if (p.expired(time)) str(R.string.expired) else null,
                                p.expirationDate?.prettyExpiry() ?: str(R.string.unknown_expiry),
                                p.remainingQuantity.display() + " " + m.stockUnit,
                            )
                            .joinToString(" · ")
                }
        var selected by rememberSaveable { mutableStateOf("") }
        ChoiceMenu(
            str(R.string.pack),
            listOf("" to str(R.string.automatic)) + options,
            selected,
            Modifier,
        ) {
            selected = it
        }
        val pack = packs.find { it.id == selected }
        validation(if (selected.isNotEmpty() && pack == null) R.string.pack_changed else null)
        if (pack?.expired(time) == true) Status(str(R.string.expired), critical = true)
        if (pack?.openedAt != null && pack.life == null) Status(str(R.string.unknown_life))
        selected.optional()
    }

@Composable
fun Event(d: Snapshot, e: IntakeEvent) {
    val time = now()
    Text(
        (e.scheduledAt ?: e.actualAt ?: e.createdAt).date(time.zone),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    Heading(e.medicationNameSnapshot)
    Text(e.profileNameSnapshot + " · " + e.quantity.display() + " " + e.unit)

    if (e.scheduledAt != null)
        e.actualAt?.let { Text(str(R.string.actual) + " " + it.date(time.zone)) }
    if (e.status == "WAIT" || e.status == "UNKNOWN") {
        Text(if (e.status == "UNKNOWN") str(R.string.unmarked) else str(R.string.pending))
        Form(str(R.string.confirmed), primary = true) {
            val pack = choose(d, d.medication.single { it.id == e.medicationId })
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
            if (e.shortfall) Status(str(R.string.no_debit), critical = true)
            Confirm(str(R.string.undo)) { undo(e) }
        }
    }
}
