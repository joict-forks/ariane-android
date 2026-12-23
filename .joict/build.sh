#!/usr/bin/env bash
# build.sh <upstream checkout> <dist dir>: the app as ariane-release.apk, for arm64-v8a
# (the NVIDIA Shield) only.
#
# BUILD_SECRETS_FILE (absent on pull requests) is JSON with the release signing key:
#   keystore_b64, keystore_password, key_alias, key_password
# Without it the build signs with a throwaway key: good enough to check that the
# patches compile, never published.
set -euo pipefail
src=$1 dist=$2
recipe=$(cd "$(dirname "$0")" && pwd)
abi=arm64-v8a
cd "$src"

base=$(tr -d '[:space:]' < "$recipe/base")
level=$(tr -d '[:space:]' < "$recipe/patch-level")

# Upstream's version code (1.2.3 -> 10203) with the patch level appended, so every
# release installs over the previous one: 1.2.3-joict4 -> 1020304.
[[ $base =~ ^v?([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || { echo "::error::cannot read a version from $base"; exit 1; }
code=$(( (BASH_REMATCH[1] * 10000 + BASH_REMATCH[2] * 100 + BASH_REMATCH[3]) * 100 + level ))
version="${base#v}-joict${level}"

# The workflow does not fetch submodules.
git submodule update --init --recursive --depth 1

gradle=app/build.gradle
line='include "x86", "x86_64", "armeabi-v7a", "arm64-v8a"'
grep -qF "$line" "$gradle" || { echo "::error::ABI list not found in $gradle"; exit 1; }
perl -pi -e "s/\Q$line\E/include \"$abi\"/" "$gradle"

# Surround passthrough needs FFmpeg's encoders; without them the app only plays PCM.
ndk=$(sed -n 's/.*ndkVersion *"\([^"]*\)".*/\1/p' "$gradle" | head -1)
if [ ! -d "$ANDROID_HOME/ndk/$ndk" ]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;$ndk" < <(yes) >/dev/null
fi
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/$ndk" ABIS=$abi app/src/main/jni/ptenc/build-ffmpeg.sh

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export ARIANE_KEYSTORE="$work/release.keystore"
if [ -n "${BUILD_SECRETS_FILE:-}" ]; then
  secret() { jq -er --arg k "$1" '.[$k]' "$BUILD_SECRETS_FILE"; }
  secret keystore_b64 | base64 --decode > "$ARIANE_KEYSTORE"
  ARIANE_KEYSTORE_PASSWORD=$(secret keystore_password)
  ARIANE_KEY_ALIAS=$(secret key_alias)
  ARIANE_KEY_PASSWORD=$(secret key_password)
  publish=true
else
  ARIANE_KEYSTORE_PASSWORD=check1 ARIANE_KEY_ALIAS=check ARIANE_KEY_PASSWORD=check1
  keytool -genkeypair -keystore "$ARIANE_KEYSTORE" -storepass check1 -keypass check1 -alias check \
    -keyalg RSA -keysize 2048 -validity 1 -dname CN=check >/dev/null
  publish=false
fi
export ARIANE_KEYSTORE_PASSWORD ARIANE_KEY_ALIAS ARIANE_KEY_PASSWORD

./gradlew --parallel :app:assembleNonRoot_gameRelease \
  -ParianeVersionName="$version" -ParianeVersionCode="$code"

apks=(app/build/outputs/apk/nonRoot_game/release/*.apk)
apk=${apks[0]}
test "${#apks[@]}" = 1 && test -s "$apk"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
"$tools/apksigner" verify --print-certs "$apk" | grep 'SHA-256'
"$tools/aapt2" dump badging "$apk" | grep '^package:'
unzip -l "$apk" > "$work/files"
grep -q "lib/$abi/libmoonlight-ptenc.so" "$work/files"
if [ "$publish" = true ]; then cp "$apk" "$dist/ariane-release.apk"; fi
