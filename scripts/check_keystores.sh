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

# Git quotes names with special characters, hence the optional closing quote.
matches="$(printf '%s\n' "$files" | grep -iE '\.(jks|keystore|bks|p12|pfx|pk8|pem|key)"?$' | sort -u || true)"

if [ -n "$matches" ]; then
  echo "Signing or private key files must not be committed:"
  echo "$matches"
  echo "If this was already pushed, treat the key as compromised and rotate it."
  exit 1
fi
