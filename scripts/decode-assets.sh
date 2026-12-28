#!/bin/sh
# Binary assets (launcher icons, logo, Gradle wrapper jar) are stored in
# this repo as base64 text (*.b64); decode them back to their real paths
# before building. CI runs the same step.
set -eu
cd "$(dirname "$0")/.."
find assets app/src/main/res gradle/wrapper -name '*.b64' | while read -r f; do
  dst="${f%.b64}"
  base64 -d "$f" > "$dst"
  echo "decoded $dst"
done
