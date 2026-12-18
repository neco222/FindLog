#!/usr/bin/env bash
# This job is disposable. No write token, signing credentials or shared Gradle cache.
set -euo pipefail
git clone --single-branch --branch ja "$RUNNER_TEMP/prepared/candidate.bundle" source
cd source
test "$(git rev-parse HEAD)" = "$CANDIDATE"
test "$(jq -r .version ja/build.json)" = "$VERSION_NAME"
test "$(jq -r .code ja/build.json)" = "$VERSION_CODE"
pin=$(jq -r .vendor ja/build.json)
[[ "$pin" =~ ^[0-9a-f]{40}$ ]]
git init -q vendor/GoogleFindMyTools
git -C vendor/GoogleFindMyTools fetch --no-tags --depth=1 https://github.com/leonboe1/GoogleFindMyTools.git "$pin"
git -C vendor/GoogleFindMyTools checkout -q --detach FETCH_HEAD
for patch in vendor-patches/*.patch; do
  git -C vendor/GoogleFindMyTools apply "$PWD/$patch"
done
python3 -B ja/free_tests.py .
cd android
gradle --no-daemon :app:assembleRelease
cp app/build/outputs/apk/release/app-release-unsigned.apk "$RUNNER_TEMP/unsigned.apk"
