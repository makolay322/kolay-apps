#!/usr/bin/env bash
# Builds, signs and publishes Kolay-Fit.apk + manifest.json as a GitHub Release.
set -euo pipefail
cd "$(dirname "$0")/.."
command -v gh >/dev/null || { echo "gh not installed"; exit 1; }

CI_MODE=${GITHUB_ACTIONS:-false}
TMP=$(mktemp -d)
cleanup() {
  rm -rf "$TMP"
  git checkout -q -- version.properties 2>/dev/null || true
}
trap cleanup EXIT

if [ "$CI_MODE" = true ]; then
  [ -n "${UPDATE_KEY_PEM:-}" ] || { echo "secret UPDATE_KEY_PEM missing"; exit 1; }
  [ -n "${KEYSTORE_B64:-}" ] || { echo "secret KEYSTORE_B64 missing"; exit 1; }
  [ -n "${KEYSTORE_PASSWORD:-}" ] || { echo "secret KEYSTORE_PASSWORD missing"; exit 1; }
  (
    umask 077
    printf '%s\n' "$UPDATE_KEY_PEM" > "$TMP/update_key.pem"
    printf '%s' "$KEYSTORE_B64" | base64 -d > "$TMP/release.jks"
    printf '%s' "$KEYSTORE_PASSWORD" > "$TMP/ks.pass"
  )
  export KEYSTORE_PATH="$TMP/release.jks"
  export KEYSTORE_PASS_FILE="$TMP/ks.pass"
  export KEY_ALIAS="${KEY_ALIAS:-kolayortak}"
  KEY="$TMP/update_key.pem"
  SHA_HEAD="$GITHUB_SHA"
else
  KEYDIR="${KEYDIR:-$HOME/.bot-arsivi/kolay-ortak}"
  for f in release.jks pass update_key.pem; do
    [ -f "$KEYDIR/$f" ] || { echo "missing $KEYDIR/$f"; exit 1; }
  done
  [ "$(git rev-parse --abbrev-ref HEAD)" = main ] || { echo "release only from main"; exit 1; }
  [ -z "$(git status --porcelain)" ] || { echo "working tree not clean; commit first"; exit 1; }
  git fetch -q origin main
  [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || { echo "push main first"; exit 1; }
  export KEYSTORE_PATH="$KEYDIR/release.jks"
  export KEYSTORE_PASS_FILE="$KEYDIR/pass"
  export KEY_ALIAS="${KEY_ALIAS:-kolayortak}"
  KEY="$KEYDIR/update_key.pem"
  SHA_HEAD=$(git rev-parse HEAD)
fi

REPO=$(git config remote.origin.url | sed -E 's#.*github.com[:/]##; s#\.git$##')

. ./version.properties
VC="$VERSION_CODE"
VN="${1:-$VERSION_NAME}"

if curl -fsSL "https://github.com/$REPO/releases/latest/download/manifest.json" -o "$TMP/latest.json" 2>/dev/null \
   || gh release download --pattern manifest.json --output "$TMP/latest.json" --clobber 2>/dev/null; then
  LVC=$(sed -n 's/.*"versionCode":\([0-9]*\).*/\1/p' "$TMP/latest.json")
  LVN=$(sed -n 's/.*"versionName":"\([^"]*\)".*/\1/p' "$TMP/latest.json")
  if [ -n "$LVC" ] && [ "$LVC" -ge "$VC" ]; then
    VC=$(( LVC + 1 ))
    if [ -z "${1:-}" ] && [ -n "$LVN" ]; then
      VN="${LVN%.*}.$(( ${LVN##*.} + 1 ))"
    fi
  fi
elif gh release view >/dev/null 2>&1; then
  echo "latest release exists but its manifest.json could not be read" >&2
  exit 1
fi

gh release view "v$VN" >/dev/null 2>&1 && { echo "release v$VN already exists"; exit 1; }
printf 'VERSION_NAME=%s\nVERSION_CODE=%s\n' "$VN" "$VC" > version.properties

./build.sh
mkdir -p out
APK="out/Kolay-Fit.apk"
cp app/build/outputs/apk/release/app-release.apk "$APK"

SHA=$(sha256sum "$APK" | cut -d' ' -f1)
SIZE=$(wc -c < "$APK" | tr -d ' ')
SIG=$(openssl dgst -sha256 -sign "$KEY" "$APK" | base64 -w0)

openssl ec -in "$KEY" -pubout -out "$TMP/pub.pem" 2>/dev/null
echo "$SIG" | base64 -d > "$TMP/sig.der"
openssl dgst -sha256 -verify "$TMP/pub.pem" -signature "$TMP/sig.der" "$APK" >/dev/null || {
  echo "signature self-check failed" >&2
  exit 1
}
PUB=$(openssl ec -in "$KEY" -pubout -outform DER 2>/dev/null | base64 -w0)
grep -q "$PUB" app/src/main/java/app/kolay/fit/update/AppUpdater.kt || {
  echo "signing key is not in AppUpdater.UPDATE_PUBLIC_KEYS" >&2
  exit 1
}

URL="https://github.com/$REPO/releases/download/v$VN/Kolay-Fit.apk"
cat > out/manifest.json <<JSON
{"versionCode":$VC,"versionName":"$VN","size":$SIZE,"sha256":"$SHA","signature":"$SIG","url":"$URL"}
JSON

gh release create "v$VN" "$APK" out/manifest.json \
  --target "$SHA_HEAD" \
  --title "v$VN" \
  --notes "Kolay Fit $VN (versionCode $VC) — commit ${SHA_HEAD:0:7}" \
  --latest
echo "released v$VN (versionCode $VC)"
