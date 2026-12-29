#!/bin/bash
# Baut Fox PS1 komplett: Emulator-Kern, Bibliothek, Demo und App. Laeuft auf GitHub (ubuntu-latest).
set -euo pipefail
ABIS="${ABIS:-arm64-v8a armeabi-v7a}"
LIBRETRODROID=ff29deb257cf835d20a44676f1c84c374778e855
PCSX=e18c57469424764a191275868fa292da5899cb42
hole() { # Adresse, Ordner, fester Stand
  if [ -d "native/$2/.git" ]; then return; fi
  git init -q "native/$2"; git -C "native/$2" remote add origin "$1"
  git -C "native/$2" fetch -q --depth 1 origin "$3"; git -C "native/$2" checkout -q FETCH_HEAD
  git -C "native/$2" submodule update -q --init --recursive --depth 1
}
hole https://github.com/Swordfish90/LibretroDroid LibretroDroid "$LIBRETRODROID"
hole https://github.com/libretro/pcsx_rearmed pcsx_rearmed "$PCSX"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-}}"
"$NDK/ndk-build" -C native/pcsx_rearmed/jni NDK_PROJECT_PATH=.. APP_BUILD_SCRIPT=Android.mk NDK_APPLICATION_MK=Application.mk \
  APP_ABI="$ABIS" APP_PLATFORM=android-24 NDK_LIBS_OUT=../libs NDK_OUT=../obj -j"$(nproc)"
mkdir -p www && cp index.html demo/FoxDemo.exe dschungel/FoxDschungel.exe www/
sed -i "s#__REPO__#${GITHUB_REPOSITORY:-__REPO__}#" www/index.html
npm install --no-audit --no-fund
npx cap add android
pip install pillow
python3 make-icons.py
node setup-android.js
npx cap sync android
cd android && chmod +x gradlew && ./gradlew assembleDebug --stacktrace
