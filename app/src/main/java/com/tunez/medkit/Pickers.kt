package com.tunez.medkit

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource as str
import java.time.*
import java.time.format.*
import java.time.format.TextStyle
import java.util.Locale

fun LocalDate.pretty(): String = format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))

fun String.prettyExpiry() =
    if (length == 7)
        YearMonth.parse(this)
            .format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")))
    else LocalDate.parse(this).pretty()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun dateField(label: String, initial: LocalDate?): LocalDate? {
    var value by rememberSaveable { mutableStateOf(initial?.toString()) }
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { visible = true }, modifier = Modifier.fillMaxWidth()) {
        Text(
            label +
                " · " +
                (value?.let { LocalDate.parse(it).pretty() } ?: str(R.string.select_date))
        )
    }
    if (visible) {
        val date = value?.let { LocalDate.parse(it) }
        val picker =
            rememberDatePickerState(
                initialSelectedDateMillis = date?.toEpochDay()?.times(86400000L)
            )
        DatePickerDialog(
            onDismissRequest = { visible = false },
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis != null,
                    onClick = {
                        value =
                            LocalDate.ofEpochDay(
                                    requireNotNull(picker.selectedDateMillis) / 86400000L
                                )
                                .toString()
                        visible = false
                    },
                ) {
                    Text(str(R.string.choose))
                }
            },
            dismissButton = { Link(str(R.string.cancel)) { visible = false } },
        ) {
            DatePicker(
                picker,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                showModeToggle = false,
                title = null,
                headline = null,
            )
        }
    }
    return value?.let { LocalDate.parse(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeChoice(label: String, initial: LocalTime, onChoose: (LocalTime) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }) { Text(label) }
    if (show) {
        val picker = rememberTimePickerState(initial.hour, initial.minute, true)
        AlertDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                Link(str(R.string.choose)) {
                    onChoose(LocalTime.of(picker.hour, picker.minute))
                    show = false
                }
            },
            dismissButton = { Link(str(R.string.cancel)) { show = false } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(picker, layoutType = TimePickerLayoutType.Vertical)
                }
            },
        )
    }
}

@Composable
fun expiryField(initial: String?, editing: Boolean): String? {
    Heading(str(R.string.expiry))
    val unknown = toggle(str(R.string.unknown_expiry), editing && initial == null)
    if (unknown) return null
    val month =
        pick(
            str(R.string.precision),
            listOf("month" to str(R.string.month_year), "day" to str(R.string.full_date)),
            if (initial?.length == 10) "day" else "month",
        ) == "month"
    val today = now().toLocalDate()
    val seed = initial?.let { YearMonth.parse(it.take(7)) }
    val expiry =
        if (month) {
            val missing = listOf("" to str(R.string.choose))
            val m =
                pick(
                    str(R.string.month),
                    missing +
                        Month.values().map {
                            it.value.toString() to
                                it.getDisplayName(
                                    TextStyle.FULL_STANDALONE,
                                    Locale.forLanguageTag("ru"),
                                )
                        },
                    seed?.monthValue?.toString(),
                )
            val y =
                pick(
                    str(R.string.year),
                    missing +
                        ((today.year - 10..today.year + 40).toList() + listOfNotNull(seed?.year))
                            .distinct()
                            .sorted()
                            .map { it.toString() to it.toString() },
                    seed?.year?.toString() ?: today.year.toString(),
                )
            if (m.isEmpty() || y.isEmpty()) null else YearMonth.of(y.toInt(), m.toInt()).toString()
        } else
            dateField(
                    str(R.string.expiry),
                    initial?.takeIf { it.length == 10 }?.let { LocalDate.parse(it) },
                )
                ?.toString()
    validation(if (expiry == null) R.string.choose_expiry else null)
    return expiry
}

@Composable
fun weekdays(initial: String): String {
    var selected by rememberSaveable { mutableStateOf(initial) }
    val chosen = selected.split(",").filter { it.isNotBlank() }.toSet()
    Column {
        stringArrayResource(R.array.week_short).toList().chunked(4).forEachIndexed { row, labels ->
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            ) {
                labels.forEachIndexed { i, label ->
                    val id = (row * 4 + i + 1).toString()
                    FilterChip(
                        id in chosen,
                        {
                            selected =
                                (if (id in chosen) chosen - id else chosen + id)
                                    .sorted()
                                    .joinToString(",")
                        },
                        { Text(label) },
                    )
                }
            }
        }
    }
    validation(if (chosen.isEmpty()) R.string.days_required else null)
    return selected
}

@Composable
fun timesField(initial: List<String>): List<String> {
    var times by rememberSaveable { mutableStateOf(ArrayList(initial.sorted())) }
    var duplicate by rememberSaveable { mutableStateOf(false) }
    fun update(old: String?, time: LocalTime) {
        val value = time.toString()
        duplicate = value in times && old != value
        if (!duplicate) times = ArrayList((times.filterNot { it == old } + value).sorted())
    }
    Heading(str(R.string.times))
    times.forEach { time ->
        key(time) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimeChoice(time, LocalTime.parse(time)) { update(time, it) }
                Link(str(R.string.time_remove)) {
                    times = ArrayList(times - time)
                    duplicate = false
                }
            }
        }
    }
    TimeChoice(str(R.string.time_add), now().toLocalTime().plusMinutes(5)) { update(null, it) }
    validation(if (times.isEmpty()) R.string.time_required else null)
    if (duplicate) Status(str(R.string.duplicate_time))
    return times.toList()
}
