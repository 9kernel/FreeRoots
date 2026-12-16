# Testing

Run `scripts/test.sh` for JVM domain tests. Start an Android device/emulator and use `scripts/test.sh --connected` for the Room, interoperability, media, UI and scale tests. Reports are produced by Gradle under each module's `build/reports` and collected in `dist` for the delivered build.

Instrumentation uses synthetic data in isolated stores. The Android 16 emulator can exercise camera, permission handling, simulated GPS, the map renderer, file picker, dark mode, pseudo-locales and RTL. Simulated positioning is independent from field validation on a phone. Coverage is measured with JaCoCo for the pure JVM module. UI and app-layer Android branches have no percentage assigned by that report.

See [performance](PERFORMANCE.md) and the [implementation status](IMPLEMENTATION_STATUS.md) for the tested conditions and outstanding device checks.

## Physical Android 15 device

The delivered APK installed and opened on a Xiaomi 23129RA5FL. Hardware and data tests used a temporary build with an isolated application ID so that the main FreeRoots inventory stayed separate. The six data, performance and notification instrumentation tests passed on-device. The device rejected the initial automatic ActivityScenario launch. The app’s main screens were exercised separately through native input. See `dist/test-reports/physical-phone/REPORT.md` for the exact scope and observed hardware results.
