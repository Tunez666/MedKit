package com.tunez.medkit

import androidx.room.Room
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.time.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, manifest = Config.NONE)
class LedgerTest {
    private lateinit var db: Cabinet
    private lateinit var repo: Repository
    private val m =
        Medication(
            name = "A",
            dosageForm = "B",
            stockUnit = "u",
            lowStockThreshold = 0,
            createdAt = 1,
        )

    private fun snapshot() = db.ledger().snapshot()

    @Before
    fun init() {
        db =
            Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), Cabinet::class.java)
                .allowMainThreadQueries()
                .build()
        repo = Repository(db, Clock.fixed(Instant.parse("2025-01-01T10:00:00Z"), ZoneOffset.UTC))
        repo.write {
            initialize("P")
            medication(m)
        }
        repo.write {
            medication(state.medication.single().copy(name = "New"))
            for (month in listOf("2026-03", "2026-01", "2024-01")) {
                add(
                    MedicationPackage(
                        medicationId = m.id,
                        initialQuantity = 1000,
                        remainingQuantity = 1000,
                        expirationPrecision = "MONTH",
                        expirationDate = month,
                        status = "SEALED",
                        createdAt = stamp,
                    )
                )
            }
        }
        repo.write {
            schedule(
                MedicationSchedule(
                    medicationId = m.id,
                    profileId = state.profile.single().id,
                    quantity = 1500,
                    unit = "u",
                    recurrenceType = "DAILY",
                    configuration = "",
                    startDate = now.toLocalDate().toString(),
                    active = true,
                    notifyUser = true,
                    createdAt = stamp,
                ),
                listOf("09:00", "09:00"),
            )
        }
        repo.write { refresh() }
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun confirmAndUndo() {
        val e = snapshot().intakeEvent.first()
        repeat(2) { repo.write { intake(e, "TAKEN") } }
        val d = snapshot()
        assertEquals(2, d.stockMovement.count { it.movementType == "USE" })
        assertEquals(1500L, d.medicationPackage.sumOf { it.remainingQuantity })
        val taken = d.intakeEvent.single { it.id == e.id }
        repeat(2) { repo.write { undo(taken) } }
        assertEquals(3000L, snapshot().medicationPackage.sumOf { it.remainingQuantity })
        assertEquals(2, snapshot().stockMovement.count { it.movementType == "UNDO" })
    }

    @Test
    fun rollbackAndShortfall() {
        val e = snapshot().intakeEvent.first()
        assertTrue(
            runCatching {
                    repo.write {
                        intake(e, "TAKEN")
                        error("abort")
                    }
                }
                .isFailure
        )
        assertEquals(3000L, snapshot().medicationPackage.sumOf { it.remainingQuantity })
        repo.write { intake(e.copy(id = uuid(), scheduledAt = null, quantity = 3001), "TAKEN") }
        assertTrue(snapshot().intakeEvent.single { it.status == "TAKEN" }.shortfall)
        assertEquals(3000L, snapshot().medicationPackage.sumOf { it.remainingQuantity })
    }

    @Test
    fun rescheduleAndArchive() {
        val original = snapshot()
        repo.write { refresh() }
        assertEquals(original.intakeEvent.size, snapshot().intakeEvent.size)
        repo.write { intake(original.intakeEvent.first(), "TAKEN") }
        repo.write {
            schedule(state.medicationSchedule.single().copy(quantity = 200), listOf("11:30"))
        }
        repo.write { refresh() }
        assertTrue(
            snapshot().intakeEvent.filter { it.status == "WAIT" }.all { it.quantity == 200L }
        )
        repo.write { medication(state.medication.single().copy(archivedAt = stamp)) }
        val event = snapshot().intakeEvent.single { it.status == "TAKEN" }
        assertEquals("New", event.medicationNameSnapshot)
        assertEquals(1500L, event.quantity)
    }

    @Test
    fun restore() {
        val json = JSONObject(db.exportJson().decodeToString())
        val original = snapshot()
        db.replace(null)
        db.replace(json)
        assertEquals(original, snapshot())
        json.getJSONArray("MedicationPackage").getJSONObject(0).put("medicationId", uuid())
        assertTrue(runCatching { db.replace(json) }.isFailure)
        assertEquals(original, snapshot())
    }

    @Test
    fun migrateFromOne() {
        val context = RuntimeEnvironment.getApplication()
        val name = "migration.db"
        context.deleteDatabase(name)
        val schema =
            JSONObject(
                requireNotNull(
                        javaClass.getResourceAsStream("/com.tunez.medkit.data.Cabinet/1.json")
                    )
                    .bufferedReader()
                    .readText()
            )
        context.openOrCreateDatabase(name, 0, null).use { sqlite ->
            val entities = schema.getJSONObject("database").getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                fun execute(obj: JSONObject) {
                    sqlite.execSQL(
                        obj.getString("createSql")
                            .replace("\${TABLE_NAME}", entity.getString("tableName"))
                    )
                }
                execute(entity)
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) execute(indices.getJSONObject(j))
            }
            sqlite.execSQL(
                "INSERT INTO Category(id,name,createdAt,updatedAt) VALUES('test','kept',1,1)"
            )
            sqlite.version = 1
        }
        val migrated =
            Room.databaseBuilder(context, Cabinet::class.java, name)
                .allowMainThreadQueries()
                .addMigrations(migration1To2)
                .build()
        try {
            assertEquals("kept", migrated.ledger().category().single().name)
            assertEquals(2, migrated.openHelper.readableDatabase.version)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun undoAfterDisposalKeepsDiscardedStockUnavailable() {
        val event = snapshot().intakeEvent.first()
        repo.write { intake(event, "TAKEN") }
        val used = snapshot().medicationPackage.single { it.remainingQuantity == 500L }
        repo.write { adjust(used, 0, true, "") }
        repo.write { undo(state.intakeEvent.single { it.id == event.id }) }
        val result = snapshot()
        assertEquals(0L, result.medicationPackage.single { it.id == used.id }.remainingQuantity)
        assertEquals(
            0L,
            result.stockMovement.filter { it.packageId == used.id }.sumOf { it.quantityDelta },
        )
    }

    @Test
    fun metadataEditPreservesQuantitiesAndHistory() {
        val before = snapshot()
        val pack = before.medicationPackage.first()
        repo.write { editPack(pack, "2030-04", "B", null, "note") }
        val after = snapshot()
        val updated = after.medicationPackage.single { it.id == pack.id }
        assertEquals("B", updated.batchNumber)
        assertEquals(pack.remainingQuantity, updated.remainingQuantity)
        assertEquals(before.stockMovement, after.stockMovement)
        assertTrue(
            runCatching { repo.write { editPack(pack, "2030-05", null, null, null) } }.isFailure
        )
    }

    @Test
    fun atomicCreationAndPhysicalTotals() {
        val med = m.copy(id = uuid())
        val pack =
            MedicationPackage(
                medicationId = med.id,
                initialQuantity = 30000,
                remainingQuantity = 30000,
                status = "OPEN",
                openedAt = repo.now().minusHours(2).toString(),
                expirationDate = "2030-01",
                expirationPrecision = "MONTH",
                createdAt = 1,
            )
        val before = snapshot()
        assertTrue(
            runCatching { repo.write { createMedication(med, pack.copy(remainingQuantity = -1)) } }
                .isFailure
        )
        assertEquals(before, snapshot())
        repo.write { createMedication(med, pack) }
        val state = snapshot()
        assertEquals(30000L, state.packs(med).physical())
        assertTrue(state.packs(med).single().hasStock())
        assertFalse(med in Overview(state, repo.now()).low)
        assertTrue(pack.id in Overview(state, repo.now()).urgent.map { it.id })
        assertEquals(30000L, state.stockMovement.single { it.packageId == pack.id }.quantityDelta)
        repo.write {
            editPack(
                state.packs(med).single(),
                pack.expirationDate,
                null,
                null,
                null,
                pack.openedAt,
                3L,
                "HOURS",
            )
        }
        assertEquals(30000L, snapshot().packs(med).physical())
        assertEquals(state.stockMovement, snapshot().stockMovement)
        val future = m.copy(id = uuid())
        repo.write { createMedication(future, null) }
        assertTrue(snapshot().packs(future).isEmpty())
    }

    @Test
    fun noDuplicateReferences() {
        repo.write { category(Category(name = "  First   Aid ", createdAt = stamp), false) }
        assertTrue(
            runCatching {
                    repo.write { category(Category(name = "first aid", createdAt = stamp), false) }
                }
                .isFailure
        )
        assertEquals("First Aid", snapshot().category.single().name)
        repo.write { location(StorageLocation(name = "A", createdAt = stamp), false) }
        assertTrue(
            runCatching {
                    repo.write { location(StorageLocation(name = " a ", createdAt = stamp), false) }
                }
                .isFailure
        )
    }

    @Test
    fun simultaneousConfirmation() {
        val e = snapshot().intakeEvent.first()
        val threads = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            val barrier = java.util.concurrent.CyclicBarrier(2)
            val jobs =
                List(2) {
                    threads.submit {
                        barrier.await()
                        repo.write { intake(e, "TAKEN") }
                    }
                }
            jobs.forEach { it.get(10, java.util.concurrent.TimeUnit.SECONDS) }
            assertEquals(1500L, snapshot().medicationPackage.physical())
            assertEquals(
                -1500L,
                snapshot()
                    .stockMovement
                    .filter { it.intakeEventId == e.id }
                    .sumOf { it.quantityDelta },
            )
        } finally {
            threads.shutdownNow()
        }
    }

    @Test
    fun fifteenWithoutDateDebitOnceAndReverse() {
        val med = m.copy(id = uuid())
        val pack =
            MedicationPackage(
                medicationId = med.id,
                initialQuantity = 15000,
                remainingQuantity = 15000,
                status = "SEALED",
                createdAt = 1,
            )
        repo.write { createMedication(med, pack) }
        val e =
            snapshot()
                .intakeEvent
                .first()
                .copy(
                    id = uuid(),
                    medicationId = med.id,
                    scheduleId = null,
                    scheduledAt = null,
                    quantity = 1000,
                )
        repeat(2) { repo.write { intake(e, "TAKEN") } }
        assertEquals(14000L, snapshot().packs(med).physical())
        val debit = snapshot().stockMovement.single { it.intakeEventId == e.id }
        assertEquals(pack.id, debit.packageId)
        val taken = snapshot().intakeEvent.single { it.id == e.id }
        repeat(2) { repo.write { undo(taken) } }
        assertEquals(15000L, snapshot().packs(med).physical())
        assertEquals(
            pack.id,
            snapshot().stockMovement.single { it.movementType == "UNDO" }.packageId,
        )
    }

    @Test
    fun openedWithUnknownLifetimeCanCoverRemainder() {
        val opened =
            MedicationPackage(
                medicationId = m.id,
                initialQuantity = 1000,
                remainingQuantity = 1000,
                status = "OPEN",
                openedAt = repo.now().minusDays(1).toString(),
                expirationDate = "2025-02",
                expirationPrecision = "MONTH",
                createdAt = 1,
            )
        repo.write { add(opened) }
        val before = snapshot().packs(m).associate { it.id to it.remainingQuantity }
        val e =
            snapshot().intakeEvent.first().copy(id = uuid(), scheduledAt = null, quantity = 2500)
        repeat(2) { repo.write { intake(e, "TAKEN") } }
        val after = snapshot()
        val pack = after.packs(m).single { it.id == opened.id }
        assertEquals(500L, pack.remainingQuantity)
        assertTrue(pack in Overview(after, repo.now()).urgent)
        assertEquals(3, after.stockMovement.count { it.intakeEventId == e.id })
        repo.write { undo(after.intakeEvent.single { it.id == e.id }) }
        assertEquals(before, snapshot().packs(m).associate { it.id to it.remainingQuantity })
    }

    @Test
    fun expiredManualDebitIsIdempotentAndReversible() {
        val expired = snapshot().medicationPackage.single { it.expired(repo.now()) }
        val e = snapshot().intakeEvent.first().copy(id = uuid(), scheduledAt = null, quantity = 500)
        val before = snapshot().medicationPackage
        repeat(2) { repo.write { intake(e, "TAKEN", expired.id) } }
        assertTrue(
            snapshot().medicationPackage.single { it.id == expired.id }.needsReview(repo.now())
        )
        assertEquals(
            500L,
            snapshot().medicationPackage.single { it.id == expired.id }.remainingQuantity,
        )
        val taken = snapshot().intakeEvent.single { it.id == e.id }
        repo.write { undo(taken) }
        assertEquals(
            before.associate { it.id to it.remainingQuantity },
            snapshot().medicationPackage.associate { it.id to it.remainingQuantity },
        )
    }

    @Test
    fun boundedScheduleRebuildsOncePerSlot() {
        repo.write {
            schedule(
                state.medicationSchedule
                    .single()
                    .copy(endDate = now.toLocalDate().plusDays(1).toString()),
                listOf("11:00", "11:00", "15:00"),
            )
        }
        repeat(2) { repo.write { refresh() } }
        val waiting = snapshot().intakeEvent.filter { it.status == "WAIT" }
        assertEquals(4, waiting.map { it.reminderAt }.distinct().size)
        assertEquals(4, waiting.size)
        repo.write { stop(state.medicationSchedule.single(), true) }
        assertTrue(snapshot().intakeEvent.none { it.reminderAt != null })
    }

    @Test
    fun manualPastDoseIsIndependentAndReversible() {
        val med = m.copy(id = uuid())
        repo.write {
            createMedication(
                med,
                MedicationPackage(
                    medicationId = med.id,
                    initialQuantity = 10000,
                    remainingQuantity = 10000,
                    status = "SEALED",
                    createdAt = stamp,
                ),
            )
        }
        repo.write {
            schedule(
                state.medicationSchedule.single().copy(id = uuid(), medicationId = med.id),
                listOf("18:00"),
            )
        }
        val slots = snapshot().intakeEvent
        val now = repo.now().toInstant().toEpochMilli()
        val past = now - 86400000
        val e =
            slots
                .first()
                .copy(
                    id = uuid(),
                    medicationId = med.id,
                    scheduledAt = null,
                    scheduleId = null,
                    reminderAt = null,
                    createdAt = now,
                    quantity = 1000,
                )
        val before = snapshot()
        assertTrue(runCatching { repo.write { intake(e, "TAKEN", manualAt = now + 1) } }.isFailure)
        assertEquals(before, snapshot())
        repeat(2) { repo.write { intake(e, "TAKEN", manualAt = past) } }
        val d = snapshot()
        assertEquals(slots, d.intakeEvent.filter { it.id != e.id })
        val entry = d.intakeEvent.single { it.id == e.id }
        assertEquals(past, entry.actualAt)
        assertEquals(now, entry.createdAt)
        assertEquals(now, d.stockMovement.single { it.intakeEventId == e.id }.createdAt)
        assertEquals(9000L, d.packs(med).physical())
        repeat(2) { repo.write { undo(entry) } }
        assertEquals(10000L, snapshot().packs(med).physical())
        assertEquals(past, snapshot().intakeEvent.single { it.id == e.id }.actualAt)
    }

    @Test
    fun reopenStableVersionTwoWithHistory() {
        val context = RuntimeEnvironment.getApplication()
        val name = "upgrade032.db"
        context.deleteDatabase(name)
        repo.write { intake(state.intakeEvent.first(), "TAKEN") }
        val original = snapshot()
        fun open() =
            Room.databaseBuilder(context, Cabinet::class.java, name)
                .allowMainThreadQueries()
                .addMigrations(migration1To2)
                .build()
        val source = open()
        try {
            source.replace(JSONObject(db.exportJson().decodeToString()))
        } finally {
            source.close()
        }
        val disk = open()
        try {
            assertEquals(2, disk.openHelper.readableDatabase.version)
            assertEquals(original, disk.ledger().snapshot())
        } finally {
            disk.close()
        }
    }
}
