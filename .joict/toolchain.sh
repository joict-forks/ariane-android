#!/usr/bin/env bash
# toolchain.sh <upstream checkout>: the JDK upstream's own release workflow uses.
# The runner image has the Android SDK.
sed -n 's/^ *java-version: *\([0-9][0-9.]*\).*/java=\1/p' "$1/.github/workflows/release.yml" | head -1
