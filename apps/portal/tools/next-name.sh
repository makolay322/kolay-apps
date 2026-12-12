# next_version_name <latest versionName> <YYYY.MM>: YYYY.MM.NN, NN = Nth release of that month.
next_version_name() {
  local lvn="$1" ym="$2"
  if [[ "$lvn" =~ ^([0-9]{4}\.[0-9]{2})\.([0-9]{2})$ ]] && [ "${BASH_REMATCH[1]}" = "$ym" ]; then
    printf '%s.%02d\n' "$ym" $(( 10#${BASH_REMATCH[2]} + 1 ))
  else
    printf '%s.01\n' "$ym"
  fi
}
