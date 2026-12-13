#!/usr/bin/env bash
# Icon audit: every app icon surface in this repo must be byte-identical to the Kolay Elifba source.
#
#   tools/check-icons.sh              verify repo files against tools/icon-hashes.txt (CI)
#                                     and, when the Elifba source is present, that the hash list itself equals the source
#   tools/check-icons.sh --update     rewrite tools/icon-hashes.txt from the Elifba source (needs the source + ImageMagick)
#   tools/check-icons.sh --external   also check the catalog, Antigravity, kyt and web icons (local machine only)
#
# Elifba source: $ELIFBA (default ~/veri/projeler/kolay-tasarim-dili/uygulama-ikonlari). Output: app | surface | status.
# Exit 1 when any surface is missing, different or stale.
set -uo pipefail
cd "$(dirname "$0")/.."

ELIFBA="${ELIFBA:-$HOME/veri/projeler/kolay-tasarim-dili/uygulama-ikonlari}"
CATALOG_ICONS="${CATALOG_ICONS:-$HOME/rc-work/makolay322/assets/icons}"
HASHES=tools/icon-hashes.txt
MODE=check; EXTERNAL=0
for a in "$@"; do case "$a" in --update) MODE=update;; --external) EXTERNAL=1;; *) echo "usage: $0 [--update] [--external]" >&2; exit 2;; esac; done

# app|surface|repo path|Elifba file under <app>/ ("raster:N" = play-512.png resized to N px, "-" = hash-locked only)
map() {
  local a r
  for a in hub qr scan prayer fit portal dosyalar haber; do
    echo "$a|README icon|docs/assets/$a.png|play-512.png"
  done
  for a in hub qr scan prayer fit dosyalar haber; do
    r=apps/$a/src/main/res
    local mm=mipmap-anydpi; [ "$a" = fit ] && mm=mipmap-anydpi-v26
    echo "$a|launcher adaptive|$r/$mm/ic_launcher.xml|android/res/mipmap-anydpi-v26/ic_launcher.xml"
    echo "$a|launcher round|$r/$mm/ic_launcher_round.xml|android/res/mipmap-anydpi-v26/ic_launcher_round.xml"
    echo "$a|launcher foreground|$r/drawable/ic_launcher_foreground.xml|android/res/drawable/ic_launcher_foreground.xml"
    echo "$a|launcher monochrome|$r/drawable/ic_launcher_monochrome.xml|android/res/drawable/ic_launcher_monochrome.xml"
    echo "$a|launcher background|$r/values/ic_launcher_background.xml|android/res/values/ic_launcher_background.xml"
  done
  r=apps/portal/app/src/main/res
  echo "portal|launcher adaptive|$r/mipmap-anydpi-v26/ic_launcher.xml|android/res/mipmap-anydpi-v26/ic_launcher.xml"
  echo "portal|launcher round|$r/mipmap-anydpi-v26/ic_launcher_round.xml|android/res/mipmap-anydpi-v26/ic_launcher_round.xml"
  echo "portal|launcher foreground|$r/drawable/ic_launcher_foreground.xml|android/res/drawable/ic_launcher_foreground.xml"
  echo "portal|launcher monochrome|$r/drawable/ic_launcher_monochrome.xml|android/res/drawable/ic_launcher_monochrome.xml"
  echo "portal|launcher background|$r/values/ic_launcher_background.xml|android/res/values/ic_launcher_background.xml"
  local d s
  for d in "mdpi 48" "hdpi 72" "xhdpi 96" "xxhdpi 144" "xxxhdpi 192"; do set -- $d
    echo "portal|legacy png $1 (API 24-25)|$r/mipmap-$1/ic_launcher.png|raster:$2"; done
  echo "portal|in-app icon|$r/drawable/ic_launcher.png|raster:192"
  echo "portal|notification large icon|$r/drawable/ic_logo.png|raster:192"
  echo "portal|notification small icon|$r/drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml"
  echo "dosyalar|notification small icon|apps/dosyalar/src/main/res/drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml"
  echo "haber|notification small icon|apps/haber/src/main/res/drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml"
  echo "fit|notification small icon|apps/fit/src/main/res/drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml"
  echo "prayer|notification small icon|apps/prayer/src/main/res/drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml"
  echo "qr|quick settings tile|apps/qr/src/main/res/drawable/ic_qr_tile.xml|android/res/drawable/ic_stat_notification.xml"
  echo "fit|README logo|apps/fit/docs/assets/logo.svg|play-512.svg"
  echo "fit|README banner|apps/fit/docs/assets/banner.svg|-"
  echo "portal|README logo|apps/portal/docs/assets/logo.svg|play-512.svg"
  echo "portal|README banner|apps/portal/docs/assets/banner.svg|-"
}

sha() { sha256sum "$1" | cut -d' ' -f1; }
# Resized PNGs must match every pixel. CI also checks their encoded SHA-256.
pixok() {
  magick "$1" -resize "${2}x${2}" -strip png:- | magick compare -metric AE png:- "$3" null: 2>/dev/null
}
fail=0
declare -A SEEN
row() { printf '%-8s | %-32s | %s\n' "$1" "$2" "$3"; }
bad() { fail=1; row "$1" "$2" "$3"; }

# Require the actual manifest entries, not just unused resources.
for props in apps/*/version.properties; do
  appdir=${props%/version.properties}
  case ${appdir##*/} in
    hub|qr|scan|prayer|fit|portal|dosyalar|haber) ;;
    *) bad "${appdir##*/}" "icon mapping" "FAIL new app needs an Elifba mapping";;
  esac
done
for a in hub qr scan prayer fit portal dosyalar haber; do
  base=apps/$a
  [ "$a" = portal ] && base=$base/app
  manifest=$base/src/main/AndroidManifest.xml
  grep -q 'android:icon="@mipmap/ic_launcher"' "$manifest" &&
    grep -q 'android:roundIcon="@mipmap/ic_launcher_round"' "$manifest" &&
    grep -q "src=\"docs/assets/$a.png\"" README.md ||
    bad "$a" "manifest or README reference" FAIL
done

if [ -d "$ELIFBA" ]; then
  for a in fit portal; do
    glyph=$(sed -E 's/^.*<g transform="[^"]*">//; s@</g>.*@@' "$ELIFBA/$a/play-512.svg")
    [ -n "$glyph" ] && grep -Fq "$glyph" "apps/$a/docs/assets/banner.svg" ||
      bad "$a" "banner glyph" FAIL
  done
fi

if [ "$MODE" = update ]; then
  [ -d "$ELIFBA" ] || { echo "Elifba source not found: $ELIFBA" >&2; exit 2; }
  command -v magick >/dev/null || { echo "ImageMagick (magick) needed for --update" >&2; exit 2; }
  : > "$HASHES.new"
  while IFS='|' read -r app surface path src; do
    [ -f "$path" ] || { bad "$app" "$surface" "FAIL missing $path"; continue; }
    case "$src" in
      -) h=$(sha "$path");;
      raster:*) n=${src#raster:}
        if pixok "$ELIFBA/$app/play-512.png" "$n" "$path"; then h=$(sha "$path")
        else bad "$app" "$surface" "FAIL pixels differ from Elifba play-512.png"; continue; fi;;
      *) if ! cmp -s "$ELIFBA/$app/$src" "$path"; then bad "$app" "$surface" "FAIL differs from Elifba $src"; continue; fi; h=$(sha "$ELIFBA/$app/$src");;
    esac
    printf '%s\t%s\t%s\n' "$app" "$path" "$h" >> "$HASHES.new"
  done < <(map)
  [ "$fail" = 0 ] || { rm -f "$HASHES.new"; echo "update aborted: repo differs from Elifba" >&2; exit 1; }
  mv "$HASHES.new" "$HASHES"; echo "wrote $HASHES ($(wc -l < "$HASHES") entries)"; exit 0
fi

[ -f "$HASHES" ] || { echo "missing $HASHES (run tools/check-icons.sh --update)" >&2; exit 2; }
HAVE_SRC=0; [ -d "$ELIFBA" ] && HAVE_SRC=1
while IFS='|' read -r app surface path src; do
  SEEN[$path]=1
  want=$(awk -F'\t' -v p="$path" '$2==p{print $3}' "$HASHES")
  if [ -z "$want" ]; then bad "$app" "$surface" "FAIL not in $HASHES"; continue; fi
  if [ ! -f "$path" ]; then bad "$app" "$surface" "FAIL missing"; continue; fi
  if [ "$(sha "$path")" != "$want" ]; then bad "$app" "$surface" "FAIL hash differs from Elifba reference"; continue; fi
  note=ok
  if [ "$HAVE_SRC" = 1 ]; then
    case "$src" in
      -) ;;
      raster:*) n=${src#raster:}
        if command -v magick >/dev/null; then
          pixok "$ELIFBA/$app/play-512.png" "$n" "$path" || { bad "$app" "$surface" "FAIL pixels differ from Elifba play-512.png"; continue; }
        fi;;
      *) [ "$(sha "$ELIFBA/$app/$src")" = "$want" ] || { bad "$app" "$surface" "FAIL Elifba source changed; run --update after updating the app"; continue; };;
    esac
  else note="ok (hash only; Elifba source not present)"; fi
  row "$app" "$surface" "$note"
done < <(map)

# Stale leftovers: old icon file names and unmapped launcher files must not exist.
for a in hub qr scan prayer fit portal dosyalar haber; do
  while IFS= read -r f; do
    [ -n "${SEEN[$f]:-}" ] && continue
    bad "$a" "stale icon file" "FAIL $f"
  done < <(find "apps/$a" \( -path '*/build' -o -path '*/out' \) -prune -o -type f \( \
      -name 'ic_launcher*' -o -name 'ic_fg*' -o -name 'ic_bg*' -o -name 'ic_mono*' -o -name 'ic_notif*' -o -name 'ic_stat*' -o -name 'ic_logo*' \) -print | sort)
done

if [ "$EXTERNAL" = 1 ]; then
  [ "$HAVE_SRC" = 1 ] || { echo "--external needs the Elifba source" >&2; exit 2; }
  for a in hub qr scan prayer fit portal; do
    t="$CATALOG_ICONS/$a.png"
    if [ ! -f "$t" ]; then bad "$a" "catalog tile" "FAIL missing $t"
    elif cmp -s "$t" "$ELIFBA/$a/play-512.png"; then row "$a" "catalog tile (assets/icons)" ok
    else bad "$a" "catalog tile (assets/icons)" "FAIL differs from Elifba play-512.png"; fi
  done
  if ! python3 - "$CATALOG_ICONS" <<'PYTHON'
import hashlib, json, sys
from pathlib import Path
icons = Path(sys.argv[1])
root = icons.parents[1]
apps = {a["id"]: a for a in json.loads((root / "catalog.json").read_text())["apps"]}
readme = (root / "README.md").read_text()
for name in "hub qr scan prayer fit portal".split():
    entry = apps[name]
    source = icons / (name + ".png")
    revision = hashlib.sha256(source.read_bytes()).hexdigest()[:12]
    path = f"assets/icons/{name}.png"
    url = f"https://raw.githubusercontent.com/makolay322/makolay322/main/{path}?v={revision}"
    if entry.get("icon") != url or path not in readme:
        sys.exit(f"{name}: wrong tile URL or missing README icon")
    if entry["manifestUrl"] != f"https://github.com/makolay322/kolay-apps/releases/download/{name}-latest/manifest.json":
        sys.exit(f"{name}: stale manifest URL")
PYTHON
  then bad catalog "README and catalog URLs" FAIL
  else row catalog "README and catalog URLs" ok; fi
  cmp -s "$CATALOG_ICONS/../kolay-logo.svg" "$ELIFBA/../logo/svg/kolay-kare-acik-zeminli.svg" &&
    pixok "$ELIFBA/../logo/png/kolay-kare-acik-zeminli-2048.png" 1024 "$CATALOG_ICONS/../kolay-avatar-1024.png" &&
    row catalog "profile images" ok || bad catalog "profile images" FAIL
  # Antigravity lives in its own repo (archived): launcher, monochrome, background, notification icon.
  AG="${ANTIGRAVITY_REPO:-$HOME/rc-work/kolay-antigravity}/app/src/main/res"
  if [ ! -d "$AG" ]; then bad antigrav "repo" "FAIL missing"; else
    for m in "mipmap-anydpi-v26/ic_launcher.xml|android/res/mipmap-anydpi-v26/ic_launcher.xml|launcher adaptive" \
             "mipmap-anydpi-v26/ic_launcher_round.xml|android/res/mipmap-anydpi-v26/ic_launcher_round.xml|launcher round" \
             "drawable/ic_launcher_foreground.xml|android/res/drawable/ic_launcher_foreground.xml|launcher foreground" \
             "drawable/ic_launcher_monochrome.xml|android/res/drawable/ic_launcher_monochrome.xml|launcher monochrome" \
             "values/ic_launcher_background.xml|android/res/values/ic_launcher_background.xml|launcher background" \
             "drawable/ic_stat_notification.xml|android/res/drawable/ic_stat_notification.xml|notification small icon"; do
      IFS='|' read -r rel src label <<<"$m"
      if cmp -s "$AG/$rel" "$ELIFBA/antigravity/$src"; then row antigrav "$label" ok; else bad antigrav "$label" "FAIL differs from Elifba $src"; fi
    done
    for pair in mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192; do
      pixok "$ELIFBA/antigravity/play-512.png" "${pair#*:}" "$AG/mipmap-${pair%:*}/ic_launcher.png" &&
        row antigrav "legacy ${pair%:*}" ok || bad antigrav "legacy ${pair%:*}" "FAIL pixels differ"
    done
    agDocs="$AG/../../../../docs/assets"
    cmp -s "$ELIFBA/antigravity/play-512.svg" "$agDocs/logo.svg" &&
      cmp -s "$ELIFBA/antigravity/play-512.png" "$agDocs/icon.png" &&
      row antigrav "README assets" ok || bad antigrav "README assets" FAIL
  fi
  # Browser extension. Never use the corporate logo as an app icon.
  KYT="${KYT_REPO:-$HOME/rc-work/kyt}"
  if [ ! -f "$ELIFBA/kyt/play-512.png" ]; then
    row kyt "extension and docs" "SKIP no approved Elifba source"
  else
    for n in 16 32 48 128; do
      pixok "$ELIFBA/kyt/play-512.png" "$n" "$KYT/extension/icons/icon$n.png" &&
        row kyt "extension $n" ok || bad kyt "extension $n" FAIL
    done
    for pair in assets/icon256.png:256 docs/img/icon256.png:256 docs/favicon.png:32; do
      pixok "$ELIFBA/kyt/play-512.png" "${pair#*:}" "$KYT/${pair%:*}" &&
        row kyt "${pair%:*}" ok || bad kyt "${pair%:*}" FAIL
    done
    for f in assets/icon.svg docs/icon.svg; do
      cmp -s "$ELIFBA/kyt/play-512.svg" "$KYT/$f" && row kyt "$f" ok || bad kyt "$f" FAIL
    done
  fi
  # Web favicons: machine-local list outside the repo (name|file on disk|Elifba file relative to the design-language root).
  WEB_ICONS="${WEB_ICONS:-$ELIFBA/../web-ikonlari.txt}"
  if [ ! -f "$WEB_ICONS" ]; then bad web "icon inventory" "FAIL missing"; else
    while IFS='|' read -r name path src; do
      [ -z "$name" ] && continue
      if [ ! -f "$path" ]; then bad web "$name" "FAIL missing $path"
      elif [[ "$src" == inline:* ]]; then
        encoded=$(base64 -w0 "$ELIFBA/../${src#inline:}") &&
          grep -Fq "base64,$encoded" "$path" && row web "$name" ok || bad web "$name" "FAIL embedded icon differs"
      elif cmp -s "$path" "$ELIFBA/../$src"; then row web "$name" ok
      else bad web "$name" "FAIL differs from Elifba $src"; fi
    done < "$WEB_ICONS"
  fi
fi

[ "$fail" = 0 ] && echo "ICON CHECK PASSED" || echo "ICON CHECK FAILED"
exit "$fail"
