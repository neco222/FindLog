#!/usr/bin/env bash
# This script runs on a new runner and never executes the upstream Gradle build.
set -euo pipefail
umask 077
cd "$RUNNER_TEMP"
: "${JP_SIGNING_BUNDLE:?Missing JP_SIGNING_BUNDLE. Refusing to sign with a temporary key.}"
key=$(mktemp)
trap 'rm -f "$key"' EXIT
printf '%s' "$JP_SIGNING_BUNDLE" | base64 --decode > "$key"
unset JP_SIGNING_BUNDLE
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
test -x "$tools/apksigner"
apk=TagTracker-JP.apk
"$tools/zipalign" -c -P 16 4 unsigned.apk || "$tools/zipalign" -c 4 unsigned.apk
"$tools/apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias tagtracker-jp \
    --ks-pass pass:changeit --key-pass pass:changeit --out "$apk" unsigned.apk
"$tools/apksigner" verify --verbose --print-certs "$apk" > verified.txt
sed -n 's/^Signer #1 certificate SHA-256 digest: //p' verified.txt > certificate.sha256
grep -qxE '[a-f0-9]{64}' certificate.sha256
"$tools/aapt" dump badging "$apk" > badging.txt
grep -Fq "package: name='com.tagtracker.app.jp' versionCode='$VERSION_CODE' versionName='$VERSION_NAME'" badging.txt
sha256sum "$apk" > SHA256SUMS
