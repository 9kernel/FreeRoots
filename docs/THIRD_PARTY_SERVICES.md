# Third-party services and licenses

| Component or service | License or relationship | Data exposure |
|---|---|---|
| AndroidX, Room, WorkManager, DataStore, Kotlin, Kotlin Serialization, Material Components | Apache 2.0 | On-device app features |
| MapLibre Native Android | BSD 2-Clause and bundled notices | Local overlay and optional tile/style requests |
| OpenFreeMap, OpenMapTiles, OpenStreetMap | Provider terms, style/source-specific notices and OSM ODbL data attribution | Viewport-derived requests after user activation |
| GBIF species suggestions | GBIF data terms; backbone taxonomy is CC0 | Typed scientific-name query on demand |
| BRouter | MIT, optional independently installed application | Selected route coordinates through Android IPC |
| Configured routing server | Publisher or operator terms | Selected route coordinates after confirmation |
| Android document providers | Chosen by the user | Contents of the selected document or export |
| MADLAD-400/CTranslate2 | Apache 2.0 and MIT respectively, development-time tooling | Translation inference ran locally |

Notice copies are under [third-party](third-party/). The runtime dependency inventory and scan reports accompany release artifacts.

[MapLibre Android notices](https://github.com/maplibre/maplibre-native/blob/main/platform/android/LICENSE.md) · [OpenFreeMap terms](https://openfreemap.org/tos/) · [GBIF terms](https://www.gbif.org/terms) · [BRouter MIT license](https://github.com/abrensch/brouter/blob/master/LICENSE)
