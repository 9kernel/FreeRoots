# Installation

On Debian x86-64, install or make available `curl`, `unzip`, `tar`, `sha256sum`, Git and Python 3, then run `scripts/setup-environment.sh --emulator`. The script installs a pinned JDK when needed and uses `~/Android/Sdk` unless the Android SDK path is supplied. Review licenses when prompted. `FREEROOTS_ACCEPT_ANDROID_LICENSES=1` automates acceptance in a provisioned CI environment.

For a manual setup, install Temurin/OpenJDK 21, use the [Android command-line tools](https://developer.android.com/studio#command-tools) and install `platforms;android-36`, `build-tools;35.0.0` and `platform-tools` with sdkmanager. To use an emulator, install `emulator` and `system-images;android-36;google_apis;x86_64` (or the system image matching your hardware). Set `ANDROID_HOME` and `JAVA_HOME` and add platform-tools to your PATH.

Create an emulator profile with `avdmanager create avd -n FreeRoots_API36 -k 'system-images;android-36;google_apis;x86_64'`. Boot with `emulator -avd FreeRoots_API36` and verify it with `adb devices`.
