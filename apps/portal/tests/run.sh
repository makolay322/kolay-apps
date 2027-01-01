#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
D=$(mktemp -d)
trap 'find "$D" -depth -delete' EXIT
P=app/src/main/java/app/kolay/panel
javac -encoding UTF-8 -d "$D" "$P/Language.java" "$P/Json.java" "$P/Net.java" "$P/NtfyMsg.java" "$P/NtfyInbox.java" "$P/Tm.java" "$P/Palet.java" "$P/Verify.java" "$P/SelfUpdateVerifier.java" "$P/Kur.java" "$P/Kolay.java" tests/PureTest.java
java -cp "$D" app.kolay.panel.PureTest
