# FreeRoots

FreeRoots is an Android field notebook for planting records, care history, photos, and maintenance routes. It stores the inventory on the device and requires no account. It is inspired by long-term field record keeping, including the work of Brazilian urban planter Hélio da Silva.

- **Install** the debug APK using `adb install -r dist/freeroots-debug.apk`.
- **Build** with JDK 21 and Android SDK 36 using `scripts/setup-environment.sh` followed by `scripts/build.sh`.
- **Test** with `scripts/test.sh --connected` while an Android device or emulator is connected.
- **Use the field notebook** with the [user guide](docs/USER_GUIDE.md).
- **Review the current delivery** in [implementation status](docs/IMPLEMENTATION_STATUS.md), [known limitations](docs/KNOWN_LIMITATIONS.md), and [release preparation](docs/RELEASE.md).
- **Review V2** in the [implementation report](docs/V2_REPORT.md) and [validation results](docs/V2_BENCHMARKS.md).

The core is Kotlin/JVM. The Android app uses XML Views, Material Components, Room, WorkManager, DataStore, and MapLibre. External basemaps, GBIF lookup, and a user-configured HTTPS routing service are optional. Backups and exports use Android's document picker and sharing.

FreeRoots is distributed under the [Apache License 2.0](LICENSE). See [third-party services and licenses](docs/THIRD_PARTY_SERVICES.md) and the [privacy policy](PRIVACY.md).

The source is prepared for publication at [github.com/9kernel/FreeRoots](https://github.com/9kernel/FreeRoots). CI runs on every change. A passing commit on `main` is eligible for automated Play internal testing after the publisher configures signing and Play API secrets. Tagged releases publish signed APK/AAB assets on GitHub.
