#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

if [ -z "${ANDROID_HOME:-}" ]; then
  if [ -n "${ANDROID_SDK_ROOT:-}" ] && [ -d "${ANDROID_SDK_ROOT:-}" ]; then
    ANDROID_HOME="$ANDROID_SDK_ROOT"
  elif [ -d "/usr/local/lib/android/sdk" ]; then
    ANDROID_HOME="/usr/local/lib/android/sdk"
  elif [ -d "$HOME/Android/Sdk" ]; then
    ANDROID_HOME="$HOME/Android/Sdk"
  else
    echo "ANDROID_HOME not found" >&2
    exit 1
  fi
fi

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

if [ -d "$ANDROID_HOME/build-tools/34.0.0" ]; then
  BT="$ANDROID_HOME/build-tools/34.0.0"
else
  BT=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -n 1 || true)
fi
[ -n "$BT" ] && [ -x "$BT/aapt2" ] || { echo "Android build-tools not found under $ANDROID_HOME" >&2; exit 1; }

if [ -f "$ANDROID_HOME/platforms/android-34/android.jar" ]; then
  JAR="$ANDROID_HOME/platforms/android-34/android.jar"
else
  JAR=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)
fi
[ -n "$JAR" ] && [ -f "$JAR" ] || { echo "android.jar not found under $ANDROID_HOME/platforms" >&2; exit 1; }

. ./version.properties

mkdir -p out
WORK=$(mktemp -d out/build.XXXXXXXX)
trap 'find "$WORK" -depth -delete' EXIT
mkdir -p "$WORK/cls" "$WORK/gen/app/kolay/panel"

PUBKEY_B64=$(grep -v '^-----' update_pubkey.pem | tr -d '\r\n ')
cat > "$WORK/gen/app/kolay/panel/UpdateBuild.java" <<EOF
package app.kolay.panel;
final class UpdateBuild {
    private UpdateBuild() {}
    static final String REPO_OWNER = "makolay322";
    static final String REPO_NAME = "kolay-apps";
    static final String TAG_PREFIX = "portal";
    static final String PUBKEY_B64 = "$PUBKEY_B64";
}
EOF

"$BT/aapt2" compile --dir app/src/main/res -o "$WORK"/res.zip
"$BT/aapt2" link -o "$WORK"/base.apk "$WORK"/res.zip -I "$JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$WORK"/gen

javac -encoding UTF-8 -source 8 -target 8 -Xlint:deprecation -Xlint:-options -cp "$JAR" -d "$WORK"/cls \
  $(find app/src "$WORK"/gen -name '*.java')

[ -f "$WORK"/cls/app/kolay/panel/MainActivity.class ] && [ -f "$WORK"/cls/app/kolay/panel/NtfyJob.class ] || {
  echo "Compilation error: expected class files missing" >&2
  exit 1
}

"$BT/d8" --lib "$JAR" --min-api 24 --output "$WORK" $(find "$WORK"/cls -name '*.class')

cp "$WORK"/base.apk "$WORK"/un.apk
(cd "$WORK" && zip -q un.apk classes.dex)
"$BT/zipalign" -f 4 "$WORK"/un.apk "$WORK"/al.apk

OUT_APK="${OUT_APK:-out/Portal-${VERSION_NAME}.apk}"
if [ -n "${KEYSTORE_PATH:-}" ]; then
  [ -n "${KEYSTORE_PASS_FILE:-}" ] || { echo "KEYSTORE_PASS_FILE is required when KEYSTORE_PATH is set" >&2; exit 2; }
  "$BT/apksigner" sign \
    --ks "$KEYSTORE_PATH" \
    --ks-pass "file:$KEYSTORE_PASS_FILE" \
    --ks-key-alias "${KEY_ALIAS:-k}" \
    --out "$OUT_APK" "$WORK"/al.apk
else
  keytool -genkeypair -keystore "$WORK"/debug.jks -storetype PKCS12 \
    -storepass android123 -keypass android123 -alias debug \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Portal Debug,O=Kolay" >/dev/null 2>&1
  "$BT/apksigner" sign \
    --ks "$WORK"/debug.jks \
    --ks-pass pass:android123 \
    --key-pass pass:android123 \
    --ks-key-alias debug \
    --out "$OUT_APK" "$WORK"/al.apk
fi

"$BT/apksigner" verify --verbose "$OUT_APK"
ls -la "$OUT_APK"
