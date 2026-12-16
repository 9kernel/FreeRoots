# Database

Room exports schema version 1 under `app/schemas`. Its schema is the authoritative list of column names and SQLite types. The first distribution uses version 1 and has no prior public schema to migrate. Later releases must include explicit Room migrations and upgrade tests. Destructive fallback is disabled.

- **Tree** stores the UUID, sequence, identification, optional project/area/group link, GPS fields, initial measurements, health, recurrent watering fields and archival flag.
- **CareEvent** optionally references a tree and area. Corrections are appended with a `corrects` UUID. Aggregates exclude records superseded by explicit corrections.
- **Photo** holds the photo UUID, time and optional tree, event or area reference. JPEG files and the thumbnail cache reside in private storage.
- **Project**, **PlantingArea** and **PlantingBatch** organize the inventory. Group quantities and survival estimates remain independent of tree coordinates.
- **AudioNote** references a care event and an M4A file stored outside SQLite.
- **Species**, **ActivityPlan** and **RoutePoint** store the local catalog, explicit agenda activities and saved route origins or water points.

Queries index active tree locations, dates, scheduled care, parent identifiers, and event timestamps. Care updates combine event insertion and tree/agenda changes in a transaction. Backup restoration uses a transaction and keeps existing identifiers. The backup and GIS formats are documented separately.
