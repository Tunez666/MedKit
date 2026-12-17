package com.tunez.medkit

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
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

private data class Stat(
    val value: Int,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
)

@Composable
private fun RowScope.Metric(
    value: Int,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
) {
    Column(
        Modifier.weight(1f).padding(vertical = Gap.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color)
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium, color = color)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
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
    val c = MaterialTheme.colorScheme
    val soon =
        urgent.count {
            !it.expired(time) &&
                it.until(time.zone)?.let { end ->
                    end <= time.plusDays(d.preferencesRow.single().warningDays).toInstant()
                } == true
        }
    val entries =
        listOf(
            Stat(meds.size, str(R.string.drugs), Icons.Default.Favorite, c.primary),
            Stat(packs.size, str(R.string.packages), Icons.AutoMirrored.Filled.List, c.primary),
            Stat(
                low.size,
                str(R.string.low_metric),
                Icons.Default.ShoppingCart,
                if (low.isEmpty()) c.onSurfaceVariant else c.tertiary,
            ),
            Stat(
                soon,
                str(R.string.soon),
                Icons.Default.DateRange,
                if (soon == 0) c.onSurfaceVariant else c.tertiary,
            ),
            Stat(
                expired,
                str(R.string.expired),
                Icons.Default.Warning,
                if (expired > 0) c.error else c.onSurfaceVariant,
            ),
        )
    Panel {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val space = maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale
            when {
                space >= 520.dp ->
                    Row { entries.forEach { Metric(it.value, it.label, it.icon, it.color) } }
                space < 296.dp ->
                    Column(verticalArrangement = Arrangement.spacedBy(Gap.sm)) {
                        entries.forEachIndexed { i, stat ->
                            if (i == 2) HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Gap.md),
                            ) {
                                Icon(stat.icon, null, tint = stat.color)
                                Text(
                                    stat.label,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    stat.value.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = stat.color,
                                )
                            }
                        }
                    }
                else ->
                    Column {
                        Row {
                            entries.take(2).forEach {
                                Metric(it.value, it.label, it.icon, it.color)
                            }
                        }
                        HorizontalDivider()
                        Row {
                            entries.drop(2).forEach {
                                Metric(it.value, it.label, it.icon, it.color)
                            }
                        }
                    }
            }
        }
    }
    MedicationForm(d, null) { go("med/" + it) }
    Panel {
        Heading(str(R.string.next_dose))
        val next = overview.next
        if (next == null) Hint(str(R.string.no_doses)) else Event(d, next)
        Link(str(R.string.agenda)) { go("1") }
    }
    Heading(str(R.string.attention))
    if (low.isEmpty() && urgent.isEmpty())
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.sm)) {
                Icon(Icons.Default.CheckCircle, null, tint = c.primary)
                Hint(str(R.string.fine))
            }
        }

    low.forEach { Summary(d, it) { go("med/" + it.id) } }

    urgent.forEach { p ->
        Panel {
            Link(meds.single { it.id == p.medicationId }.name) { go("med/" + p.medicationId) }
            Expiry(p, time)
        }
    }
    Panel {
        if (meds.isNotEmpty()) ScheduleForm(d, null)
        Row(
            Modifier.fillMaxWidth().clickable { go("3") }.padding(vertical = Gap.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Gap.md),
        ) {
            Icon(Icons.Default.ShoppingCart, null, tint = c.primary)
            Heading(str(R.string.shopping_list), Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

@Composable
fun Expiry(p: MedicationPackage, time: ZonedDateTime) {
    val end = p.until(time.zone)
    if (p.openedAt != null && p.life == null) Status(str(R.string.unknown_life))
    if (end == null) Status(str(R.string.check_label))
    else if (p.expired(time)) Status(str(R.string.discard_expired), critical = true)
    else Text(str(R.string.use_until) + " " + end.toEpochMilli().date(time.zone))
}

@Composable
fun Summary(d: Snapshot, m: Medication, open: () -> Unit) {
    val time = now()
    val packs = d.packs(m)
    val total = packs.total(time)
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = Gap.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Heading(m.name, Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, m.name)
        }
        Hint(listOfNotNull(m.dosageForm, m.strength).joinToString(" · "))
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
            Status(str(R.string.expired), critical = true)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Inventory(d: Snapshot, go: (String) -> Unit) {
    val time = now()
    var q by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("n") }
    var cat by rememberSaveable { mutableStateOf("") }
    var loc by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(false) }
    val all = listOf("" to str(R.string.all_items))
    val choices =
        all +
            listOf(
                "low" to str(R.string.low_stock),
                "o" to str(R.string.opened_filter),
                "x" to str(R.string.expired_filter),
                "a" to str(R.string.archive),
            )
    if (show)
        ModalBottomSheet(
            onDismissRequest = { show = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Gap.base),
                verticalArrangement = Arrangement.spacedBy(Gap.md),
            ) {
                Heading(str(R.string.filters))
                val order =
                    pick(
                        str(R.string.ordering),
                        listOf(
                            "n" to str(R.string.name),
                            "q" to str(R.string.balance),
                            "d" to str(R.string.expiry),
                        ),
                        sort,
                    )
                val category =
                    pick(str(R.string.category), all + d.category.map { it.id to it.name }, cat)
                val place =
                    pick(str(R.string.place), all + d.storageLocation.map { it.id to it.name }, loc)
                Action(str(R.string.apply)) {
                    sort = order
                    cat = category
                    loc = place
                    show = false
                }
                Link(str(R.string.reset)) {
                    sort = "n"
                    cat = ""
                    loc = ""
                    filter = ""
                    show = false
                }
            }
        }
    val meds =
        d.medication.filter { m ->
            (m.archivedAt != null) == (filter == "a") &&
                listOfNotNull(m.name, m.activeIngredient, m.notes).any { it.contains(q, true) } &&
                (filter != "low" || d.packs(m).total(time) <= m.lowStockThreshold) &&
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
    val sorted =
        when (sort) {
            "q" -> meds.sortedBy { d.packs(it).total(time) }
            "d" ->
                meds.sortedBy {
                    d.packs(it).mapNotNull { p -> p.until(time.zone) }.minOrNull() ?: Instant.MAX
                }
            else -> meds.sortedBy { it.name.lowercase() }
        }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Gap.base),
        verticalArrangement = Arrangement.spacedBy(Gap.md),
    ) {
        item { PageTitle(str(R.string.inventory)) }
        item {
            OutlinedTextField(
                q,
                { q = it },
                Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                placeholder = { Text(str(R.string.search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (q.isNotEmpty())
                        IconButton(onClick = { q = "" }) {
                            Icon(Icons.Default.Clear, str(R.string.reset))
                        }
                },
            )
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            ) {
                FilterChip(
                    selected = sort != "n" || cat != "" || loc != "",
                    onClick = { show = true },
                    label = { Icon(Icons.Default.Settings, str(R.string.filters)) },
                )
                choices.forEach { (key, title) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(title) },
                    )
                }
            }
        }
        item { MedicationForm(d, null, go) }
        if (sorted.isEmpty())
            item {
                if (d.medication.isEmpty())
                    EmptyState(
                        Icons.Default.AddCircle,
                        str(R.string.empty_inventory),
                        str(R.string.start_stock),
                    )
                else
                    EmptyState(
                        Icons.Default.Search,
                        str(R.string.no_match),
                        str(R.string.try_again),
                    ) {
                        Link(str(R.string.reset)) {
                            filter = ""
                            cat = ""
                            loc = ""
                            q = ""
                        }
                    }
            }
        items(sorted, key = { it.id }) { m -> Summary(d, m) { go(m.id) } }
    }
}

@Composable
fun MedicationForm(d: Snapshot, m: Medication?, go: (String) -> Unit) {
    var id by rememberSaveable { mutableStateOf(m?.id ?: uuid()) }
    Form(
        if (m == null) str(R.string.add_drug) else str(R.string.edit_drug),
        primary = true,
        after = {
            if (m == null) {
                go(id)
                id = uuid()
            }
        },
        full = true,
    ) {
        Heading(str(R.string.details))
        val name = field(str(R.string.name), m?.name.orEmpty(), required = true)
        val form = field(str(R.string.form), m?.dosageForm.orEmpty(), required = true)
        val strength = field(str(R.string.strength), m?.strength.orEmpty())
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
                ?: pick(str(R.string.unit), units.map { it to it } + ("" to str(R.string.custom)))
        val unit = if (selected.isBlank()) field(str(R.string.custom_unit)) else selected
        val category =
            pick(
                str(R.string.category),
                listOf("" to str(R.string.uncategorized)) + d.category.map { it.id to it.name },
                m?.categoryId,
            )
        val threshold =
            field(str(R.string.minimum), m?.lowStockThreshold?.display() ?: "0", decimal = true)
        Heading(str(R.string.extra))
        val ingredient = field(str(R.string.substance), m?.activeIngredient.orEmpty())
        val maker = field(str(R.string.manufacturer), m?.manufacturer.orEmpty())
        val notes = field(str(R.string.notes), m?.notes.orEmpty())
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
    Heading(str(R.string.packages))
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
                HorizontalDivider()
                Expiry(p, time)
                if (active && p.status != "DISCARDED") {
                    PackageForm(d, m, p)
                    if (p.status == "SEALED")
                        Form(str(R.string.mark_open)) {
                            val date =
                                field(
                                    str(R.string.date_time),
                                    time.toLocalDate().toString() +
                                        " " +
                                        time.toLocalTime().withSecond(0).withNano(0),
                                )
                            val life = field(str(R.string.lifetime))
                            val unit =
                                pick(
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
                        val q =
                            field(
                                str(R.string.new_balance),
                                p.remainingQuantity.display(),
                                decimal = true,
                            )
                        val note = field(str(R.string.comment))
                        val action: Changes.() -> Unit = { adjust(p, amount(q, true), false, note) }
                        action
                    }
                    Confirm(str(R.string.discard), danger = true) { adjust(p, 0, true, "") }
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
    if (active)
        Confirm(str(R.string.archive_drug), back, danger = true) {
            medication(m.copy(archivedAt = stamp))
        }
}

@Composable
fun PackageForm(d: Snapshot, m: Medication, existing: MedicationPackage? = null) {
    Form(
        str(if (existing == null) R.string.add_pack else R.string.edit_pack),
        primary = existing == null,
        full = true,
    ) {
        Heading(m.name)
        val q =
            if (existing == null)
                field(str(R.string.quantity) + " · " + m.stockUnit, required = true, decimal = true)
            else null
        val expiry =
            field(
                str(R.string.expiration_input),
                existing?.expirationDate.orEmpty(),
                required = true,
                format = InputFormat.Expiry,
            )
        Heading(str(R.string.extra))
        val batch = field(str(R.string.batch), existing?.batchNumber.orEmpty())
        val location =
            pick(
                str(R.string.place),
                listOf("" to str(R.string.unspecified)) +
                    d.storageLocation.map { it.id to it.name },
                existing?.storageLocationId,
            )
        val notes = field(str(R.string.notes), existing?.notes.orEmpty())
        val action: Changes.() -> Unit = {
            if (existing != null)
                editPack(existing, expiry, batch.optional(), location.optional(), notes.optional())
            else {
                val quantity = amount(requireNotNull(q))
                add(
                    MedicationPackage(
                        medicationId = m.id,
                        batchNumber = batch.optional(),
                        initialQuantity = quantity,
                        remainingQuantity = quantity,
                        expirationDate = expiry,
                        expirationPrecision = if (expiry.length == 7) "MONTH" else "DAY",
                        storageLocationId = location.optional(),
                        status = "SEALED",
                        notes = notes.optional(),
                        createdAt = stamp,
                    )
                )
            }
        }
        action
    }
}
