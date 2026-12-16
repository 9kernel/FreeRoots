# Field reports

Reports are exported through Android's document picker or shared through its chooser. The export screen offers global journal, measurement and statistics reports. Project, area, journal and tree screens also offer reports scoped to the current record. Area scopes include descendants. Reports contain metadata and records without photo or audio files. Use a backup to preserve media and restore inventory.

## JSON

The document has `format: "freeroots-report"`, `version: 1`, `kind`, an ISO-8601 UTC `generatedAt`, the selected `scope` and the `includesLocation` and `includesNotes` flags. A project or area report includes `project`, `areas`, `batches`, `photoPoints`, `trees`, `events` and `plans`. A journal or measurement report has `events`. A statistics report has `statistics` with `trees`, `species`, `waterLitres`, `measurements`, `careMinutes`, and count maps named `health`, `plantingMonths` and `care`.

Record fields follow the Room inventory model. UUIDs and `corrects` links are retained. Event timestamps use Unix milliseconds, coordinates use WGS84 decimal degrees, lengths use centimeters and water uses liters. Statistics exclude superseded events and archived trees from tree counts. Reports are intended for analysis and are separate from the importable inventory and backup formats.

## CSV

Journal and measurement CSV files contain `id,treeId,areaId,kind,timestamp,amount,heightCm,diameterCm,corrects,latitude,longitude,notes,title,durationMinutes`. Timestamps use ISO-8601 UTC. Measurement reports include events with a height or diameter. Statistics use `category,label,value` rows and include care minutes. Fields are quoted and spreadsheet formula prefixes in text are escaped.

Coordinates and notes are omitted by default. The coordinate option also controls addresses, physical references, area geometry and camera bearings. The notes option also controls project descriptions and activity titles. Reports are staged privately before copying to the chosen destination. Large exports require free local storage and hold a consistent database transaction while staging.
