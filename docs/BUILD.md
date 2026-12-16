# Build

Gradle Wrapper 8.13 verifies its distribution SHA-256. The app uses AGP 8.13.2, Kotlin 2.2.21, KSP 2.2.21-2.0.4, Android SDK 36 and Build Tools 35.0.0. The application supports Android 8.0/API 26 and later. Run the build with JDK 21. Application and core bytecode target JVM 17.

```sh
scripts/build.sh
scripts/test.sh --connected
scripts/lint.sh
scripts/generate-release.sh
```

The release script writes the debug APK, unsigned release APK, unsigned bundle and checksums to `dist/`. The AAB release step removes compiler-only resource comments and locations, packages entries deterministically and validates the result with a checksum-pinned bundletool 1.18.2. An offline rebuild in a separate checkout produced byte-identical release artifacts after this step. A debug keystore belongs to the local Android build setup. Release keys belong to the publisher.
