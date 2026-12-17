package com.tunez.medkit

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource as str
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*

@Composable
private fun Reference(d: Snapshot, category: Boolean, selection: MutableState<String?>) {
    val items =
        if (category) d.category.map { it.id to it.name }
        else d.storageLocation.map { it.id to it.name }
    var selected by selection
    var newId by rememberSaveable { mutableStateOf(uuid()) }
    if (category) {
        Hint(str(R.string.list_hint))
        if (items.isEmpty()) Hint(str(R.string.no_categories))
    }
    val choices =
        listOf("" to str(if (category) R.string.uncategorized else R.string.unspecified)) + items
    ChoiceMenu(
        str(if (category) R.string.category else R.string.place),
        choices,
        selected.orEmpty(),
        Modifier,
    ) { selected = it.optional() }
    Form(
        str(if (category) R.string.new_category else R.string.new_location),
        after = {
            selected = newId
            newId = uuid()
        },
    ) {
        val name = field(str(R.string.name), required = true)
        validation(
            if (items.any { it.second.normalized() == name.normalized() }) R.string.duplicate_name
            else null
        )
        val id = newId
        val save: Changes.() -> Unit = {
            if (category) this.category(Category(id = id, name = name, createdAt = stamp), false)
            else location(StorageLocation(id = id, name = name, createdAt = stamp), false)
        }
        save
    }
}

private data class Opening(val at: String?, val life: Long?, val unit: String?)

@Composable
private fun opening(p: MedicationPackage?, markOpen: Boolean = false): Opening {
    if (!toggle(str(R.string.was_opened), markOpen || p?.openedAt != null))
        return Opening(null, null, null)
    val current = now()
    val base = remember {
        p?.openedAt?.let { ZonedDateTime.parse(it) } ?: current.withSecond(0).withNano(0)
    }
    val date = requireNotNull(dateField(str(R.string.open_date), base.toLocalDate()))
    var time by rememberSaveable { mutableStateOf(base.toLocalTime().toString()) }
    TimeChoice(str(R.string.open_time) + " · " + time, LocalTime.parse(time)) {
        time = it.toString()
    }
    val at = ZonedDateTime.ofLocal(date.atTime(LocalTime.parse(time)), base.zone, base.offset)
    validation(if (at.toInstant() > current.toInstant()) R.string.open_invalid else null)
    Hint(str(R.string.open_help))
    if (toggle(str(R.string.unknown_open), p?.life == null))
        return Opening(at.toString(), null, null)
    val value =
        field(
            str(R.string.lifetime),
            p?.life?.toString().orEmpty(),
            required = true,
            format = InputFormat.Integer,
        )
    val unit =
        pick(
            str(R.string.period),
            listOf(
                "DAYS" to str(R.string.days),
                "HOURS" to str(R.string.hours),
                "MONTHS" to str(R.string.months),
            ),
            p?.lifeUnit,
        )
    val life = value.toLongOrNull()
    validation(if (life == null || life !in 1..100000) R.string.integer_hint else null)
    return Opening(at.toString(), life, unit)
}

private data class PackDraft(val quantity: String, val expiry: String?, val opening: Opening) {
    fun create(
        id: String,
        batch: String?,
        place: String?,
        notes: String?,
        stamp: Long,
    ): MedicationPackage {
        val q = amount(quantity)
        return MedicationPackage(
            medicationId = id,
            initialQuantity = q,
            remainingQuantity = q,
            expirationDate = expiry,
            expirationPrecision = expiry?.let { if (it.length == 7) "MONTH" else "DAY" },
            openedAt = opening.at,
            life = opening.life,
            lifeUnit = opening.unit,
            status = if (opening.at == null) "SEALED" else "OPEN",
            storageLocationId = place,
            batchNumber = batch,
            notes = notes,
            createdAt = stamp,
        )
    }
}

@Composable
private fun kind(m: Medication?): Pair<String, String> {
    val kinds = stringArrayResource(R.array.kinds).toList()
    val proposals =
        listOf(
            R.string.tablets,
            R.string.capsules,
            R.string.milliliters,
            R.string.milliliters,
            R.string.drops,
            R.string.grams,
            R.string.doses,
            R.string.grams,
            R.string.ampoules,
            R.string.sachets,
            R.string.pieces,
        )
    val options = kinds + listOfNotNull(m?.dosageForm).filterNot { it in kinds }
    val form = pick(str(R.string.form), options.map { it to it }, m?.dosageForm)
    if (m != null) {
        Hint(str(R.string.unit) + " · " + m.stockUnit)
        return form to m.stockUnit
    }
    val suggested = str(proposals[kinds.indexOf(form).coerceAtLeast(0)])
    val units = proposals.distinct().map { str(it) }
    val unit =
        key(form) {
            pick(
                str(R.string.unit),
                units.map { it to it } + ("" to str(R.string.custom)),
                suggested,
            )
        }
    return form to if (unit.isBlank()) field(str(R.string.custom_unit), required = true) else unit
}

@Composable
private fun extraField(label: String, initial: String?): String? {
    var value by rememberSaveable { mutableStateOf(initial.orEmpty()) }
    OutlinedTextField(
        value,
        { value = it },
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        shape = MaterialTheme.shapes.small,
    )
    return value.trim().optional()
}

@Composable
fun MedicationForm(d: Snapshot, m: Medication?, go: (String) -> Unit) {
    val id = rememberSaveable { m?.id ?: uuid() }
    Form(
        str(if (m == null) R.string.add_drug else R.string.edit_drug),
        primary = true,
        after = { if (m == null) go(id) },
        destination = "medicine/-/" + (m?.id ?: "new"),
        saveLabel = if (m == null) R.string.add_drug else R.string.save,
    ) {
        Heading(str(R.string.details))
        val name = field(str(R.string.name), m?.name.orEmpty(), required = true)
        val (form, unit) = kind(m)
        val strength = field(str(R.string.strength), m?.strength.orEmpty())
        Hint(str(R.string.strength_example))
        val stock = m == null && !toggle(str(R.string.without_stock), false)
        val quantity =
            if (stock)
                field(str(R.string.stock_now) + " · " + unit, required = true, decimal = true)
            else ""
        val threshold =
            field(
                str(R.string.minimum) + " · " + unit,
                m?.lowStockThreshold?.display().orEmpty(),
                decimal = true,
            )
        Hint(str(R.string.threshold_info))
        val first =
            if (stock) PackDraft(quantity, expiryField(null, false), opening(null)) else null
        val category = rememberSaveable { mutableStateOf(m?.categoryId) }
        Reference(d, true, category)
        var expanded by rememberSaveable { mutableStateOf(false) }
        Link(str(R.string.extra) + if (expanded) "  ▴" else "  ▾") { expanded = !expanded }
        var ingredient by rememberSaveable { mutableStateOf(m?.activeIngredient) }
        var maker by rememberSaveable { mutableStateOf(m?.manufacturer) }
        var notes by rememberSaveable { mutableStateOf(m?.notes) }
        var batch by rememberSaveable { mutableStateOf<String?>(null) }
        val place = rememberSaveable { mutableStateOf<String?>(null) }
        var packNotes by rememberSaveable { mutableStateOf<String?>(null) }
        if (expanded) {
            val active = extraField(str(R.string.substance), ingredient)
            val manufacturer = extraField(str(R.string.manufacturer), maker)
            val comment = extraField(str(R.string.notes), notes)
            SideEffect {
                ingredient = active
                maker = manufacturer
                notes = comment
            }
            if (stock) {
                val serial = extraField(str(R.string.batch), batch)
                Reference(d, false, place)
                val memo = extraField(str(R.string.pack_notes), packNotes)
                SideEffect {
                    batch = serial
                    packNotes = memo
                }
            }
        }
        val save: Changes.() -> Unit = {
            val medicine =
                Medication(
                    id,
                    name,
                    ingredient,
                    maker,
                    form,
                    strength.optional(),
                    unit,
                    category.value,
                    amount(threshold.ifBlank { "0" }, true),
                    notes,
                    m?.gtin,
                    m?.archivedAt,
                    m?.createdAt ?: stamp,
                    m?.updatedAt ?: stamp,
                )
            if (m == null)
                createMedication(medicine, first?.create(id, batch, place.value, packNotes, stamp))
            else medication(medicine)
        }
        save
    }
}

@Composable
fun PackageForm(
    d: Snapshot,
    m: Medication,
    existing: MedicationPackage? = null,
    markOpen: Boolean = false,
) {
    val title =
        when {
            existing == null -> R.string.add_pack
            markOpen -> R.string.mark_open
            else -> R.string.edit_pack
        }
    Form(
        str(title),
        primary = existing == null,
        destination =
            (if (markOpen) "opening/" else "package/") + m.id + "/" + (existing?.id ?: "new"),
        saveLabel = if (existing == null) R.string.add_pack else R.string.save,
    ) {
        val original = remember { existing }
        Heading(m.name)
        val q =
            if (original == null)
                field(
                    str(R.string.stock_now) + " · " + m.stockUnit,
                    required = true,
                    decimal = true,
                )
            else ""
        val expiry = expiryField(original?.expirationDate, original != null)
        val opened = opening(original, markOpen)
        Heading(str(R.string.extra))
        val batch = field(str(R.string.batch), original?.batchNumber.orEmpty()).optional()
        val place = rememberSaveable { mutableStateOf(original?.storageLocationId) }
        Reference(d, false, place)
        val notes = field(str(R.string.pack_notes), original?.notes.orEmpty()).optional()
        val save: Changes.() -> Unit = {
            if (original == null)
                add(PackDraft(q, expiry, opened).create(m.id, batch, place.value, notes, stamp))
            else
                editPack(original, expiry, batch, place.value, notes, opened.at, opened.life, opened.unit)
        }
        save
    }
}
