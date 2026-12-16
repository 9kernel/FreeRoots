#!/usr/bin/env bash
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
if [[ -z "${JAVA_HOME:-}" && -x "$HOME/.local/lib/freeroots-jdk/bin/javac" ]]; then
  export JAVA_HOME="$HOME/.local/lib/freeroots-jdk"
fi
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
