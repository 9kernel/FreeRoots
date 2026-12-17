# Known limitations in 0.1.0

This list records the version before V2. The current limitations are in the [V2 report](V2_REPORT.md).

- Translation catalogs need native-speaker review, especially terminology and plural grammar for less tested locales.
- Removable demo projects remain open. Fixed photo points support local galleries and revisit reminders.
- Primary field photos use Android's native camera app through a content URI. CameraX preview is outside this build.
- Group watering applies schedules to selected trees and records each watering separately. Care activities support repeat intervals in days and individual duration. Linked inventory groups, configurable seasonal rules and weekday patterns for general care remain incomplete.
- SQLite backup/export materializes inventory JSON in memory. Large encrypted backups have a 64 MB policy limit and require ample disk for staging.
- Map rendering limits tree overlays, offline basemaps use simplified road/water/landcover styling, and imported map support covers raster MBTiles. The native map source needs continued verification with varied packages and low-memory devices.
- Road-distance ordering is opt-in and uses a bounded search of at most 24 provider route calculations. It may return a partial improvement. Physical route quality and real provider performance still require field verification. Transport times are illustrative.
- No global taxonomy bundle, vernacular-name translations, or ecological suitability classifications are included. GBIF suggestions can be saved as local species.
- Exports support inventory, selected tree groups, routes and structured project, area, journal, measurement and statistics reports. Reports omit media. Growth charts show monthly means using current species labels, so measured trees can differ between months. Individual tree comparisons use two selected measurements. Full tree-group interchange semantics and multi-decade data endurance testing remain open.
- Physical GPS/compass accuracy, real battery use, low-storage fault recovery, TalkBack on a phone, and signed-store distribution require further verification.
