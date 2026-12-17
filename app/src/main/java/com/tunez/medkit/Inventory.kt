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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable fun now(): ZonedDateTime = viewModel<MainModel>(owner()).time.collectAsState().value

fun String.optional() = ifBlank { null }

fun Long.date(zone: ZoneId) =
    Instant.ofEpochMilli(this).atZone(zone).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))

@Composable
fun Status(label: String, critical: Boolean = false) {
    Text(
        (if (critical) "✕ " else "⚠ ") + label,
        color =
            if (critical) MaterialTheme.colorScheme.error
            else if (MaterialTheme.colorScheme.background.red < 0.5f) Color(0xffffce78)
            else Color(0xff865000),
    )
}

@Composable
fun Dashboard(d: Snapshot, go: (String) -> Unit) {
    val time = now()
    val overview = remember(d, time) { Overview(d, time) }
    val meds = overview.meds
    val packs = overview.packs
    val low = overview.low
    val urgent = overview.urgent
    val expired = overview.expired
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(meds.size.toString() + " · " + str(R.string.drugs))
            Text(
                str(R.string.packages) +
                    "  " +
                    packs.size +
                    "     " +
                    str(R.string.low) +
                    "  " +
                    low.size
            )
            Text(
                str(R.string.check_expiration) +
                    "  " +
                    (urgent.size - expired) +
                    "     " +
                    str(R.string.expired) +
                    "  " +
                    expired
            )
        }
    }
    Panel {
        Heading(str(R.string.next_dose))
        val next = overview.next
        if (next == null) Text(str(R.string.no_doses)) else Event(d, next)
        Link(str(R.string.agenda)) { go("1") }
    }
    MedicationForm(d, null) { go("med/" + it) }
    ScheduleForm(d, null)
    Link(str(R.string.shopping_list)) { go("3") }
    if (low.isNotEmpty()) Heading(str(R.string.low_stock))
    low.forEach { Summary(d, it) { go("med/" + it.id) } }
    if (urgent.isNotEmpty()) Heading(str(R.string.expirations))
    urgent.forEach { p ->
        Panel {
            Link(meds.single { it.id == p.medicationId }.name) { go("med/" + p.medicationId) }
            Expiry(p, time)
        }
    }
}

@Composable
fun Expiry(p: MedicationPackage, time: ZonedDateTime) {
    val end = p.until(time.zone)
    if (p.openedAt != null && p.life == null) Status(str(R.string.unknown_life))
    if (end == null) Status(str(R.string.check_label))
    else if (p.expired(time)) Status(str(R.string.discard_expired), true)
    else Text(str(R.string.use_until) + " " + end.toEpochMilli().date(time.zone))
}

@Composable
fun Summary(d: Snapshot, m: Medication, open: () -> Unit) {
    val time = now()
    val packs = d.packs(m)
    val total = packs.total(time)
    Panel {
        Link(m.name, open)
        Text(listOfNotNull(m.dosageForm, m.strength).joinToString(" · "))
        Heading(total.display() + " " + m.stockUnit)
        Text(str(R.string.packages) + " " + packs.count { it.remainingQuantity > 0 })
        if (total <= m.lowStockThreshold) {
            Status(
                str(R.string.low) +
                    " · " +
                    str(R.string.minimum) +
                    " " +
                    m.lowStockThreshold.display()
            )
            Buy(d, m)
        }
        if (packs.any { it.remainingQuantity > 0 && it.expired(time) })
            Status(str(R.string.expired), true)
        if (
            packs.any {
                it.remainingQuantity > 0 &&
                    !it.expired(time) &&
                    (!it.available(time) ||
                        it.expired(time.plusDays(d.preferencesRow.single().warningDays)))
            }
        )
            Status(str(R.string.check_expiration))
    }
}

@Composable
fun Inventory(d: Snapshot, go: (String) -> Unit) {
    MedicationForm(d, null, go)
    val q = Field(str(R.string.search))
    val time = now()
    val all = listOf("" to str(R.string.all_items))
    val sort =
        Pick(
            str(R.string.ordering),
            listOf(
                "n" to str(R.string.name),
                "q" to str(R.string.balance),
                "d" to str(R.string.expiry),
            ),
        )
    val cat = Pick(str(R.string.category), all + d.category.map { it.id to it.name })
    val loc = Pick(str(R.string.place), all + d.storageLocation.map { it.id to it.name })
    val filter =
        Pick(
            str(R.string.show_filter),
            all +
                listOf(
                    "o" to str(R.string.opened_filter),
                    "x" to str(R.string.expired_filter),
                    "a" to str(R.string.archive),
                ),
        )
    val meds =
        d.medication.filter { m ->
            (m.archivedAt != null) == (filter == "a") &&
                listOfNotNull(m.name, m.activeIngredient, m.notes).any { it.contains(q, true) } &&
                (cat.isEmpty() || cat == m.categoryId) &&
                (loc.isEmpty() && filter !in listOf("o", "x") ||
                    d.packs(m).any {
                        (loc.isEmpty() || loc == it.storageLocationId) &&
                            when (filter) {
                                "o" -> it.status == "OPEN"
                                "x" -> it.expired(time)
                                else -> true
                            }
                    })
        }
    if (meds.isEmpty()) Text(str(R.string.empty_inventory))
    when (sort) {
        "q" -> meds.sortedBy { d.packs(it).total(time) }
        "d" ->
            meds.sortedBy {
                d.packs(it).mapNotNull { p -> p.until(time.zone) }.minOrNull() ?: Instant.MAX
            }
        else -> meds.sortedBy { it.name.lowercase() }
    }.forEach { m -> key(m.id) { Summary(d, m) { go(m.id) } } }
}

@Composable
fun MedicationForm(d: Snapshot, m: Medication?, go: (String) -> Unit) {
    var id by rememberSaveable { mutableStateOf(m?.id ?: uuid()) }
    Form(
        if (m == null) str(R.string.add_drug) else str(R.string.edit_drug),
        true,
        {
            if (m == null) {
                go(id)
                id = uuid()
            }
        },
    ) {
        val name = Field(str(R.string.name), m?.name.orEmpty())
        val ingredient = Field(str(R.string.substance), m?.activeIngredient.orEmpty())
        val maker = Field(str(R.string.manufacturer), m?.manufacturer.orEmpty())
        val form = Field(str(R.string.form), m?.dosageForm.orEmpty())
        val strength = Field(str(R.string.strength), m?.strength.orEmpty())
        val units =
            listOf(
                str(R.string.pieces),
                str(R.string.tablets),
                str(R.string.capsules),
                str(R.string.milliliters),
                str(R.string.grams),
                str(R.string.drops),
                str(R.string.doses),
                str(R.string.sachets),
            )
        val selected =
            m?.stockUnit
                ?: Pick(str(R.string.unit), units.map { it to it } + ("" to str(R.string.custom)))
        val unit = if (selected.isBlank()) Field(str(R.string.custom_unit)) else selected
        val category =
            Pick(
                str(R.string.category),
                listOf("" to str(R.string.uncategorized)) + d.category.map { it.id to it.name },
                m?.categoryId,
            )
        val threshold = Field(str(R.string.minimum), m?.lowStockThreshold?.display() ?: "0")
        val notes = Field(str(R.string.notes), m?.notes.orEmpty())
        val apply: Changes.() -> Unit = {
            medication(
                Medication(
                    id,
                    name,
                    ingredient.optional(),
                    maker.optional(),
                    form,
                    strength.optional(),
                    unit,
                    category.optional(),
                    amount(threshold, true),
                    notes.optional(),
                    m?.gtin,
                    m?.archivedAt,
                    m?.createdAt ?: stamp,
                    m?.updatedAt ?: stamp,
                )
            )
        }
        apply
    }
}

@Composable
fun Detail(d: Snapshot, m: Medication, back: () -> Unit) {
    val time = now()
    val packs = d.packs(m)
    val active = m.archivedAt == null
    Panel {
        Text(
            listOfNotNull(
                    m.dosageForm,
                    m.strength,
                    m.activeIngredient,
                    m.manufacturer,
                    d.category.find { it.id == m.categoryId }?.name,
                    m.notes,
                )
                .joinToString(" · ")
        )
        Heading(str(R.string.available) + " " + packs.total(time).display() + " " + m.stockUnit)
        Text(
            str(R.string.physical) +
                " " +
                packs.sumOf { it.remainingQuantity }.display() +
                " " +
                m.stockUnit
        )
        if (active) {
            MedicationForm(d, m) {}
            Buy(d, m)
        }
    }
    if (active) PackageForm(d, m)
    packs.forEach { p ->
        key(p.id) {
            Panel {
                Heading(
                    p.remainingQuantity.display() +
                        " / " +
                        p.initialQuantity.display() +
                        " " +
                        m.stockUnit
                )
                Text(
                    listOfNotNull(
                            p.batchNumber,
                            p.expirationDate,
                            d.storageLocation.find { it.id == p.storageLocationId }?.name,
                            p.notes,
                        )
                        .joinToString(" · ")
                )
                Text(
                    when (p.status) {
                        "OPEN" -> str(R.string.opened)
                        "EMPTY" -> str(R.string.empty_pack)
                        "DISCARDED" -> str(R.string.discarded)
                        else -> str(R.string.sealed)
                    }
                )
                p.openedAt?.let { Text(it) }
                Expiry(p, time)
                if (active && p.status != "DISCARDED") {
                    if (p.status == "SEALED")
                        Form(str(R.string.mark_open)) {
                            val date =
                                Field(
                                    str(R.string.date_time),
                                    time.toLocalDate().toString() +
                                        " " +
                                        time.toLocalTime().withSecond(0).withNano(0),
                                )
                            val life = Field(str(R.string.lifetime))
                            val unit =
                                Pick(
                                    str(R.string.period),
                                    listOf(
                                        "HOURS" to str(R.string.hours),
                                        "DAYS" to str(R.string.days),
                                        "MONTHS" to str(R.string.months),
                                    ),
                                )
                            val action: Changes.() -> Unit = {
                                open(
                                    p,
                                    LocalDateTime.parse(date.replace(' ', 'T')).atZone(now.zone),
                                    life.optional()?.toLong(),
                                    unit,
                                )
                            }
                            action
                        }
                    Form(str(R.string.adjust)) {
                        val q = Field(str(R.string.new_balance), p.remainingQuantity.display())
                        val note = Field(str(R.string.comment))
                        val action: Changes.() -> Unit = { adjust(p, amount(q, true), false, note) }
                        action
                    }
                    Confirm(str(R.string.discard)) { adjust(p, 0, true, "") }
                }
            }
        }
    }
    Heading(str(R.string.schedules))
    d.medicationSchedule
        .filter { it.medicationId == m.id && it.archivedAt == null }
        .forEach { Plan(d, it) }
    Heading(str(R.string.movements))
    d.stockMovement
        .filter { it.medicationId == m.id }
        .sortedByDescending { it.createdAt }
        .forEach {
            val reason =
                when (it.movementType) {
                    "ADD" -> str(R.string.addition)
                    "USE" -> str(R.string.intake)
                    "REFILL" -> str(R.string.refill)
                    "UNDO" -> str(R.string.cancel)
                    "ADJUST" -> str(R.string.adjustment)
                    "EXPIRED" -> str(R.string.expired_reason)
                    else -> str(R.string.write_off)
                }
            Text(
                it.createdAt.date(time.zone) +
                    " · " +
                    reason +
                    " " +
                    it.quantityDelta.display() +
                    " " +
                    it.notes.orEmpty()
            )
        }
    if (active) Confirm(str(R.string.archive_drug), back) { medication(m.copy(archivedAt = stamp)) }
}

@Composable
fun PackageForm(d: Snapshot, m: Medication) {
    Form(str(R.string.add_pack), true) {
        val q = Field(str(R.string.quantity) + " · " + m.stockUnit)
        val expiry = Field(str(R.string.expiration_input))
        val batch = Field(str(R.string.batch))
        val location =
            Pick(
                str(R.string.place),
                listOf("" to str(R.string.unspecified)) + d.storageLocation.map { it.id to it.name },
            )
        val notes = Field(str(R.string.notes))
        val action: Changes.() -> Unit = {
            add(
                MedicationPackage(
                    medicationId = m.id,
                    batchNumber = batch.optional(),
                    initialQuantity = amount(q),
                    remainingQuantity = amount(q),
                    expirationDate = expiry,
                    expirationPrecision = if (expiry.length == 7) "MONTH" else "DAY",
                    storageLocationId = location.optional(),
                    status = "SEALED",
                    notes = notes.optional(),
                    createdAt = stamp,
                )
            )
        }
        action
    }
}
