# Database

Room exports schema versions under `app/schemas`. They are the authoritative lists of column names and SQLite types. Version 2 adds photo points and photo links. Version 3 adds activity titles, recurrence and care duration. Version 4 adds tree groups and additional event links. Version 5 stores optional GPS coordinates extracted from photos. Explicit migrations cover versions 1 through 4. Destructive fallback is disabled.

- **Tree** stores the UUID, sequence, identification, optional project/area/group link, GPS fields, initial measurements, health, recurrent watering fields and archival flag.
- **CareEvent** optionally references a tree and area. Corrections are appended with a `corrects` UUID. Aggregates exclude records superseded by explicit corrections.
- **Photo** holds the photo UUID, time and optional tree, event or area reference and GPS coordinates. JPEG files and the thumbnail cache reside in private storage.
- **PhotoStation** holds a fixed viewpoint, optional coordinates, bearing and reminder schedule. **StationPhoto** links a photo to a viewpoint. Deleting a viewpoint removes its links and keeps the photos in the general gallery.
- **Project**, **PlantingArea** and **PlantingBatch** organize the inventory. Group quantities and survival estimates remain independent of tree coordinates.
- **AudioNote** references a care event and an M4A file stored outside SQLite.
- **Species**, **ActivityPlan** and **RoutePoint** store the local catalog, explicit agenda activities and saved route origins or water points.
- **ActivityPlan** records optional repeat intervals and a series UUID. Completing an occurrence marks it done and creates the next scheduled occurrence in the same transaction as its care event. **CareEvent** records optional elapsed minutes and a title.

Queries index active tree locations, dates, scheduled care, parent identifiers, and event timestamps. Care updates combine event insertion and tree/agenda changes in a transaction. Backup restoration uses a transaction and keeps existing identifiers. The backup and GIS formats are documented separately.
