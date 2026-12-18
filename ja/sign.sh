#!/usr/bin/env bash
# This script runs on a new runner and never executes the upstream Gradle build.
set -euo pipefail
umask 077
trap 'echo "::error::APK signing check failed on line $LINENO" >&2' ERR
cd "$RUNNER_TEMP"
: "${JP_SIGNING_BUNDLE:?Missing JP_SIGNING_BUNDLE. Refusing to sign with a temporary key.}"
keydir=$(mktemp -d)
trap 'rm -rf -- "$keydir"' EXIT
key="$keydir/sign.p12"
# Accept both a standard keytool PKCS12 and a device-generated PKCS8/X.509 pair.
if [[ "$JP_SIGNING_BUNDLE" == ttjp1:* ]]; then
  IFS=: read -r kind private cert extra <<< "$JP_SIGNING_BUNDLE"
  unset JP_SIGNING_BUNDLE
  [[ -z "$extra" && -n "$private" && -n "$cert" ]]
  printf '%s' "$private" | base64 --decode | openssl pkey -inform DER -out "$keydir/key.pem"
  unset private
  printf '%s' "$cert" | base64 --decode | openssl x509 -inform DER -out "$keydir/cert.pem"
  unset cert
  openssl verify -check_ss_sig -CAfile "$keydir/cert.pem" "$keydir/cert.pem"
  openssl pkcs12 -export -inkey "$keydir/key.pem" -in "$keydir/cert.pem" \
    -name tagtracker-jp -passout pass:changeit -out "$key"
else
  printf '%s' "$JP_SIGNING_BUNDLE" | base64 --decode > "$key"
  unset JP_SIGNING_BUNDLE
fi
tools=$(find -L "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
echo "Using Android build-tools ${tools##*/}"
test -x "$tools/apksigner"
apk=TagTracker-JP.apk
"$tools/zipalign" -c 4 unsigned.apk
keytool -exportcert -alias tagtracker-jp -keystore "$key" -storetype PKCS12 -storepass changeit \
    | sha256sum | cut -d' ' -f1 > certificate.sha256
grep -qxE '[a-f0-9]{64}' certificate.sha256
"$tools/apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias tagtracker-jp \
    --ks-pass pass:changeit --key-pass pass:changeit --out "$apk" unsigned.apk
"$tools/apksigner" verify --verbose --print-certs "$apk" | tee verified.txt
tr -d ' :' < verified.txt | grep -iqF "$(cat certificate.sha256)"
"$tools/aapt" dump badging "$apk" > badging.txt
grep '^package:' badging.txt
python3 - "$VERSION_CODE" "$VERSION_NAME" <<'PYTHON'
import re, sys
line = next(s for s in open('badging.txt') if s.startswith('package:'))
fields = dict(re.findall(r"([a-zA-Z]+)='([^']*)'", line))
if (fields.get('name'), fields.get('versionCode'), fields.get('versionName')) != ('com.tagtracker.app.jp', *sys.argv[1:]):
    raise ValueError('Package or version mismatch')
PYTHON
sha256sum "$apk" > SHA256SUMS
