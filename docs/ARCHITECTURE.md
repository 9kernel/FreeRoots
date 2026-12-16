# Architecture

The Kotlin/JVM `core` module implements geodesy, region tile indexing, unit conversion, recurrence, statistics primitives and route optimization. Android-specific infrastructure stays in a single Gradle `app` module. `FieldModel` is the activity ViewModel and coordinates Room transactions and local route state. Views use an XML shell and Material controls. Screen functions construct the relevant form, list, or field workflow and manage their lifecycle-bound jobs. Room owns the durable record state. DataStore stores network and backup preferences. WorkManager schedules reminders.

`field` contains native GPS/compass consumers, map and routing provider contracts, the GBIF adapter, and the notification worker. `storage` contains document import/export, validation, encryption, and photo management. Photos, SQLite, and regional tile packages use private directories.

See [ADR 0001](adr/0001-android-local-first.md), [ADR 0002](adr/0002-external-services.md), and [ADR 0003](adr/0003-portable-storage.md).
