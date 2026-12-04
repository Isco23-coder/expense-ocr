#!/usr/bin/env bash
# Builds the release APK and puts it in updates/ with a fresh latest.json.
# Then commit and push: phones see the update next time the app opens.
#   scripts/publish.sh "First note" "Second note" ...
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f signing/release.jks ] || { echo "signing/release.jks missing: run scripts/unlock-key.sh first"; exit 1; }
./gradlew assembleRelease -q
apk=app/build/outputs/apk/release/app-release.apk
code=$(grep -E 'versionCode = ' app/build.gradle.kts | grep -oE '[0-9]+')
name=$(grep -E 'versionName = ' app/build.gradle.kts | grep -oE '"[^"]+"' | tr -d '"')
repo=$(grep -oE '"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"' app/build.gradle.kts | head -1 | tr -d '"')
rm -f updates/*.apk
out="updates/Expenses-$name.apk"
cp "$apk" "$out"
sha=$(sha256sum "$out" | cut -d' ' -f1)
size=$(stat -c %s "$out")
notes=$(printf '%s\n' "$@" | python3 -c 'import json,sys; print(json.dumps([l.rstrip("\n") for l in sys.stdin if l.strip()], ensure_ascii=False))')
cat > updates/latest.json <<JSON
{
  "versionCode": $code,
  "versionName": "$name",
  "apk": "https://raw.githubusercontent.com/$repo/main/$out",
  "sha256": "$sha",
  "size": $size,
  "notes": $notes
}
JSON
echo "Ready: $out ($size bytes). Commit and push updates/ to publish."
