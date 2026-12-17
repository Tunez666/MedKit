package com.tunez.medkit.domain

import com.tunez.medkit.data.*
import java.time.*
import java.time.temporal.ChronoUnit

fun String.tidy() = trim().replace(Regex("""\s+"""), " ")

fun String.normalized() = tidy().lowercase()

fun List<MedicationPackage>.physical() =
    filter { it.status != "DISCARDED" }.sumOf { it.remainingQuantity }

fun amount(text: String, zero: Boolean = false): Long =
    text
        .trim()
        .replace(',', '.')
        .also { require(it.matches(Regex("[0-9]{1,9}([.][0-9]{1,3})?"))) }
        .toBigDecimal()
        .movePointRight(3)
        .longValueExact()
        .also { require(zero || it > 0) }

fun Long.display() =
    toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString().replace('.', ',')

fun MedicationPackage.until(zone: ZoneId): Instant? {
    val factory =
        expirationDate?.let {
            (if (expirationPrecision == "MONTH") YearMonth.parse(it).atEndOfMonth()
                else LocalDate.parse(it))
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
        }
    val opened =
        if (openedAt != null && life != null)
            ZonedDateTime.parse(openedAt)
                .plus(life, ChronoUnit.valueOf(requireNotNull(lifeUnit)))
                .toInstant()
        else null
    return listOfNotNull(factory, opened).minOrNull()
}

fun MedicationPackage.expired(now: ZonedDateTime) =
    until(now.zone)?.let { it <= now.toInstant() } == true

fun MedicationPackage.available(now: ZonedDateTime) =
    status in listOf("SEALED", "OPEN") && !expired(now) && !(openedAt != null && life == null)

fun allocate(
    packs: List<MedicationPackage>,
    now: ZonedDateTime,
    quantity: Long,
): Map<MedicationPackage, Long> {
    require(quantity > 0)
    var left = quantity
    val result = linkedMapOf<MedicationPackage, Long>()
    for (pack in
        packs
            .filter { it.available(now) }
            .sortedWith(
                compareBy<MedicationPackage> { it.expirationDate == null }
                    .thenBy { it.until(now.zone) ?: Instant.MAX }
                    .thenBy { it.createdAt }
                    .thenBy { it.id }
            )) {
        val portion = minOf(left, pack.remainingQuantity)
        if (portion > 0) result[pack] = portion
        left -= portion
        if (left == 0L) return result
    }
    return emptyMap()
}

fun MedicationSchedule.matches(date: LocalDate): Boolean {
    val start = LocalDate.parse(startDate)
    if (
        !active ||
            archivedAt != null ||
            date < start ||
            (endDate != null && date > LocalDate.parse(endDate))
    )
        return false
    return when (recurrenceType) {
        "DAILY" -> true
        "WEEK" -> date.dayOfWeek.value.toString() in configuration.split(",")
        "INTERVAL" -> ChronoUnit.DAYS.between(start, date) % configuration.toLong() == 0L
        else -> false
    }
}

fun Snapshot.packs(m: Medication) = medicationPackage.filter { it.medicationId == m.id }

fun List<MedicationPackage>.total(time: ZonedDateTime) =
    filter { it.available(time) }.sumOf { it.remainingQuantity }

class Overview(snapshot: Snapshot, time: ZonedDateTime) {
    val meds = snapshot.medication.filter { it.archivedAt == null }
    private val byDrug = snapshot.medicationPackage.groupBy { it.medicationId }
    val packs =
        meds
            .flatMap { byDrug[it.id].orEmpty() }
            .filter { it.remainingQuantity > 0 && it.status != "DISCARDED" }
    val low = meds.filter { byDrug[it.id].orEmpty().physical() <= it.lowStockThreshold }
    private val limit = time.plusDays(snapshot.preferencesRow.single().warningDays).toInstant()
    val urgent =
        packs
            .filter { p ->
                p.expirationDate == null ||
                    p.until(time.zone)?.let { it <= limit } != false ||
                    p.openedAt != null && p.life == null
            }
            .sortedBy { it.until(time.zone) }
    val expired = urgent.count { it.expired(time) }
    val next = snapshot.intakeEvent.filter { it.status == "WAIT" }.minByOrNull { it.scheduledAt!! }
}
