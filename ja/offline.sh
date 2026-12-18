#!/usr/bin/env bash
# Optional offline signing for maintainer pushes when the secret isn't configured.
set -euo pipefail
[[ "$GITHUB_EVENT_NAME" == push || "$GITHUB_EVENT_NAME" == workflow_dispatch ]] || {
    echo "::error::Set JP_SIGNING_BUNDLE for unattended releases."
    exit 1
}
file="signatures/$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT.json"
for attempt in {1..90}; do
    git fetch --quiet --no-tags origin refs/heads/signing-certificate
    if git cat-file -e "FETCH_HEAD:$file" 2>/dev/null; then
        git show "FETCH_HEAD:$file" > "$RUNNER_TEMP/signature.json"
        python3 -I ja/offline.py "$RUNNER_TEMP/unsigned.apk" "$RUNNER_TEMP/signature.json" "$RUNNER_TEMP/TagTracker-JP.apk"
        exit 0
    fi
    sleep 10
done
echo "::error::Offline APK signature not received."
exit 1
