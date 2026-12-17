package com.tunez.medkit.data

import androidx.room.*
import com.tunez.medkit.domain.*
import java.time.*
import javax.inject.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Singleton
class Repository @Inject constructor(val database: Cabinet, val clock: Clock) {
    fun now(): ZonedDateTime = clock.instant().atZone(ZoneId.systemDefault())

    val snapshots =
        database.invalidationTracker
            .createFlow(*tables)
            .map { database.ledger().snapshot() }
            .flowOn(Dispatchers.IO)

    fun write(action: Changes.() -> Unit) {
        database.runInTransaction {
            val dao = database.ledger()
            val changes = Changes(dao, dao.snapshot(), now())
            changes.action()
            // Read back new times and use the original transaction clock across minute boundaries.
            if (changes.generateSlots) Changes(dao, dao.snapshot(), changes.now).refresh()
        }
    }
}

class Changes(private val dao: Ledger, val state: Snapshot, val now: ZonedDateTime) {
    internal var generateSlots = false
        private set

    val stamp = now.toInstant().toEpochMilli()

    fun initialize(me: String, defaults: List<String> = emptyList()) {
        if (
            state.preferencesRow.isEmpty() &&
                state.category.isEmpty() &&
                state.profile.isEmpty() &&
                state.medication.isEmpty()
        )
            defaults.forEach { category(Category(name = it, createdAt = stamp), false) }
        if (state.profile.none { it.archivedAt == null })
            dao.save(Profile(name = me, color = "0", icon = "0", createdAt = stamp))
        if (state.preferencesRow.isEmpty())
            dao.save(
                PreferencesRow(theme = "0", warningDays = 30, repeatMinutes = 15, createdAt = stamp)
            )
    }

    fun settings(row: PreferencesRow) {
        require(row.warningDays in 0..3650 && row.repeatMinutes in 1..1440)
        dao.save(row.copy(updatedAt = stamp))
    }

    fun medication(m: Medication) {
        require(
            m.name.isNotBlank() &&
                m.stockUnit.isNotBlank() &&
                m.dosageForm.isNotBlank() &&
                m.lowStockThreshold >= 0
        )
        state.medication
            .find { it.id == m.id }
            ?.let { require(it.stockUnit == m.stockUnit && it.updatedAt == m.updatedAt) }
        dao.save(m.copy(updatedAt = stamp))
        if (m.archivedAt != null)
            state.medicationSchedule.filter { it.medicationId == m.id }.forEach { stop(it, true) }
    }

    fun profile(p: Profile) {
        require(p.name.isNotBlank())
        if (p.archivedAt != null) {
            require(state.profile.any { it.id != p.id && it.archivedAt == null })
            state.medicationSchedule.filter { it.profileId == p.id }.forEach { stop(it, true) }
        }
        dao.save(p.copy(updatedAt = stamp))
    }

    fun createMedication(m: Medication, first: MedicationPackage?) {
        require(state.medication.none { it.id == m.id })
        medication(m)
        if (first != null) {
            require(first.medicationId == m.id)
            add(first)
        }
    }

    fun category(c: Category, delete: Boolean) {
        require(c.name.isNotBlank())
        if (!delete) {
            require(
                dao.category().none { it.id != c.id && it.name.normalized() == c.name.normalized() }
            )
            dao.save(c.copy(name = c.name.tidy(), updatedAt = stamp))
        } else {
            state.medication
                .filter { it.categoryId == c.id }
                .forEach { dao.save(it.copy(categoryId = null, updatedAt = stamp)) }
            dao.remove(c)
        }
    }

    fun location(l: StorageLocation, delete: Boolean) {
        require(l.name.isNotBlank())
        if (!delete) {
            require(
                dao.storageLocation().none {
                    it.id != l.id && it.name.normalized() == l.name.normalized()
                }
            )
            dao.save(l.copy(name = l.name.tidy(), updatedAt = stamp))
        } else {
            state.medicationPackage
                .filter { it.storageLocationId == l.id }
                .forEach { dao.save(it.copy(storageLocationId = null, updatedAt = stamp)) }
            dao.remove(l)
        }
    }

    fun shopping(item: ShoppingItem, delete: Boolean = false) {
        require(item.name.isNotBlank())
        if (delete) dao.remove(item) else dao.save(item.copy(updatedAt = stamp))
    }

    fun suggest(m: Medication) {
        if (state.shoppingItem.none { !it.purchased && it.medicationId == m.id })
            shopping(
                ShoppingItem(
                    medicationId = m.id,
                    name = m.name,
                    unit = m.stockUnit,
                    purchased = false,
                    createdAt = stamp,
                )
            )
    }

    fun add(p: MedicationPackage) {
        require(
            p.initialQuantity > 0 &&
                p.remainingQuantity == p.initialQuantity &&
                state.medicationPackage.none { it.id == p.id }
        )
        require(dao.medication().any { it.id == p.medicationId && it.archivedAt == null })
        validateOpening(p)
        p.until(now.zone)
        move(p.copy(remainingQuantity = 0), p.initialQuantity, "ADD")
    }

    private fun validateOpening(p: MedicationPackage) {
        require((p.status == "OPEN") == (p.openedAt != null) || p.status == "EMPTY")
        p.openedAt?.let { require(ZonedDateTime.parse(it).toInstant() <= now.toInstant()) }
        require(
            p.life == null ||
                (p.openedAt != null &&
                    p.life in 1..100000 &&
                    p.lifeUnit in listOf("HOURS", "DAYS", "MONTHS"))
        )
    }

    fun editPack(
        original: MedicationPackage,
        expiry: String?,
        batch: String?,
        place: String?,
        notes: String?,
        openedAt: String? = original.openedAt,
        life: Long? = original.life,
        lifeUnit: String? = original.lifeUnit,
    ) {
        require(original in state.medicationPackage && original.status != "DISCARDED")
        val edited =
            original.copy(
                expirationDate = expiry,
                expirationPrecision = expiry?.let { if (it.length == 7) "MONTH" else "DAY" },
                status =
                    if (original.status == "EMPTY") "EMPTY"
                    else if (openedAt == null) "SEALED" else "OPEN",
                openedAt = openedAt,
                life = life,
                lifeUnit = lifeUnit,
                batchNumber = batch,
                storageLocationId = place,
                notes = notes,
                updatedAt = stamp,
            )
        validateOpening(edited)
        edited.until(now.zone)
        dao.save(edited)
    }

    fun open(p: MedicationPackage, date: ZonedDateTime, life: Long?, unit: String) {
        require(
            state.medicationPackage.contains(p) &&
                p.status == "SEALED" &&
                date <= now &&
                (life == null || life in 1..100000)
        )
        dao.save(
            p.copy(
                status = "OPEN",
                openedAt = date.toString(),
                life = life,
                lifeUnit = unit,
                updatedAt = stamp,
            )
        )
    }

    fun adjust(p: MedicationPackage, value: Long, discard: Boolean, comment: String) {
        require(state.medicationPackage.contains(p) && p.status != "DISCARDED" && value >= 0)
        val type =
            when {
                discard -> if (p.expired(now)) "EXPIRED" else "DISCARD"
                value > p.remainingQuantity -> "REFILL"
                else -> "ADJUST"
            }
        move(
            p,
            if (discard) -p.remainingQuantity else value - p.remainingQuantity,
            type,
            notes = comment,
        )
    }

    private fun move(
        p: MedicationPackage,
        delta: Long,
        type: String,
        event: String? = null,
        reverse: String? = null,
        notes: String? = null,
    ) {
        val total = Math.addExact(p.remainingQuantity, delta)
        require(total >= 0)
        val status =
            when {
                type in listOf("DISCARD", "EXPIRED") || p.status == "DISCARDED" -> "DISCARDED"
                total == 0L -> "EMPTY"
                p.openedAt != null -> "OPEN"
                else -> "SEALED"
            }
        dao.save(p.copy(remainingQuantity = total, status = status, updatedAt = stamp))
        dao.save(
            StockMovement(
                medicationId = p.medicationId,
                packageId = p.id,
                intakeEventId = event,
                reversedMovementId = reverse,
                movementType = type,
                quantityDelta = delta,
                notes = notes,
                createdAt = stamp,
            )
        )
    }

    fun intake(
        e: IntakeEvent,
        status: String,
        chosen: String? = null,
        expiredConfirmed: Boolean = false,
    ) {
        val current = state.intakeEvent.find { it.id == e.id }
        if (current != null && current.status !in listOf("WAIT", "UNKNOWN")) return
        require(
            current?.copy(reminderAt = e.reminderAt, updatedAt = e.updatedAt) == e ||
                (current == null && e.scheduledAt == null)
        )
        require(
            e.quantity > 0 &&
                state.medication.single { it.id == e.medicationId }.stockUnit == e.unit
        )
        val portions =
            if (expiredConfirmed) {
                require(status == "TAKEN" && chosen != null)
                val pack = state.medicationPackage.single { it.id == chosen }
                require(pack.medicationId == e.medicationId && pack.expired(now))
                require(
                    pack.status in listOf("OPEN", "SEALED") && pack.remainingQuantity >= e.quantity
                )
                mapOf(pack to e.quantity)
            } else if (status == "TAKEN")
                allocate(
                    state.medicationPackage.filter {
                        it.medicationId == e.medicationId && (chosen == null || chosen == it.id)
                    },
                    now,
                    e.quantity,
                )
            else emptyMap()
        dao.save(
            e.copy(
                status = status,
                actualAt = if (status == "TAKEN") stamp else null,
                reminderAt = null,
                shortfall = status == "TAKEN" && portions.isEmpty(),
                updatedAt = stamp,
            )
        )
        portions.forEach { (p, q) -> move(p, -q, "USE", e.id) }
    }

    fun undo(e: IntakeEvent) {
        if (!state.intakeEvent.contains(e) || e.status !in listOf("TAKEN", "SKIP")) return
        state.stockMovement
            .filter { it.intakeEventId == e.id && it.movementType == "USE" }
            .forEach { m ->
                val pack = state.medicationPackage.single { it.id == m.packageId }
                move(pack, -m.quantityDelta, "UNDO", e.id, m.id)
                // Later physical disposal also covered the restored units.
                if (pack.status == "DISCARDED") {
                    move(
                        pack.copy(remainingQuantity = -m.quantityDelta),
                        m.quantityDelta,
                        "DISCARD",
                        e.id,
                    )
                }
            }
        dao.save(e.copy(status = "CANCEL", updatedAt = stamp))
    }

    fun stop(s: MedicationSchedule, archive: Boolean) =
        schedule(
            s.copy(active = false, archivedAt = if (archive) stamp else s.archivedAt),
            state.scheduleTime.filter { it.scheduleId == s.id }.map { it.localTime },
        )

    fun schedule(s: MedicationSchedule, times: List<String>) {
        require(
            s.quantity > 0 &&
                state.medication.single { it.id == s.medicationId }.stockUnit == s.unit
        )
        if (s.active) {
            require(state.medication.any { it.id == s.medicationId && it.archivedAt == null })
            require(state.profile.any { it.id == s.profileId && it.archivedAt == null })
        }
        val start = LocalDate.parse(s.startDate)
        require(s.endDate == null || LocalDate.parse(s.endDate) >= start)
        if (s.recurrenceType == "INTERVAL") require(s.configuration.toInt() in 1..3650)
        if (s.recurrenceType == "WEEK")
            require(s.configuration.split(",").all { it.toInt() in 1..7 })
        require(s.recurrenceType == "PRN" || times.isNotEmpty())
        dao.save(s.copy(updatedAt = stamp))
        if (s.active) generateSlots = true
        dao.clearTimes(s.id)
        times
            .map { LocalTime.parse(it).toString() }
            .distinct()
            .forEach {
                dao.save(
                    ScheduleTime(
                        scheduleId = s.id,
                        localTime = LocalTime.parse(it).toString(),
                        createdAt = stamp,
                    )
                )
            }
        state.intakeEvent
            .filter { it.scheduleId == s.id && it.status == "WAIT" }
            .forEach {
                dao.save(
                    it.copy(
                        status = if (it.scheduledAt!! >= stamp) "VOID" else "UNKNOWN",
                        reminderAt = null,
                        updatedAt = stamp,
                    )
                )
            }
    }

    fun refresh(resetZone: Boolean = false) {
        val bySlot = state.intakeEvent.associateBy { it.scheduleId to it.scheduledAt }
        val generated = mutableSetOf<Pair<String, Long>>()
        val midnight = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
        state.intakeEvent
            .filter {
                it.status == "WAIT" &&
                    (it.scheduledAt!! < midnight || resetZone && it.scheduledAt >= stamp)
            }
            .forEach {
                dao.save(
                    it.copy(
                        status = if (it.scheduledAt!! < midnight) "UNKNOWN" else "VOID",
                        reminderAt = null,
                        updatedAt = stamp,
                    )
                )
            }
        state.medicationSchedule
            .filter { it.active && it.archivedAt == null }
            .forEach { s ->
                val med = state.medication.single { it.id == s.medicationId }
                val person = state.profile.single { it.id == s.profileId }
                val times = state.scheduleTime.filter { it.scheduleId == s.id }
                for (offset in 0L..30L) {
                    val day = now.toLocalDate().plusDays(offset)
                    if (!s.matches(day)) continue
                    for (time in times) {
                        val at =
                            day.atTime(LocalTime.parse(time.localTime))
                                .atZone(now.zone)
                                .toInstant()
                                .toEpochMilli()
                        if (!generated.add(s.id to at)) continue
                        val old = bySlot[s.id to at]
                        if (
                            at < stamp ||
                                (old != null &&
                                    old.status != "VOID" &&
                                    !(resetZone && old.status == "WAIT"))
                        )
                            continue
                        dao.save(
                            IntakeEvent(
                                id = old?.id ?: uuid(),
                                scheduleId = s.id,
                                medicationId = med.id,
                                profileId = person.id,
                                scheduledAt = at,
                                quantity = s.quantity,
                                unit = s.unit,
                                status = "WAIT",
                                medicationNameSnapshot = med.name,
                                profileNameSnapshot = person.name,
                                shortfall = false,
                                reminderAt = if (s.notifyUser) at else null,
                                createdAt = stamp,
                            )
                        )
                    }
                }
            }
    }

    fun defer(e: IntakeEvent) {
        if (e.status == "WAIT")
            dao.save(
                e.copy(
                    reminderAt = stamp + 60000 * state.preferencesRow.single().repeatMinutes,
                    updatedAt = stamp,
                )
            )
    }
}
