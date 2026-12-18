#!/usr/bin/env bash
set -euo pipefail
[[ "$GITHUB_REPOSITORY" == neco222/FindLog || "$GITHUB_REPOSITORY" == neco222/tag-tracker.JP ]]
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
  printf 'FindLog %s\n\n' "$VERSION_NAME"
  cat ja/notes.txt
  printf '\n対応ソース https://github.com/%s/tree/%s\n' "$GH_REPO" "$GITHUB_SHA"
} > "$RUNNER_TEMP/notes.txt"
# Keep the previous source link working, using only fast-forward updates.
test "$(git ls-remote origin refs/heads/main | cut -f1)" = "$GITHUB_SHA"
git push origin "$GITHUB_SHA:refs/heads/ja"
cd "$RUNNER_TEMP"
sha256sum --check SHA256SUMS
cmp FindLog.apk TagTracker-JP.apk
gh release create "$VERSION_NAME" --draft --target "$GITHUB_SHA" \
  --title "FindLog $VERSION_NAME" --notes-file notes.txt \
  FindLog.apk TagTracker-JP.apk SHA256SUMS certificate.sha256
assets=$(gh api "repos/$GH_REPO/releases?per_page=100" | jq -ce --arg t "$VERSION_NAME" '
  .[] | select(.tag_name == $t and .draft) | .assets')
for file in FindLog.apk TagTracker-JP.apk SHA256SUMS certificate.sha256; do
  digest=$(jq -er --arg n "$file" '.[] | select(.name == $n and .state == "uploaded") | .digest' <<< "$assets")
  test "$digest" = "sha256:$(sha256sum "$file" | cut -d' ' -f1)"
done
gh release edit "$VERSION_NAME" --draft=false --latest
test "$(gh api "repos/$GH_REPO/releases/latest" --jq .tag_name)" = "$VERSION_NAME"
# Exercise the URL built into installed v3/v4.0 clients, including GitHub's rename redirects.
old=neco222/tag-tracker.JP
curl_opts=(--silent --show-error --fail --location --proto '=https' --max-redirs 4 --retry 3 --retry-all-errors --max-time 90)
curl "${curl_opts[@]}" -A TagTracker-JP "https://api.github.com/repos/$old/releases/latest" -o legacy-release.json
jq -e --arg ver "$VERSION_NAME" --arg sha "sha256:$(sha256sum FindLog.apk | cut -d' ' -f1)" '
  .tag_name == $ver and .draft == false and .prerelease == false and
  any(.assets[]; .name == "TagTracker-JP.apk" and .state == "uploaded" and .digest == $sha)
' legacy-release.json
curl "${curl_opts[@]}" -A TagTracker-JP "https://github.com/$old/releases/download/$VERSION_NAME/TagTracker-JP.apk" -o legacy-client.apk
cmp legacy-client.apk FindLog.apk
