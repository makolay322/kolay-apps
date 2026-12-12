#!/usr/bin/env bash
# Sets the next release version of one app in apps/<app>/version.properties.
# VERSION_NAME = YYYY.MM.NN: NN is this app's release count in the current month (01 after a month change),
# counted from the remote "<app>-vYYYY.MM.NN" tags. VERSION_CODE always goes up by one and never resets.
# Usage: tools/bump-version.sh <qr|scan|prayer|hub|fit|portal|dosyalar|haber> [YYYY.MM]   (the month argument is for tests only)
set -euo pipefail
cd "$(dirname "$0")/.."

APP="${1:?usage: tools/bump-version.sh <app> [YYYY.MM]}"
YM="${2:-$(date -u +%Y.%m)}"
PROPS="apps/$APP/version.properties"
[ -f "$PROPS" ] || { echo "no $PROPS" >&2; exit 2; }
[[ "$YM" =~ ^[0-9]{4}\.(0[1-9]|1[0-2])$ ]] || { echo "bad month: $YM" >&2; exit 2; }

. "./$PROPS"
PREFIX="$APP"
if [ "$APP" = dosyalar ]; then PREFIX=files; fi
TAGS=${KOLAY_TAGS-$(git ls-remote --tags --refs origin "refs/tags/${PREFIX}-v${YM}.*" | sed 's#.*refs/tags/##')}
# Apps moved in from their own repos (fit, portal) carry the last release made there as LEGACY_LAST_NAME,
# so the first monorepo release continues the numbering (it has no "<app>-v..." tag yet).
[ -z "${LEGACY_LAST_NAME:-}" ] || TAGS="$TAGS ${PREFIX}-v${LEGACY_LAST_NAME}"
LAST=0
for t in $TAGS; do
  nn="${t##*.}"
  [[ "$t" == "${PREFIX}-v${YM}."* && "$nn" =~ ^[0-9]+$ ]] || continue
  [ $((10#$nn)) -gt "$LAST" ] && LAST=$((10#$nn))
done
# The committed name may already be ahead of the tags (bumped but not yet released): count it too.
if [[ "${VERSION_NAME:-}" =~ ^([0-9]{4}\.[0-9]{2})\.([0-9]+)$ ]] && [ "${BASH_REMATCH[1]}" = "$YM" ] \
   && [ $((10#${BASH_REMATCH[2]})) -gt "$LAST" ]; then
  echo "$PROPS already holds unreleased $VERSION_NAME; nothing to do." >&2
  exit 0
fi
VN=$(printf '%s.%02d' "$YM" $((LAST + 1)))
VC=$((VERSION_CODE + 1))
printf 'VERSION_NAME=%s\nVERSION_CODE=%s\n' "$VN" "$VC" > "$PROPS"
echo "$APP: $VERSION_NAME ($VERSION_CODE) -> $VN ($VC)"
