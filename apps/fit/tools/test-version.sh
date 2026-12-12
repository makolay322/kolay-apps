#!/usr/bin/env bash
set -euo pipefail
. "$(dirname "$0")/version-name.sh"
check() { [ "$(next_version_name "$1" "$2")" = "$3" ] || { echo "FAIL: '$1' '$2' -> $(next_version_name "$1" "$2"), want $3"; exit 1; }; }
check "" 2026.12 2026.12.01
check 1.1.2 2026.12 2026.12.01
check 2026.11.07 2026.12 2026.12.01
check 2026.12.01 2026.12 2026.12.02
check 2026.12.09 2026.12 2026.12.10
check 2026.12.99 2026.12 2026.12.100
echo "version-name tests OK"
