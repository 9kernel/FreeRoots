#!/usr/bin/env bash
set -euo pipefail
root_dir=$(cd "$(dirname "$0")/.." && pwd)
source "$root_dir/scripts/local-env.sh"
if ! command -v javac >/dev/null || [[ "$(javac -version 2>&1)" != "javac 21."* ]]; then
  [[ "$(uname -s)-$(uname -m)" == Linux-x86_64 ]] || {
    echo "Install a JDK 21 for this platform and set JAVA_HOME." >&2
    exit 1
  }
  stage_jdk=$(mktemp -d)
  trap 'rm -rf "$stage_jdk"' EXIT
  jdk="$HOME/.local/lib/freeroots-jdk"
  url='https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz'
  curl --fail --location --retry 3 --silent --show-error "$url" -o "$stage_jdk/jdk.tgz"
  printf '%s  %s\n' bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e "$stage_jdk/jdk.tgz" | sha256sum -c
  mkdir -p "$jdk"
  tar -xzf "$stage_jdk/jdk.tgz" --strip-components=1 -C "$jdk"
  export JAVA_HOME="$jdk"
fi
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export ANDROID_HOME="$sdk"
version=13114758
manager="$sdk/cmdline-tools/$version/bin/sdkmanager"
if [[ ! -x "$manager" ]]; then
  work=$(mktemp -d)
  trap 'rm -rf "$work"' EXIT
  curl --fail --location --retry 3 --silent --show-error "https://dl.google.com/android/repository/commandlinetools-linux-${version}_latest.zip" -o "$work/tools.zip"
  unzip -q "$work/tools.zip" -d "$work"
  mkdir -p "$sdk/cmdline-tools"
  mv "$work/cmdline-tools" "$sdk/cmdline-tools/$version"
fi
packages=(platform-tools 'platforms;android-36' 'build-tools;35.0.0')
if [[ "${1:-}" == '--emulator' ]]; then
  packages+=(emulator 'system-images;android-36;google_apis;x86_64')
fi
if [[ "${FREEROOTS_ACCEPT_ANDROID_LICENSES:-}" == 1 ]]; then
  (set +o pipefail; yes | "$manager" --licenses)
fi
"$manager" "${packages[@]}"
