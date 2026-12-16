#!/usr/bin/env bash
# Sourced by the /open-pr --test scripts: read KEY=value from local.properties (gitignored).

# local.properties files to read, this checkout first, then the main checkout of a worktree.
properties_files() {
  local root common
  root="$(git rev-parse --show-toplevel 2>/dev/null)" || return 0
  echo "$root/local.properties"
  common="$(cd "$root" && cd "$(git rev-parse --git-common-dir)" && pwd)"
  [[ "$(dirname "$common")" != "$root" ]] && echo "$(dirname "$common")/local.properties"
  return 0
}

# Value of KEY=value in the first local.properties that has it (plain values, no escapes).
from_properties() {
  local file
  while read -r file; do
    [[ -f "$file" ]] || continue
    if grep -q "^[[:space:]]*$1[[:space:]]*=" "$file"; then
      grep -m1 "^[[:space:]]*$1[[:space:]]*=" "$file" | cut -d= -f2- \
        | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' | tr -d '\r'
      return
    fi
  done < <(properties_files)
}
