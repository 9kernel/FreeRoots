# Performance

Room instrumented tests populate 100,000 trees and 1,000,000 synthetic timeline events and measure dashboard aggregate, first tree list page, individual/global journal pages and spatial queries through the DAO. See `dist/performance-reports/room-api36.md` for captured timings.

The UI pages tree searches, events, photo timelines and species. Map display limits the initial feature collection and clusters markers. Images are resized before storage and previewed using thumbnails. Nearby search scans indexed latitude bounds pagewise and keeps a bounded nearest result set.

The benchmark reflects the host-backed Android 16 emulator and synthetic coordinates. It does not establish performance on older entry-level hardware, cold launch under memory pressure, a million-event backup, or decades of attached media.

## Physical Android 15 device

The same file-backed workload ran on the Xiaomi 23129RA5FL (API 35, 4 KiB pages). Population took 12.15 seconds. Warm medians were 130.95 ms for dashboard totals, 119.12 ms for the first inventory page, 1.34 ms for a per-tree timeline, 2.84 ms for the general timeline, and 13.72 ms for the indexed spatial query. See `dist/performance-reports/room-physical-api35.md`. The data was synthetic.
