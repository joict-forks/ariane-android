#!/usr/bin/env bash
# test.sh <upstream checkout>: all of upstream's unit tests, and those from our patches.
set -euo pipefail
cd "$1"
./gradlew --parallel --continue :app:testNonRoot_gameDebugUnitTest
