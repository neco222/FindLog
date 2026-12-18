#!/usr/bin/env bash
# This job is disposable. No write token, signing credentials or shared Gradle cache.
set -euo pipefail
test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
git diff --exit-code HEAD --
test "$VERSION_NAME" = "$(jq -er '.base' ja/build.json)-jp.$VERSION_CODE"
pin=$(jq -er '.vendor' ja/build.json)
[[ "$pin" =~ ^[0-9a-f]{40}$ ]]
git init -q vendor/GoogleFindMyTools
git -C vendor/GoogleFindMyTools fetch --no-tags --depth=1 https://github.com/leonboe1/GoogleFindMyTools.git "$pin"
git -C vendor/GoogleFindMyTools checkout -q --detach FETCH_HEAD
test "$(git -C vendor/GoogleFindMyTools rev-parse HEAD)" = "$pin"
for patch in vendor-patches/*.patch; do
  git -C vendor/GoogleFindMyTools apply "$PWD/$patch"
done
cd android
gradle --no-daemon :app:assembleRelease
cp app/build/outputs/apk/release/app-release-unsigned.apk "$RUNNER_TEMP/unsigned.apk"
