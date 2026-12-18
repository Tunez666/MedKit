package com.tunez.medkit

import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    private val now = ZonedDateTime.parse("2024-01-31T12:00+03:00[Europe/Moscow]")
    private val pack =
        MedicationPackage(
            medicationId = "m",
            initialQuantity = 1000,
            remainingQuantity = 1000,
            expirationDate = "2024-02",
            expirationPrecision = "MONTH",
            status = "SEALED",
            createdAt = 0,
        )

    @Test
    fun precision() {
        assertEquals(500L, amount("0,5"))
        listOf("-1", "0", "0.0001", "1e10").forEach {
            assertTrue(runCatching { amount(it) }.isFailure)
        }
    }

    @Test
    fun expiration() {
        assertFalse(pack.expired(now.plusMonths(1)))
        assertTrue(pack.expired(now.plusMonths(1).plusDays(1)))
        listOf("HOURS", "DAYS", "MONTHS")
            .zip(listOf(now.plusHours(1), now.plusDays(1), now.plusMonths(1)))
            .forEach { (unit, end) ->
                val p =
                    pack.copy(openedAt = now.toString(), life = 1, lifeUnit = unit, status = "OPEN")
                assertEquals(end.toInstant(), p.until(now.zone))
                assertTrue(p.expired(end))
                assertTrue(p.hasStock())
                assertTrue(p.copy(life = null).needsReview(now))
                assertEquals(500L, allocate(listOf(p.copy(life = null)), now, 500).values.single())
            }
    }

    @Test
    fun allocation() {
        val late = pack.copy(id = "b", expirationDate = "2025-01")
        val packs = listOf(late, pack, pack.copy(id = "c", expirationDate = "2023-01"))
        assertEquals(mapOf(pack to 1000L, late to 500L), allocate(packs, now, 1500))
        assertTrue(allocate(packs, now, 3001).isEmpty())
    }

    @Test
    fun recurrence() {
        val s =
            MedicationSchedule(
                medicationId = "m",
                profileId = "p",
                quantity = 500,
                unit = "u",
                recurrenceType = "INTERVAL",
                configuration = "2",
                startDate = "2024-01-29",
                active = true,
                notifyUser = true,
                createdAt = 0,
            )
        assertTrue(s.matches(now.toLocalDate()))
        assertFalse(s.matches(now.toLocalDate().plusDays(1)))
        assertTrue(
            s.copy(recurrenceType = "WEEK", configuration = "3,5").matches(now.toLocalDate())
        )
    }

    @Test
    fun unknownAndExpiredStock() {
        val uncertain = pack.copy(expirationDate = null, expirationPrecision = null)
        val packs =
            listOf(
                uncertain,
                pack.copy(id = "2", expirationDate = "2023-12"),
                pack.copy(id = "3", status = "DISCARDED"),
            )
        assertEquals(2000L, packs.physical())
        assertEquals(2, packs.count { it.needsReview(now) })
        assertEquals(2, packs.count { it.hasStock() })
        assertEquals(2000L, allocate(packs, now, 2000).values.sum())
        assertEquals(mapOf(uncertain to 1L), allocate(packs, now, 1))
    }

    @Test
    fun unknownExpiryFollowsAllKnownDeadlines() {
        val unknown = pack.copy(id = "u", expirationDate = null, expirationPrecision = null)
        val later = pack.copy(id = "l", expirationDate = "2024-06")
        val packs = listOf(unknown, later, pack)
        assertEquals(listOf(pack, later), allocate(packs, now, 1500).keys.toList())
        assertEquals(listOf(pack, later, unknown), allocate(packs, now, 2500).keys.toList())
        assertTrue(allocate(packs, now, 3001).isEmpty())
    }

    @Test
    fun emptyAndDiscardedNeverDebit() {
        val excluded =
            listOf(
                pack.copy(status = "EMPTY"),
                pack.copy(status = "DISCARDED"),
                pack.copy(remainingQuantity = 0),
            )
        assertEquals(0L, excluded.physical())
        assertTrue(allocate(excluded, now, 1).isEmpty())
    }
}
