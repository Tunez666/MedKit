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

    val attention = (urgent.map { it.medicationId } + low.map { it.id }).distinct()
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (attention.isNotEmpty())
        Panel {
            (if (expanded) attention else attention.take(3)).forEachIndexed { i, id ->
                val med = meds.single { it.id == id }
                val issues = urgent.filter { it.medicationId == id }
                val expiredPack = issues.any { it.expired(time) }
                val reasons =
                    listOfNotNull(
                        if (expiredPack) str(R.string.expired) else null,
                        if (issues.any { it.expirationDate == null }) str(R.string.unknown_expiry)
                        else null,
                        if (issues.any { it.openedAt != null && it.life == null })
                            str(R.string.unknown_life)
                        else null,
                        if (
                            issues.any {
                                it.available(time) &&
                                    it.expired(time.plusDays(d.preferencesRow.single().warningDays))
                            }
                        )
                            str(R.string.soon)
                        else null,
                        if (med in low) str(R.string.low_alert) else null,
                    )
                if (i > 0) HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { go("med/" + id) }.padding(vertical = Gap.sm)
                    ) {
                        Heading(
                            med.name +
                                " · " +
                                d.packs(med).physical().display() +
                                " " +
                                med.stockUnit
                        )
                        Text(
                            reasons.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (expiredPack) c.error else c.tertiary,
                        )
                    }
                    val vm = viewModel<MainModel>(owner())
                    if (d.shoppingItem.any { it.medicationId == id && !it.purchased })
                        Icon(Icons.Default.Check, str(R.string.listed))
                    else
                        IconButton(onClick = { vm.run { suggest(med) } }) {
                            Icon(Icons.Default.ShoppingCart, str(R.string.buy))
                        }
                    IconButton(onClick = { go("med/" + id) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, med.name)
                    }
                }
            }
            if (attention.size > 3)
                Link(
                    if (expanded) str(R.string.fewer) else str(R.string.more_alerts, attention.size)
                ) {
                    expanded = !expanded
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
    if (p.expirationDate == null) Status(str(R.string.unknown_expiry))
    if (p.openedAt != null && p.life == null) Status(str(R.string.unknown_life))
    if (p.expired(time)) Status(str(R.string.discard_expired), critical = true)
    if (end != null && p.expirationDate != null && (p.openedAt == null || p.life != null))
        Hint(str(R.string.use_until) + " " + end.toEpochMilli().date(time.zone))
}

@Composable
private fun StockSummary(packs: List<MedicationPackage>, m: Medication, time: ZonedDateTime) {
    val physical = packs.physical()
    val eligible = packs.total(time)
    Heading(str(R.string.physical) + " · " + physical.display() + " " + m.stockUnit)
    Hint(str(R.string.available) + " · " + eligible.display() + " " + m.stockUnit)
    if (packs.any { it.available(time) && it.remainingQuantity > 0 && it.expirationDate == null })
        Status(str(R.string.unknown_expiry))
    if (physical != eligible) {
        val excluded = packs.filter { it.remainingQuantity > 0 && !it.available(time) }
        val reasons =
            listOfNotNull(
                if (excluded.any { it.expired(time) }) str(R.string.expired) else null,
                if (excluded.any { it.expirationDate == null }) str(R.string.unknown_expiry)
                else null,
                if (excluded.any { it.openedAt != null && it.life == null })
                    str(R.string.unknown_life)
                else null,
            )
        Status(
            reasons.joinToString(" · ").ifBlank { str(R.string.limited_stock) },
            critical = excluded.any { it.expired(time) },
        )
    }
}

@Composable
fun Summary(d: Snapshot, m: Medication, open: () -> Unit) {
    val time = now()
    val packs = d.packs(m)
    val total = packs.physical()
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = Gap.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Heading(m.name, Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, m.name)
        }
        Hint(listOfNotNull(m.dosageForm, m.strength).joinToString(" · "))
        StockSummary(packs, m, time)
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
        if (
            packs.any {
                it.available(time) &&
                    it.expired(time.plusDays(d.preferencesRow.single().warningDays))
            }
        )
            Status(str(R.string.soon))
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
                (filter != "low" || d.packs(m).physical() <= m.lowStockThreshold) &&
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
            "q" -> meds.sortedBy { d.packs(it).physical() }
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
        StockSummary(packs, m, time)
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
                            p.expirationDate?.prettyExpiry(),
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
                p.openedAt?.let {
                    Text(
                        str(R.string.open_date) +
                            " · " +
                            ZonedDateTime.parse(it).toInstant().toEpochMilli().date(time.zone)
                    )
                }
                HorizontalDivider()
                Expiry(p, time)
                if (active && p.status != "DISCARDED") {
                    PackageForm(d, m, p)
                    if (p.status == "SEALED") PackageForm(d, m, p, markOpen = true)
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
