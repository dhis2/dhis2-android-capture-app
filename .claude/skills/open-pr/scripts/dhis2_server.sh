#!/usr/bin/env bash
# DHIS2 server helper for /open-pr --test.
#
# Credentials: DHIS2_USER and DHIS2_PASSWORD from the environment, else from local.properties.
# They reach curl on stdin, so they never show in the arguments, the process list or the output.
#
# Usage:
#   dhis2_server.sh creds                        exit 4 when the credentials are missing
#   dhis2_server.sh check <url>                  print the server version
#   dhis2_server.sh api <url> <path> [curl args] call <url>/api/<path>; curl args such as
#                                                -X PATCH -H … -d '<json>' pass through; options that
#                                                would print the credentials (-v, --trace…) are refused
#   dhis2_server.sh import <url> <payload.json>  POST to /api/metadata; fails unless status OK
#   dhis2_server.sh assign-ou <url> <user-id> <ou-uid> [--search]
#                                                add the org unit to the user's capture (and with
#                                                --search, search) org units, keeping the others

set -euo pipefail

die() { echo "error: $*" >&2; exit 1; }
# shellcheck source=SCRIPTDIR/local_props.sh
source "$(dirname "$0")/local_props.sh"

load_creds() {
  DHIS2_USER="${DHIS2_USER:-$(from_properties DHIS2_USER)}"
  DHIS2_PASSWORD="${DHIS2_PASSWORD:-$(from_properties DHIS2_PASSWORD)}"
  [[ -n "$DHIS2_USER" && -n "$DHIS2_PASSWORD" ]] && return
  local file
  file="$(properties_files | head -1)"
  echo "error: no DHIS2 credentials. Add DHIS2_USER=… and DHIS2_PASSWORD=… to" >&2
  echo "       ${file:-local.properties at the repository root} (gitignored), or export them." >&2
  exit 4
}

# Escaped for a quoted curl config value: backslash first, then double quote.
config_escape() { local v="${1//\\/\\\\}"; printf '%s' "${v//\"/\\\"}"; }

# curl <url>/api/<path> with the credentials from a config on stdin; extra arguments pass through.
# -q, first, skips ~/.curlrc, which could turn on verbose output.
api() {
  local url="${1%/}" path="${2#/}" arg
  shift 2
  for arg in "$@"; do
    case "$arg" in
      -v | --verbose | --trace* | --libcurl | -K* | --config | -u* | --user | -[!-]*v*)
        die "refused curl option $arg: it could print the credentials" ;;
    esac
  done
  printf 'user = "%s:%s"\n' "$(config_escape "$DHIS2_USER")" "$(config_escape "$DHIS2_PASSWORD")" |
    curl -q -sS --globoff --fail-with-body -K - "${url%/api}/api/$path" "$@"
}

cmd_import() {
  [[ -f "$2" ]] || die "no payload at $2"
  local response
  # A 409 still carries the import report in its body, so read it whatever the HTTP status.
  response="$(api "$1" metadata -X POST -H "Content-Type: application/json" --data-binary "@$2")" || true
  RESPONSE="$response" python3 -I -c '
import json, os, sys
try:
    d = json.loads(os.environ["RESPONSE"])
except ValueError:
    sys.exit("error: not a JSON response: " + os.environ["RESPONSE"][:500])
report = d.get("response", d)
status = report.get("status") or d.get("status")
print("status:", status, "stats:", json.dumps(report.get("stats", {})))
for tr in report.get("typeReports", []) if status != "OK" else []:
    for obj in tr.get("objectReports", []):
        for err in obj.get("errorReports", []):
            print(" -", tr.get("klass", "").split(".")[-1], obj.get("uid", ""), err.get("message"))
sys.exit(status != "OK")
'
}

cmd_assign_ou() {
  local fields=(organisationUnits) field current patch
  [[ "${4:-}" == "--search" ]] && fields+=(teiSearchOrganisationUnits)
  for field in "${fields[@]}"; do
    current="$(api "$1" "users/$2?fields=${field}%5Bid%5D")"
    patch="$(CURRENT="$current" FIELD="$field" OU="$3" python3 -I -c '
import json, os
ids = [o["id"] for o in json.loads(os.environ["CURRENT"]).get(os.environ["FIELD"], [])]
ids += [] if os.environ["OU"] in ids else [os.environ["OU"]]
print(json.dumps([{"op": "add", "path": "/" + os.environ["FIELD"], "value": [{"id": i} for i in ids]}]))
')"
    api "$1" "users/$2" -X PATCH -H "Content-Type: application/json-patch+json" -d "$patch" >/dev/null
    echo "$field: added $3"
  done
}

case "${1:-}" in creds | check | api | import | assign-ou) load_creds ;; esac

case "${1:-}:$#" in
  creds:1) echo "credentials set for user $DHIS2_USER" ;;
  check:2)
    info="$(api "$2" "system/info?fields=version,revision")" || die "cannot reach $2 or the credentials fail"
    python3 -I -c 'import json,sys; d=json.load(sys.stdin); print(d["version"], d.get("revision", ""))' <<<"$info" ;;
  api:*) [[ $# -ge 3 ]] || die "usage: api <url> <path> [curl args]"; shift; api "$@"; echo ;;
  import:3) cmd_import "$2" "$3" ;;
  assign-ou:4 | assign-ou:5)
    [[ $# -eq 4 || "$5" == --search ]] || die "unknown option $5; only --search"
    cmd_assign_ou "$2" "$3" "$4" "${5:-}" ;;
  *) sed -n '2,17p' "$0" >&2; exit 1 ;;
esac
