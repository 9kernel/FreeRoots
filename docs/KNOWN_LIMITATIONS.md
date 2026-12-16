# Known limitations in 0.1.0

- Translation catalogs need native-speaker review, especially terminology and plural grammar for less tested locales.
- First-run onboarding, removable demo projects, fixed landscape photo points, photo revisit schedules with an automatic series, and landscape-specific galleries remain open.
- Primary field photos use Android's native camera app through a content URI. CameraX preview is outside this build.
- Group watering and linked inventory groups, configurable seasonal rules, a flexible care recurrence engine, and individual maintenance-time recording remain incomplete.
- SQLite backup/export materializes inventory JSON in memory. Large encrypted backups have a 64 MB policy limit and require ample disk for staging.
- Map rendering limits tree overlays, offline basemaps use simplified road/water/landcover styling, and imported map support covers raster MBTiles. The native map source needs continued verification with varied packages and low-memory devices.
- Route optimization uses straight-line costs. BRouter or an optional compatible HTTPS provider may supply road geometry, but neither physical route quality nor actual road-cost ordering is validated. Transport times are illustrative.
- No global taxonomy bundle, vernacular-name translations, or ecological suitability classifications are included. GBIF suggestions can be saved as local species.
- Exports support inventory and selected tree groups and routes. Standalone reports for every requested entity, full tree-group interchange semantics, comparative growth plots and multi-decade data endurance testing remain open.
- Physical GPS/compass accuracy, real battery use, low-storage fault recovery, TalkBack on a phone, and signed-store distribution require further verification.
