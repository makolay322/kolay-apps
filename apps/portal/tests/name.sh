#!/usr/bin/env bash
# next_version_name testi. Çalıştırma: tests/name.sh
set -euo pipefail
cd "$(dirname "$0")/.."
. tools/next-name.sh
fail=0
t() { got=$(next_version_name "$1" "$2"); [ "$got" = "$3" ] && echo "PASS $1 $2 -> $got" || { echo "FAIL $1 $2 -> $got (beklenen $3)"; fail=1; }; }
t 2.3 2026.12 2026.12.01
t "" 2026.12 2026.12.01
t 2026.12.01 2026.12 2026.12.02
t 2026.12.09 2026.12 2026.12.10
t 2026.11.07 2026.12 2026.12.01
t 2026.12.99 2026.12 2026.12.100
exit $fail
