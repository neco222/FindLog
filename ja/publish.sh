#!/usr/bin/env bash
set -euo pipefail
test "$GITHUB_REPOSITORY" = neco222/tag-tracker.JP
test "$GITHUB_REF" = refs/heads/main
test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
export GH_REPO="$GITHUB_REPOSITORY"
[[ $VERSION_NAME =~ ^v[0-9]+(\.[0-9]+){1,3}-jp\.[1-9][0-9]*$ ]]
test "$VERSION_NAME" = "$(jq -er '.base' ja/build.json)-jp.$VERSION_CODE"
# Guard against signing key rotation or reuse of an Android version code.
previous=$(gh release list --exclude-drafts --exclude-pre-releases --limit 1 --json tagName --jq '.[0].tagName // empty')
if [[ -n "$previous" ]]; then
  [[ "$previous" =~ -jp\.([1-9][0-9]*)$ ]]
  (( VERSION_CODE > BASH_REMATCH[1] ))
  gh release download "$previous" --pattern certificate.sha256 --dir "$RUNNER_TEMP/previous"
  cmp "$RUNNER_TEMP/previous/certificate.sha256" "$RUNNER_TEMP/certificate.sha256"
fi
{
  printf 'Tag Tracker 日本語版 %s\n\n' "$VERSION_NAME"
  cat ja/notes.txt
  printf '\n対応ソース https://github.com/%s/tree/%s\n' "$GH_REPO" "$GITHUB_SHA"
} > "$RUNNER_TEMP/notes.txt"
# Keep the previous source link working, using only fast-forward updates.
test "$(git ls-remote origin refs/heads/main | cut -f1)" = "$GITHUB_SHA"
git push origin "$GITHUB_SHA:refs/heads/ja"
cd "$RUNNER_TEMP"
sha256sum --check SHA256SUMS
gh release create "$VERSION_NAME" --draft --target "$GITHUB_SHA" \
  --title "Tag Tracker 日本語版 $VERSION_NAME" --notes-file notes.txt \
  TagTracker-JP.apk SHA256SUMS certificate.sha256
digest=$(gh api "repos/$GH_REPO/releases?per_page=100" | jq -er --arg t "$VERSION_NAME" '
  .[] | select(.tag_name == $t and .draft) | .assets[] | select(.name == "TagTracker-JP.apk") | .digest')
test "$digest" = "sha256:$(cut -d' ' -f1 SHA256SUMS)"
gh release edit "$VERSION_NAME" --draft=false --latest
test "$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)" = "$VERSION_NAME"
