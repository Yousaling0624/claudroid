#!/usr/bin/env bash
# Build the debug APK using whatever JDK/SDK the repo's setup script installed.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -d /c/dev-toolchain/jdk ]; then
  export JAVA_HOME='C:\dev-toolchain\jdk'
  export ANDROID_HOME='C:\dev-toolchain\sdk'
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi

# WSL: delegate to the Windows JDK 25 / SDK helper instead of Linux Java.
if grep -qiE '(microsoft|wsl)' /proc/version 2>/dev/null \
   && [ -x "$HOME/bot/bin/wsl-gradle.sh" ]; then
  exec "$HOME/bot/bin/wsl-gradle.sh" "${@:-assembleDebug}"
fi

./gradlew "${@:-assembleDebug}"
echo
echo "APK: app/build/outputs/apk/debug/app-debug.apk"
ls -la app/build/outputs/apk/debug/*.apk 2>/dev/null || true
