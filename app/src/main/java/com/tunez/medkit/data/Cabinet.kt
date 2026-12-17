package com.tunez.medkit.data

import androidx.room.*
import java.util.UUID

fun uuid() = UUID.randomUUID().toString()

@Entity(indices = [], foreignKeys = [])
data class Category(
    @PrimaryKey val id: String = uuid(),
    val name: String,
    val color: String? = null,
    val icon: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(indices = [], foreignKeys = [])
data class StorageLocation(
    @PrimaryKey val id: String = uuid(),
    val name: String,
    val description: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(indices = [], foreignKeys = [])
data class Profile(
    @PrimaryKey val id: String = uuid(),
    val name: String,
    val color: String,
    val icon: String,
    val archivedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices = [Index("categoryId")],
    foreignKeys =
        [
            ForeignKey(
                entity = Category::class,
                parentColumns = ["id"],
                childColumns = ["categoryId"],
            )
        ],
)
data class Medication(
    @PrimaryKey val id: String = uuid(),
    val name: String,
    val activeIngredient: String? = null,
    val manufacturer: String? = null,
    val dosageForm: String,
    val strength: String? = null,
    val stockUnit: String,
    val categoryId: String? = null,
    val lowStockThreshold: Long,
    val notes: String? = null,
    val gtin: String? = null,
    val archivedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices = [Index("medicationId"), Index("storageLocationId")],
    foreignKeys =
        [
            ForeignKey(
                entity = Medication::class,
                parentColumns = ["id"],
                childColumns = ["medicationId"],
            ),
            ForeignKey(
                entity = StorageLocation::class,
                parentColumns = ["id"],
                childColumns = ["storageLocationId"],
            ),
        ],
)
data class MedicationPackage(
    @PrimaryKey val id: String = uuid(),
    val medicationId: String,
    val serialNumber: String? = null,
    val batchNumber: String? = null,
    val initialQuantity: Long,
    val remainingQuantity: Long,
    val expirationDate: String? = null,
    val expirationPrecision: String? = null,
    val openedAt: String? = null,
    val life: Long? = null,
    val lifeUnit: String? = null,
    val storageLocationId: String? = null,
    val status: String,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices = [Index("medicationId"), Index("profileId")],
    foreignKeys =
        [
            ForeignKey(
                entity = Medication::class,
                parentColumns = ["id"],
                childColumns = ["medicationId"],
            ),
            ForeignKey(
                entity = Profile::class,
                parentColumns = ["id"],
                childColumns = ["profileId"],
            ),
        ],
)
data class MedicationSchedule(
    @PrimaryKey val id: String = uuid(),
    val medicationId: String,
    val profileId: String,
    val quantity: Long,
    val unit: String,
    val recurrenceType: String,
    val configuration: String,
    val startDate: String,
    val endDate: String? = null,
    val notes: String? = null,
    val active: Boolean,
    val notifyUser: Boolean,
    val archivedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices = [Index("scheduleId"), Index(value = ["scheduleId", "localTime"], unique = true)],
    foreignKeys =
        [
            ForeignKey(
                entity = MedicationSchedule::class,
                parentColumns = ["id"],
                childColumns = ["scheduleId"],
            )
        ],
)
data class ScheduleTime(
    @PrimaryKey val id: String = uuid(),
    val scheduleId: String,
    val localTime: String,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices =
        [
            Index("scheduleId"),
            Index("medicationId"),
            Index("profileId"),
            Index(value = ["scheduleId", "scheduledAt"], unique = true),
            Index("reminderAt"),
        ],
    foreignKeys =
        [
            ForeignKey(
                entity = MedicationSchedule::class,
                parentColumns = ["id"],
                childColumns = ["scheduleId"],
            ),
            ForeignKey(
                entity = Medication::class,
                parentColumns = ["id"],
                childColumns = ["medicationId"],
            ),
            ForeignKey(
                entity = Profile::class,
                parentColumns = ["id"],
                childColumns = ["profileId"],
            ),
        ],
)
data class IntakeEvent(
    @PrimaryKey val id: String = uuid(),
    val scheduleId: String? = null,
    val medicationId: String,
    val profileId: String,
    val scheduledAt: Long? = null,
    val actualAt: Long? = null,
    val quantity: Long,
    val unit: String,
    val status: String,
    val medicationNameSnapshot: String,
    val profileNameSnapshot: String,
    val shortfall: Boolean,
    val reminderAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices =
        [
            Index("medicationId"),
            Index("packageId"),
            Index("intakeEventId"),
            Index(value = ["reversedMovementId"], unique = true),
        ],
    foreignKeys =
        [
            ForeignKey(
                entity = Medication::class,
                parentColumns = ["id"],
                childColumns = ["medicationId"],
            ),
            ForeignKey(
                entity = MedicationPackage::class,
                parentColumns = ["id"],
                childColumns = ["packageId"],
            ),
            ForeignKey(
                entity = IntakeEvent::class,
                parentColumns = ["id"],
                childColumns = ["intakeEventId"],
            ),
            ForeignKey(
                entity = StockMovement::class,
                parentColumns = ["id"],
                childColumns = ["reversedMovementId"],
            ),
        ],
)
data class StockMovement(
    @PrimaryKey val id: String = uuid(),
    val medicationId: String,
    val packageId: String,
    val intakeEventId: String? = null,
    val reversedMovementId: String? = null,
    val movementType: String,
    val quantityDelta: Long,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    indices = [Index("medicationId")],
    foreignKeys =
        [
            ForeignKey(
                entity = Medication::class,
                parentColumns = ["id"],
                childColumns = ["medicationId"],
            )
        ],
)
data class ShoppingItem(
    @PrimaryKey val id: String = uuid(),
    val medicationId: String? = null,
    val name: String,
    val quantity: String? = null,
    val unit: String? = null,
    val notes: String? = null,
    val purchased: Boolean,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(indices = [], foreignKeys = [])
data class PreferencesRow(
    @PrimaryKey val id: String = uuid(),
    val theme: String,
    val warningDays: Long,
    val repeatMinutes: Long,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

data class Snapshot(
    val category: List<Category>,
    val storageLocation: List<StorageLocation>,
    val profile: List<Profile>,
    val medication: List<Medication>,
    val medicationPackage: List<MedicationPackage>,
    val medicationSchedule: List<MedicationSchedule>,
    val scheduleTime: List<ScheduleTime>,
    val intakeEvent: List<IntakeEvent>,
    val stockMovement: List<StockMovement>,
    val shoppingItem: List<ShoppingItem>,
    val preferencesRow: List<PreferencesRow>,
)

@Dao
abstract class Ledger {
    @Query("SELECT * FROM Category") abstract fun category(): List<Category>

    @Upsert abstract fun save(value: Category)

    @Query("SELECT * FROM StorageLocation") abstract fun storageLocation(): List<StorageLocation>

    @Upsert abstract fun save(value: StorageLocation)

    @Query("SELECT * FROM Profile") abstract fun profile(): List<Profile>

    @Upsert abstract fun save(value: Profile)

    @Query("SELECT * FROM Medication") abstract fun medication(): List<Medication>

    @Upsert abstract fun save(value: Medication)

    @Query("SELECT * FROM MedicationPackage")
    abstract fun medicationPackage(): List<MedicationPackage>

    @Upsert abstract fun save(value: MedicationPackage)

    @Query("SELECT * FROM MedicationSchedule")
    abstract fun medicationSchedule(): List<MedicationSchedule>

    @Upsert abstract fun save(value: MedicationSchedule)

    @Query("SELECT * FROM ScheduleTime") abstract fun scheduleTime(): List<ScheduleTime>

    @Upsert abstract fun save(value: ScheduleTime)

    @Query("SELECT * FROM IntakeEvent") abstract fun intakeEvent(): List<IntakeEvent>

    @Upsert abstract fun save(value: IntakeEvent)

    @Query("SELECT * FROM StockMovement") abstract fun stockMovement(): List<StockMovement>

    @Upsert abstract fun save(value: StockMovement)

    @Query("SELECT * FROM ShoppingItem") abstract fun shoppingItem(): List<ShoppingItem>

    @Upsert abstract fun save(value: ShoppingItem)

    @Query("SELECT * FROM PreferencesRow") abstract fun preferencesRow(): List<PreferencesRow>

    @Upsert abstract fun save(value: PreferencesRow)

    @Delete abstract fun remove(value: ShoppingItem)

    @Delete abstract fun remove(value: Category)

    @Delete abstract fun remove(value: StorageLocation)

    @Query("DELETE FROM ScheduleTime WHERE scheduleId=:id") abstract fun clearTimes(id: String)

    @Transaction
    open fun snapshot() =
        Snapshot(
            category(),
            storageLocation(),
            profile(),
            medication(),
            medicationPackage(),
            medicationSchedule(),
            scheduleTime(),
            intakeEvent(),
            stockMovement(),
            shoppingItem(),
            preferencesRow(),
        )
}

val tables =
    arrayOf(
        "Category",
        "StorageLocation",
        "Profile",
        "Medication",
        "MedicationPackage",
        "MedicationSchedule",
        "ScheduleTime",
        "IntakeEvent",
        "StockMovement",
        "ShoppingItem",
        "PreferencesRow",
    )

@Database(
    entities =
        [
            Category::class,
            StorageLocation::class,
            Profile::class,
            Medication::class,
            MedicationPackage::class,
            MedicationSchedule::class,
            ScheduleTime::class,
            IntakeEvent::class,
            StockMovement::class,
            ShoppingItem::class,
            PreferencesRow::class,
        ],
    version = 2,
    exportSchema = true,
)
abstract class Cabinet : RoomDatabase() {
    abstract fun ledger(): Ledger
}

val migration1To2 =
    object : androidx.room.migration.Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("DROP INDEX index_StockMovement_reversedMovementId")
            db.execSQL(
                "CREATE UNIQUE INDEX index_StockMovement_reversedMovementId ON StockMovement(reversedMovementId)"
            )
        }
    }
