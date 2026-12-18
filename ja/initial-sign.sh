#!/usr/bin/env bash
# First publication only. No credentials or unencrypted keys enter artifacts.
set -euo pipefail
set +x
trap 'echo "::error::Initial signature check failed on line $LINENO" >&2' ERR
umask 077
test "$GITHUB_REPOSITORY" = "neco222/tag-tracker.JP"
test "$GITHUB_REF" = refs/heads/main
test "$GITHUB_EVENT_NAME" = push
test "$GITHUB_RUN_ATTEMPT" = 1
test "$BEFORE" = 'bb8410b04b75020b00a9b4b2294155a1b4033161'
test ! -e "$RUNNER_TEMP/certificate.sha256"
test -z "$(git ls-remote origin refs/heads/signing-certificate 'refs/tags/*-jp.*')"
d=$(mktemp -d)
trap 'rm -rf -- "$d"' EXIT
keytool -genkeypair -noprompt -alias tagtracker-jp -keystore "$d/release.p12" \
  -storetype PKCS12 -storepass changeit -keypass changeit -keyalg RSA -keysize 3072 \
  -sigalg SHA256withRSA -validity 14610 -dname 'CN=Tag Tracker JP'
mkdir "$RUNNER_TEMP/escrow"
openssl cms -encrypt -binary -aes-256-gcm -in "$d/release.p12" -outform DER \
  -out "$RUNNER_TEMP/escrow/backup.cms" -recip ja/initial-recipient.txt \
  -keyopt rsa_padding_mode:oaep -keyopt rsa_oaep_md:sha256
keytool -exportcert -alias tagtracker-jp -keystore "$d/release.p12" -storetype PKCS12 \
  -storepass changeit | sha256sum | cut -d' ' -f1 > "$RUNNER_TEMP/escrow/certificate.sha256"
echo "Encrypted backup ready. Checking the APK."
JP_SIGNING_BUNDLE=$(base64 -w0 < "$d/release.p12")
export JP_SIGNING_BUNDLE
bash ja/sign.sh
unset JP_SIGNING_BUNDLE
cmp "$RUNNER_TEMP/escrow/certificate.sha256" "$RUNNER_TEMP/certificate.sha256"
