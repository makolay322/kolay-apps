#!/usr/bin/env bash
# Offline checks for tools/bump-version.sh (fake tags via KOLAY_TAGS, temp copy of the repo layout).
set -euo pipefail
SRC="$(cd "$(dirname "$0")" && pwd)/bump-version.sh"
T=$(mktemp -d); trap 'find "$T" -depth -delete' EXIT
mkdir -p "$T/tools" "$T/apps/x"; cp "$SRC" "$T/tools/"
fail=0
check() { # name, props-before, tags, month, expected props line
  printf '%s\n' "$2" | tr ';' '\n' > "$T/apps/x/version.properties"
  KOLAY_TAGS="$3" "$T/tools/bump-version.sh" x "$4" >/dev/null 2>&1
  got=$(tr '\n' ';' < "$T/apps/x/version.properties")
  if [ "$got" = "$5" ]; then echo "PASS $1"; else echo "FAIL $1: got '$got' want '$5'"; fail=1; fi
}
check "old semver -> first of month" "VERSION_NAME=1.0.2;VERSION_CODE=3" "" 2026.12 "VERSION_NAME=2026.12.01;VERSION_CODE=4;"
check "second release in month"     "VERSION_NAME=2026.12.01;VERSION_CODE=4" "x-v2026.12.01" 2026.12 "VERSION_NAME=2026.12.02;VERSION_CODE=5;"
check "09 -> 10"                    "VERSION_NAME=2026.12.09;VERSION_CODE=12" "x-v2026.12.08 x-v2026.12.09" 2026.12 "VERSION_NAME=2026.12.10;VERSION_CODE=13;"
check "month change resets NN"      "VERSION_NAME=2026.12.03;VERSION_CODE=9" "" 2027.01 "VERSION_NAME=2027.01.01;VERSION_CODE=10;"
check "other app tags ignored"      "VERSION_NAME=2026.12.01;VERSION_CODE=4" "x-v2026.12.01 y-v2026.12.05" 2026.12 "VERSION_NAME=2026.12.02;VERSION_CODE=5;"
check "unreleased bump kept"        "VERSION_NAME=2026.12.02;VERSION_CODE=5" "x-v2026.12.01" 2026.12 "VERSION_NAME=2026.12.02;VERSION_CODE=5;"
check "moved-in app continues legacy name" "VERSION_NAME=2026.12.04;VERSION_CODE=29;LEGACY_LAST_NAME=2026.12.04" "" 2026.12 "VERSION_NAME=2026.12.05;VERSION_CODE=30;"
check "moved-in app, new month"           "VERSION_NAME=2026.12.04;VERSION_CODE=29;LEGACY_LAST_NAME=2026.12.04" "" 2027.01 "VERSION_NAME=2027.01.01;VERSION_CODE=30;"
for app in dosyalar haber; do
  prefix=$app
  if [ "$app" = dosyalar ]; then prefix=files; fi
  mkdir -p "$T/apps/$app"
  props="$T/apps/$app/version.properties"
  printf 'VERSION_NAME=2026.12.01\nVERSION_CODE=1\n' > "$props"
  KOLAY_TAGS="" "$T/tools/bump-version.sh" "$app" 2026.12
  grep -qx VERSION_CODE=1 "$props"
  KOLAY_TAGS="$prefix-v2026.12.01" "$T/tools/bump-version.sh" "$app" 2026.12
  grep -qx VERSION_NAME=2026.12.02 "$props"
  grep -qx VERSION_CODE=2 "$props"
done
exit $fail
