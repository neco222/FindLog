#!/usr/bin/env bash
set -euo pipefail
cd "$RUNNER_TEMP"
tools=$(find -L "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)
echo "Using Android build-tools ${tools##*/}"
test -x "$tools/apksigner"
apk=FindLog.apk
"$tools/zipalign" -c 4 "$apk"
echo 'a60bb5c3521bff116f3b5ed6abd15ca3e7c8e366f77358392ebcbb48dd44193d' > certificate.sha256
"$tools/apksigner" verify --verbose --print-certs "$apk" | tee verified.txt
grep -Eq '^Number of signers: 1$' verified.txt
grep -iE "^.*[Ss]igner[^[:cntrl:]]* certificate SHA-256 digest: $(cat certificate.sha256)$" verified.txt
"$tools/aapt" dump badging "$apk" > badging.txt
grep '^package:' badging.txt
python3 - "$VERSION_CODE" "$VERSION_NAME" <<'PYTHON'
import re, sys
line = next(s for s in open('badging.txt') if s.startswith('package:'))
fields = dict(re.findall(r"([a-zA-Z]+)='([^']*)'", line))
if (fields.get('name'), fields.get('versionCode'), fields.get('versionName')) != ('com.tagtracker.app.jp', *sys.argv[1:]):
    raise ValueError('Package or version mismatch')
PYTHON
grep -Fx "application-label:'FindLog'" badging.txt
# v3 and v4.0 require this exact asset name. Both URLs must serve the SAME signed bytes.
cp "$apk" TagTracker-JP.apk
sha256sum "$apk" TagTracker-JP.apk > SHA256SUMS
