#!/usr/bin/env bash
# Fails when a commit adds a signing or private key file.
# Usage: check_keystores.sh --staged | <base-sha> <head-sha>
set -euo pipefail

if [ "${1:-}" = "--staged" ]; then
  files="$(git -c core.quotepath=off diff --cached --name-only --diff-filter=ACMR)"
elif [ "$#" -eq 2 ] && [ -n "$1" ] && [ -n "$2" ]; then
  # Every commit, not just the final diff: a key added and deleted later is still in the history.
  files="$(git -c core.quotepath=off log -m --format= --name-only --diff-filter=ACMR "$1..$2")"
else
  echo "Usage: $0 --staged | <base-sha> <head-sha>" >&2
  exit 2
fi

# Keep in sync with the key files in .gitignore. Keystores also match with a suffix (.jks.bak,
# .jks.b64). Git quotes names with special characters, hence the optional quotes.
pattern='\.(jks|keystore)(\.[^/]+)?"?$|\.(bks|p12|pfx|p8|pk8|pem|der|key)"?$|(^"?|/)id_(rsa|dsa|ecdsa|ed25519)"?$'
matches="$(printf '%s\n' "$files" | grep -iE "$pattern" | sort -u || true)"

if [ -n "$matches" ]; then
  echo "Signing or private key files must not be committed:"
  echo "$matches"
  echo "If this was already pushed, treat the key as compromised and rotate it."
  exit 1
fi
