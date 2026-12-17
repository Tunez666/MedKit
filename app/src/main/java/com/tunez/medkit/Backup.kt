package com.tunez.medkit

import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.tunez.medkit.data.*
import com.tunez.medkit.domain.*
import java.io.*
import java.security.SecureRandom
import java.time.*
import javax.crypto.*
import javax.crypto.spec.*
import org.json.*

object Vault {
    private val header = "MEDKIT01".toByteArray()

    private fun cipher(password: CharArray, salt: ByteArray, iv: ByteArray, mode: Int): Cipher {
        val spec = PBEKeySpec(password, salt, 600000, 256)
        val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(secret.encoded, "AES"), GCMParameterSpec(128, iv))
            updateAAD(header)
        }
    }

    fun seal(password: CharArray, bytes: ByteArray): ByteArray {
        require(password.size >= 8)
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        return header + salt + iv + cipher(password, salt, iv, Cipher.ENCRYPT_MODE).doFinal(bytes)
    }

    fun unseal(password: CharArray, file: ByteArray): ByteArray {
        require(file.size >= 52 && file.copyOfRange(0, 8).contentEquals(header))
        return cipher(
                password,
                file.copyOfRange(8, 24),
                file.copyOfRange(24, 36),
                Cipher.DECRYPT_MODE,
            )
            .doFinal(file, 36, file.size - 36)
    }
}

private const val LIMIT = 8 * 1024 * 1024

fun Cabinet.exportJson(): ByteArray {
    val root = JSONObject().put("schema", 2)
    runInTransaction {
        for (table in tables) {
            val rows = JSONArray()
            openHelper.readableDatabase.query("SELECT * FROM " + table).use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    c.columnNames.forEachIndexed { i, name ->
                        row.put(
                            name,
                            when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                else -> c.getString(i)
                            },
                        )
                    }
                    rows.put(row)
                }
            }
            root.put(table, rows)
        }
    }
    return root.toString().toByteArray()
}

fun Cabinet.replace(root: JSONObject?) {
    require(root == null || root.getInt("schema") in 1..2)
    runInTransaction {
        val sql = openHelper.writableDatabase
        sql.execSQL("PRAGMA defer_foreign_keys=ON")
        tables.reversed().forEach { sql.execSQL("DELETE FROM " + it) }
        if (root != null) {
            for (table in tables) {
                val rows = root.getJSONArray(table)
                val names = sql.query("SELECT * FROM " + table + " LIMIT 0").use { it.columnNames }
                val insert =
                    "INSERT INTO " +
                        table +
                        " (" +
                        names.joinToString { "`" + it + "`" } +
                        ") VALUES (" +
                        names.joinToString { "?" } +
                        ")"
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    require(
                        java.util.UUID.fromString(row.getString("id")).toString() ==
                            row.getString("id")
                    )
                    sql.execSQL(
                        insert,
                        names
                            .map { row.get(it).takeUnless { v -> v === JSONObject.NULL } }
                            .toTypedArray(),
                    )
                }
            }
            sql.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) }
            validate(ledger().snapshot())
        }
    }
}

private fun validate(d: Snapshot) {
    val prefs = d.preferencesRow.single()
    require(
        prefs.warningDays in 0..3650 &&
            prefs.repeatMinutes in 1..1440 &&
            prefs.theme in listOf("0", "1", "2")
    )
    require(d.profile.all { it.color in listOf("0", "1", "2") && it.icon in listOf("0", "1", "2") })
    require(d.profile.any { it.archivedAt == null } && d.profile.all { it.name.isNotBlank() })
    val meds = d.medication.associateBy { it.id }
    require(
        meds.values.all {
            it.lowStockThreshold >= 0 && it.name.isNotBlank() && it.stockUnit.isNotBlank()
        }
    )
    val movements = d.stockMovement.groupBy { it.packageId }
    d.medicationPackage.forEach { p ->
        require(
            p.initialQuantity > 0 &&
                p.remainingQuantity >= 0 &&
                p.status in listOf("OPEN", "SEALED", "DISCARDED", "EMPTY")
        )
        require(
            p.life == null || p.life in 1..100000 && p.lifeUnit in listOf("HOURS", "DAYS", "MONTHS")
        )
        p.openedAt?.let { ZonedDateTime.parse(it) }
        p.until(ZoneOffset.UTC)
        val changes = movements.getValue(p.id)
        require(changes.all { it.medicationId == p.medicationId })
        require(
            changes.fold(0L) { n, m -> Math.addExact(n, m.quantityDelta) } == p.remainingQuantity
        )
    }
    val events = d.intakeEvent.associateBy { it.id }
    val entries = d.stockMovement.associateBy { it.id }
    d.stockMovement.forEach { movement ->
        movement.intakeEventId?.let { require(events.getValue(it).medicationId == movement.medicationId) }
        movement.reversedMovementId?.let {
            val original = entries.getValue(it)
            require(original.movementType == "USE" && movement.movementType == "UNDO")
            require(original.packageId == movement.packageId && original.intakeEventId == movement.intakeEventId)
            require(original.quantityDelta == -movement.quantityDelta)
        }
    }
    d.intakeEvent.filter { it.status == "TAKEN" }.forEach { event ->
        val uses = d.stockMovement.filter { it.intakeEventId == event.id && it.movementType == "USE" }
        require(uses.all { it.quantityDelta < 0 })
        require(uses.sumOf { it.quantityDelta } == if (event.shortfall) 0L else -event.quantity)
    }
    d.scheduleTime.forEach { LocalTime.parse(it.localTime) }
    d.medicationSchedule.forEach {
        val start = LocalDate.parse(it.startDate)
        require(it.endDate == null || LocalDate.parse(it.endDate) >= start)
        require(it.unit == meds.getValue(it.medicationId).stockUnit && it.quantity > 0)
        require(it.recurrenceType in listOf("PRN", "DAILY", "WEEK", "INTERVAL"))
        if (it.recurrenceType == "INTERVAL") require(it.configuration.toInt() in 1..3650)
        if (it.recurrenceType == "WEEK")
            require(it.configuration.split(",").all { day -> day.toInt() in 1..7 })
    }
    d.intakeEvent.forEach {
        require(it.quantity > 0 && it.unit == meds.getValue(it.medicationId).stockUnit)
        require(it.status in listOf("WAIT", "UNKNOWN", "SKIP", "TAKEN", "CANCEL", "VOID"))
        require(it.status != "WAIT" || it.scheduledAt != null)
        require(it.reminderAt == null || it.status == "WAIT")
    }
}

fun transfer(c: Context, db: Cabinet, uri: Uri, password: CharArray, restore: Boolean) {
    try {
        if (restore) {
            val file =
                requireNotNull(c.contentResolver.openInputStream(uri)).use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        require(out.size() + n <= LIMIT)
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
            db.replace(JSONObject(Vault.unseal(password, file).decodeToString()))
        } else {
            val file = Vault.seal(password, db.exportJson())
            require(file.size <= LIMIT)
            requireNotNull(c.contentResolver.openOutputStream(uri, "wt")).use { it.write(file) }
        }
    } finally {
        password.fill(' ')
    }
}
