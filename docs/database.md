# Database

Room exports exact columns, SQL types, foreign keys and indices to app/schemas/com.tunez.medkit.data.Cabinet. IDs are UUID strings. Instants use epoch milliseconds except openedAt, which preserves the original region and offset. Local dates, months and times use ISO text. All stock and intake quantities are integers in thousandths. Purchases store optional display text.

```mermaid
erDiagram
 Category o|--o{ Medication : groups
 StorageLocation o|--o{ MedicationPackage : contains
 Medication ||--o{ MedicationPackage : supplies
 Medication ||--o{ MedicationSchedule : specifies
 Profile ||--o{ MedicationSchedule : owns
 MedicationSchedule ||--o{ ScheduleTime : repeats
 MedicationSchedule o|--o{ IntakeEvent : generates
 Medication ||--o{ IntakeEvent : identifies
 Profile ||--o{ IntakeEvent : records
 Medication ||--o{ StockMovement : affects
 MedicationPackage ||--o{ StockMovement : tracks
 IntakeEvent o|--o{ StockMovement : consumes
 StockMovement o|--o| StockMovement : reverses
 Medication o|--o{ ShoppingItem : links
 PreferencesRow {
   string id PK
   string theme
   long warningDays
   long repeatMinutes
 }
```

All foreign keys restrict deletion. Category and location removal first nulls references. Profile and medication archival closes schedules and retains history. Events have a unique schedule and instant pair. Manual rows have no planned instant. VOID is an internal invalidated future slot. CANCEL is a user correction. WAIT becomes UNKNOWN after the local calendar day. Corrections append opposite movements.

A printed date includes the entire day or month. The exclusive boundary is the next local midnight. The earlier of this boundary and user-entered opening lifetime wins. Hours are elapsed time, days and months follow the opening zone calendar. Only sealed or opened packs with a positive quantity contribute to stock. Expiry affects warnings and ordering, never the ability to record consumption. The automatic ledger order puts non-expired complete dates first, then incomplete dates and finally expired packs. Effective deadline, creation time and UUID break ties within each group. A manual choice limits the operation to that pack. Insufficient stock never results in a partial debit. Reversals follow each original USE movement.

Version 1 establishes the tables. Version 2 makes the reversal reference unique. Duplicate historical reversals must be reviewed before migration. Never erase a database to resolve an upgrade error.

## Manual timestamps in 0.3.3

Schema 2 already separates actualAt, scheduledAt, createdAt and updatedAt. Manual entries have an independent UUID, null scheduledAt and a selected actualAt converted from the device zone at minute precision. Nonexistent local times are rejected. Overlaps prefer the current offset when applicable. The transaction verifies the instant against its clock and rejects a manual override of an existing event. Movement creation timestamps continue to describe ledger writes. Cancellation retains actualAt and appends compensation movements.
