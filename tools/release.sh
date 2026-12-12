#!/usr/bin/env bash
# Builds, signs, and publishes a Kolay app github-flavor APK + manifest.json as GitHub Releases.
# Usage: tools/release.sh [qr|scan|prayer|hub|fit|portal|dosyalar|haber]
set -euo pipefail
cd "$(dirname "$0")/.."

APP="${1:-qr}"
case "$APP" in
  qr)
    MODULE=":apps:qr"
    APP_DIR="apps/qr"
    APK_NAME="Kolay-QR.apk"
    TITLE_PREFIX="Kolay QR"
    TAG_PREFIX="qr"
    ;;
  dosyalar)
    MODULE=":apps:dosyalar"
    APP_DIR="apps/dosyalar"
    APK_NAME="Kolay-Dosyalar.apk"
    TITLE_PREFIX="Kolay Dosyalar"
    TAG_PREFIX="files"
    ;;
  haber)
    MODULE=":apps:haber"
    APP_DIR="apps/haber"
    APK_NAME="Kolay-Haber.apk"
    TITLE_PREFIX="Kolay Haber"
    TAG_PREFIX="haber"
    ;;
  scan)
    MODULE=":apps:scan"
    APP_DIR="apps/scan"
    APK_NAME="Kolay-Scan.apk"
    TITLE_PREFIX="Kolay Scan"
    TAG_PREFIX="scan"
    ;;
  prayer)
    MODULE=":apps:prayer"
    APP_DIR="apps/prayer"
    APK_NAME="Kolay-Prayer.apk"
    TITLE_PREFIX="Kolay Prayer"
    TAG_PREFIX="prayer"
    HADITH_COUNT=$(grep -o '"id"' apps/prayer/src/main/assets/hadiths.json | wc -l)
    [ "$HADITH_COUNT" -ge 100 ] || { echo "hadiths.json has only $HADITH_COUNT entries" >&2; exit 1; }
    ;;
  hub)
    MODULE=":apps:hub"
    APP_DIR="apps/hub"
    APK_NAME="Kolay-Hub.apk"
    TITLE_PREFIX="Kolay Hub"
    TAG_PREFIX="hub"
    ASSEMBLE_TASK="assembleRelease"
    APK_GLOB="build/outputs/apk/release"
    ;;
  fit)
    MODULE=":apps:fit"
    APP_DIR="apps/fit"
    APK_NAME="Kolay-Fit.apk"
    TITLE_PREFIX="Kolay Fit"
    TAG_PREFIX="fit"
    ASSEMBLE_TASK="assembleRelease"
    APK_GLOB="build/outputs/apk/release"
    ;;
  portal)
    # Plain aapt2/javac build (no Gradle): apps/portal/build.sh signs with the shared keystore.
    MODULE=""
    APP_DIR="apps/portal"
    APK_NAME="Kolay-Portal.apk"
    TITLE_PREFIX="Kolay Portal"
    TAG_PREFIX="portal"
    ;;
  *)
    echo "Unknown app: $APP (expected: qr, scan, prayer, hub, fit, portal, dosyalar, haber)" >&2
    exit 2
    ;;
esac

command -v gh >/dev/null || { echo "gh not installed" >&2; exit 1; }
command -v openssl >/dev/null || { echo "openssl not installed" >&2; exit 1; }

CI_MODE=${GITHUB_ACTIONS:-false}
TMP=$(mktemp -d)
trap 'find "$TMP" -depth -delete' EXIT

. "./$APP_DIR/version.properties"
VN="${VERSION_NAME:?VERSION_NAME missing in $APP_DIR/version.properties}"
VC="${VERSION_CODE:?VERSION_CODE missing in $APP_DIR/version.properties}"
[[ "$VN" =~ ^[0-9]{4}\.(0[1-9]|1[0-2])\.[0-9]{2,}$ ]] || { echo "VERSION_NAME $VN is not YYYY.MM.NN (use tools/bump-version.sh $APP)" >&2; exit 1; }
TAG="${TAG_PREFIX}-v${VN}"
LATEST_TAG="${TAG_PREFIX}-latest"

if gh release view "$TAG" >/dev/null 2>&1; then
  echo "Release $TAG already exists; skipping cleanly."
  exit 0
fi

tools/check-icons.sh

# versionCode must keep growing: Android (and Hub) never install a lower or equal one over the old app.
if gh release download "$LATEST_TAG" --pattern manifest.json --output "$TMP/published.json" 2>/dev/null; then
  PUB_VC=$(sed -n 's/.*"versionCode":\([0-9]*\).*/\1/p' "$TMP/published.json")
  if [ -n "$PUB_VC" ] && [ "$VC" -ne "$((PUB_VC + 1))" ]; then
    echo "VERSION_CODE $VC must be exactly one above the published $PUB_VC" >&2
    exit 1
  fi
fi

# Apps moved in from their own repos: never go below (or equal to) the last release made there.
if [ -n "${LEGACY_REPO:-}" ] && gh release download -R "$LEGACY_REPO" --pattern manifest.json --output "$TMP/legacy.json" 2>/dev/null; then
  LEG_VC=$(sed -n 's/.*"versionCode":\([0-9]*\).*/\1/p' "$TMP/legacy.json")
  if [ -n "$LEG_VC" ] && [ "$VC" -le "$LEG_VC" ]; then
    if [ "${VERSION_NAME}" = "${LEGACY_LAST_NAME:-}" ]; then
      echo "$APP baseline $VN ($VC) was already released from $LEGACY_REPO; run tools/bump-version.sh $APP first. Skipping cleanly."
      exit 0
    fi
    echo "VERSION_CODE $VC is not above $LEGACY_REPO's published $LEG_VC" >&2
    exit 1
  fi
fi

if [ "$CI_MODE" = true ]; then
  # One shared release identity for every Kolay app in this monorepo.
  UPDATE_KEY_VAR="KOLAY_UPDATE_KEY_PEM"
  KS_B64_VAR="KOLAY_KEYSTORE_B64"
  KS_PASS_VAR="KOLAY_KEYSTORE_PASSWORD"
  KS_ALIAS_VAR="KOLAY_KEY_ALIAS"

  UPDATE_KEY_VAL="${!UPDATE_KEY_VAR:-}"
  KS_B64_VAL="${!KS_B64_VAR:-}"
  KS_PASS_VAL="${!KS_PASS_VAR:-}"
  KS_ALIAS_VAL="${!KS_ALIAS_VAR:-kolayortak}"

  [ -n "$UPDATE_KEY_VAL" ] || { echo "secret $UPDATE_KEY_VAR missing" >&2; exit 1; }
  [ -n "$KS_B64_VAL" ] || { echo "secret $KS_B64_VAR missing" >&2; exit 1; }
  [ -n "$KS_PASS_VAL" ] || { echo "secret $KS_PASS_VAR missing" >&2; exit 1; }
  (
    umask 077
    printf '%s\n' "$UPDATE_KEY_VAL" > "$TMP/update_key.pem"
    printf '%s' "$KS_B64_VAL" | base64 -d > "$TMP/release.jks"
    printf '%s' "$KS_PASS_VAL" > "$TMP/ks.pass"
  )
  export KEYSTORE_PATH="$TMP/release.jks"
  export KEYSTORE_PASSWORD="$KS_PASS_VAL"
  export KEY_ALIAS="$KS_ALIAS_VAL"
  KEY="$TMP/update_key.pem"
  SHA_HEAD="${GITHUB_SHA:-$(git rev-parse HEAD)}"
  REPO="${GITHUB_REPOSITORY:?GITHUB_REPOSITORY missing}"
else
  KEYDIR="${KEYDIR:-$HOME/.bot-arsivi/kolay-ortak}"
  for f in release.jks pass update_key.pem; do
    [ -f "$KEYDIR/$f" ] || { echo "missing $KEYDIR/$f" >&2; exit 1; }
  done
  [ "$(git rev-parse --abbrev-ref HEAD)" = main ] || { echo "release only from main" >&2; exit 1; }
  [ -z "$(git status --porcelain)" ] || { echo "working tree not clean; commit first" >&2; exit 1; }
  git fetch -q origin main
  [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || { echo "push main first" >&2; exit 1; }
  export KEYSTORE_PATH="$KEYDIR/release.jks"
  export KEYSTORE_PASSWORD="$(tr -d '\r\n' < "$KEYDIR/pass")"
  export KEY_ALIAS="${KEY_ALIAS:-kolayortak}"
  KEY="$KEYDIR/update_key.pem"
  SHA_HEAD=$(git rev-parse HEAD)
  REPO=$(git config remote.origin.url | sed -E 's#.*github.com[:/]##; s#\.git$##')
fi

PUB_DER_B64=$(openssl ec -in "$KEY" -pubout -outform DER 2>/dev/null | base64 -w0)
EMBEDDED_PUB_B64=$(grep -v '^-----' "$APP_DIR/update_pubkey.pem" | tr -d '\r\n ')
if [ "$PUB_DER_B64" != "$EMBEDDED_PUB_B64" ]; then
  echo "Signing key does not match $APP_DIR/update_pubkey.pem" >&2
  exit 1
fi

if [ "$APP" = portal ]; then
  if [ "$CI_MODE" = true ]; then export KEYSTORE_PASS_FILE="$TMP/ks.pass"; else export KEYSTORE_PASS_FILE="$KEYDIR/pass"; fi
  OUT_APK="$PWD/$APP_DIR/out/$APK_NAME" "./$APP_DIR/build.sh"
  BUILT_APK="$APP_DIR/out/$APK_NAME"
else
  ./gradlew --no-daemon "${MODULE}:${ASSEMBLE_TASK:-assembleGithubRelease}"
  BUILT_APK=$(ls -t "$APP_DIR"/${APK_GLOB:-build/outputs/apk/github/release}/*.apk 2>/dev/null | head -1)
fi
[ -n "$BUILT_APK" ] || { echo "Built APK not found" >&2; exit 1; }

mkdir -p out
APK="out/$APK_NAME"
cp "$BUILT_APK" "$APK"

SHA=$(sha256sum "$APK" | cut -d' ' -f1)
SIZE=$(wc -c < "$APK" | tr -d ' ')
SIG=$(openssl dgst -sha256 -sign "$KEY" "$APK" | base64 -w0)

openssl ec -in "$KEY" -pubout -out "$TMP/pub.pem" 2>/dev/null
printf '%s' "$SIG" | base64 -d > "$TMP/sig.der"
openssl dgst -sha256 -verify "$TMP/pub.pem" -signature "$TMP/sig.der" "$APK" >/dev/null || {
  echo "Signature self-check failed" >&2
  exit 1
}

URL="https://github.com/$REPO/releases/download/$TAG/$APK_NAME"
cat > out/manifest.json <<JSON
{"versionCode":$VC,"versionName":"$VN","size":$SIZE,"sha256":"$SHA","signature":"$SIG","url":"$URL"}
JSON

# Release marking on the repo page: only Kolay Hub is the repo's "Latest" release (its `hub-latest`);
# every other app's releases are pre-releases. Never draft: manifest download URLs must keep working.
if [ "$APP" = hub ]; then
  VERSION_FLAGS=(--latest=false)   # hub-vX.Y.Z is a normal release but must not steal "Latest"
  LATEST_FLAGS=(--latest)
else
  VERSION_FLAGS=(--prerelease)
  LATEST_FLAGS=(--prerelease)
fi

gh release create "$TAG" "$APK" out/manifest.json \
  --target "$SHA_HEAD" \
  --title "$TITLE_PREFIX $VN" \
  --notes "$TITLE_PREFIX $VN (versionCode $VC) — commit ${SHA_HEAD:0:7}" \
  "${VERSION_FLAGS[@]}"

if gh release view "$LATEST_TAG" >/dev/null 2>&1; then
  gh release upload "$LATEST_TAG" out/manifest.json "$APK" --clobber
  gh release edit "$LATEST_TAG" --target "$SHA_HEAD" --notes "Latest $TITLE_PREFIX release: $VN (versionCode $VC)" "${LATEST_FLAGS[@]}"
else
  gh release create "$LATEST_TAG" out/manifest.json "$APK" \
    --target "$SHA_HEAD" \
    --title "$TITLE_PREFIX Latest" \
    --notes "Latest $TITLE_PREFIX release: $VN (versionCode $VC)" \
    "${LATEST_FLAGS[@]}"
fi

echo "Released $TAG (versionCode $VC) and refreshed $LATEST_TAG"
