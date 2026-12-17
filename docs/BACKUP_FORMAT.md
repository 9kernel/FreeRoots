# Backup and interchange formats

## Backup version 1

A full or media-free ZIP contains `manifest.json` with `{"format":"freeroots","version":1}`, `database/inventory.json`, optional `photos/<uuid>.jpg` and `audio/<uuid>.m4a`, and `checksums.json`. The latter maps entry paths to lowercase SHA-256 hashes. Media is re-encoded JPEG. The data snapshot uses stable UUIDs, ISO dates, Unix-millisecond event timestamps, decimal WGS84 coordinates, lengths in centimeters, altitude in meters, and water in liters. The schema export and Kotlin serializable inventories describe field names. Snapshot version 2 adds photo points and their photo links. Version 3 adds activity titles, recurrence and care duration. Version 4 adds tree groups and event links. Version 5 adds optional photo coordinates. Versions 1 through 4 remain importable.

A password-protected `.fre` file begins with the ASCII magic `FRE1`, 16 salt bytes, 12 nonce bytes, AES-256-GCM encrypted ZIP bytes and the 16-byte tag. JCA derives the key with 600,000 PBKDF2-HMAC-SHA256 iterations. Header bytes are authenticated as additional data. Encrypted ZIP operations currently cap the decrypted archive near 64 MB. Large collections may need a media-free encrypted backup plus separately managed photo copies. Plain ZIP imports reject unknown paths and enforce entry and aggregate bounds. Plain ZIP checksums detect corruption, while encrypted archives also authenticate content.

Import merges by UUID and retains existing records. The UI reports added and retained trees. Settings, active navigation state and downloaded map packages are independent of this portable inventory format.

## Open formats

- JSON uses the same versioned inventory snapshot with media references excluded. Optional coordinates and notes are controlled in the UI.
- CSV uses UTF-8, comma separators and quoted records with columns `id,name,scientific,date,health,latitude,longitude,notes`.
- GeoJSON writes a FeatureCollection of WGS84 points in longitude/latitude order or null geometry. Geographic imports accept point features.
- KML 2.2 uses Placemark/Point. GPX 1.1 uses waypoints. GPX routes export separately, as routed tracks or estimated waypoints.
- KML, GPX and GeoJSON imports use stable synthesized identifiers when UUIDs are unavailable. The importer accepts point inventory records. Paths and polygons remain supported by their native map tools.
