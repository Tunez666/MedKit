# Architecture

One Android application module targets API 36 and supports API 26+. The app process owns a Hilt singleton Room database, Repository and injected UTC Clock. The repository applies the current system zone when reading the clock. Tests can fix the instant.

* Room entities also act as immutable read models. Ledger uses synchronous calls inside IO dispatchers, receiver IO jobs or WorkManager. A transactional snapshot combines all tables for a consistent view. Room invalidation emits changes via Flow.
* Changes runs commands against one transaction snapshot. Issue one logical command per write. Methods must account for the snapshot predating all writes in that transaction. Arithmetic and recurrence rules live under domain.
* MainModel exposes StateFlow and dispatches writes. Compose reads snapshots and builds view projections. An activity scope keeps data shared across Navigation Compose destinations. DataStore owns only the device onboarding flag.
* Database commits precede external notifications. An interruption between commit and alarm reconciliation can delay reminders. The app start and periodic audit reconcile persistent state.
* There is no remote service. An eventual sync adapter needs conflict resolution for histories and deletions before enabling writes from another device.

The full snapshot and vertically scrolling content favor small local inventories. Replace unbounded lists with indexed paged projections before large-scale use. Do not fetch complete histories on the main thread.
