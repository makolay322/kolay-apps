#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
P=app/src/main/java/app/kolay/panel
javac -encoding UTF-8 -d "$D" "$P/Json.java" "$P/Net.java" "$P/NtfyMsg.java" "$P/Tm.java" "$P/Verify.java" "$P/Kur.java" "$P/Kolay.java" tests/PureTest.java
java -cp "$D" app.kolay.panel.PureTest
tests/name.sh
