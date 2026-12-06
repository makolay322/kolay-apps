#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

./gradlew --no-daemon \
  -Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=512m" \
  -Dorg.gradle.workers.max=2 \
  :app:testDebugUnitTest :app:assembleRelease
