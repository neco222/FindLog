#!/usr/bin/env bash
set -euo pipefail
base=$(jq -er '.base' ja/build.json)
[[ $base =~ ^v[0-9]+(\.[0-9]+){1,3}$ ]]
[[ $GITHUB_RUN_NUMBER =~ ^[1-9][0-9]*$ ]]
code=$GITHUB_RUN_NUMBER
# Fork detachment can reset workflow counters or remove release metadata.
# Inspect preserved Git tags as well as the last published release.
(( code >= 6 )) || code=6
while IFS= read -r tag; do
  if [[ "$tag" =~ ^v[0-9]+(\.[0-9]+){1,3}-jp\.([1-9][0-9]{0,9})$ ]]; then
    next=$((BASH_REMATCH[2]+1))
    if (( code < next )); then code=$next; fi
  fi
done < <(git tag --list 'v*-jp.*')
previous=$(gh release list -R "$GITHUB_REPOSITORY" --exclude-drafts --exclude-pre-releases --limit 1 --json tagName --jq '.[0].tagName // empty')
if [[ -n "$previous" ]]; then
  [[ "$previous" =~ -jp\.([1-9][0-9]*)$ ]]
  next=$((BASH_REMATCH[1] + 1))
  if (( code < next )); then code=$next; fi
fi
(( code > 0 && code <= 2147483647 ))
printf 'code=%s\nversion=%s-jp.%s\n' "$code" "$base" "$code" | tee -a "$GITHUB_OUTPUT"
