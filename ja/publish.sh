#!/usr/bin/env bash
# Called only from main. Do not check out or execute the downloaded branch here.
set -euo pipefail
test "$GITHUB_REPOSITORY" = neco222/tag-tracker.JP
test "$GITHUB_REF" = refs/heads/main
export GH_REPO="$GITHUB_REPOSITORY"
test "$(git ls-remote origin refs/heads/main | cut -f1)" = "$GITHUB_SHA"
[[ $VERSION_NAME =~ ^v[0-9]+(\.[0-9]+){1,3}-jp\.[1-9][0-9]*$ ]]
git fetch --no-tags "$RUNNER_TEMP/prepared/candidate.bundle" refs/heads/ja:refs/heads/ja
test "$(git rev-parse refs/heads/ja)" = "$CANDIDATE"
git diff --exit-code "$GITHUB_SHA" "$CANDIDATE" -- .github
git show "$CANDIDATE:ja/build.json" | jq -e --arg v "$VERSION_NAME" '.version == $v' >/dev/null
# Guard against accidental key rotation even when an administrator changes the secret.
previous=$(gh release list --exclude-drafts --exclude-pre-releases --limit 1 --json tagName --jq '.[0].tagName // empty')
if [[ -n "$previous" ]]; then
  [[ "$previous" == *-jp.* ]]
  gh release download "$previous" --pattern certificate.sha256 --dir "$RUNNER_TEMP/previous"
  cmp "$RUNNER_TEMP/previous/certificate.sha256" "$RUNNER_TEMP/certificate.sha256"
fi
git push origin refs/heads/ja:refs/heads/ja
cd "$RUNNER_TEMP"
sha256sum --check SHA256SUMS
gh release create "$VERSION_NAME" --draft --target "$CANDIDATE" \
  --title "Tag Tracker 日本語版 $VERSION_NAME" --notes-file prepared/notes.txt \
  TagTracker-JP.apk SHA256SUMS certificate.sha256
digest=$(gh api "repos/$GH_REPO/releases?per_page=100" | jq -er --arg t "$VERSION_NAME" '
  .[] | select(.tag_name == $t and .draft) | .assets[] | select(.name == "TagTracker-JP.apk") | .digest')
test "$digest" = "sha256:$(cut -d' ' -f1 SHA256SUMS)"
gh release edit "$VERSION_NAME" --draft=false --latest
test "$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)" = "$VERSION_NAME"
