#!/usr/bin/env bash
set -euo pipefail
./gradlew :app:assembleRelease -PkaitoRelease=true -PtmVersionName=0.0.1 -PtmVersionCode=199 \
  -PtmFdroid=true -PtmSupport=off -PtmAbis=arm64-v8a,armeabi-v7a
mkdir -p unsigned
cp app/build/outputs/apk/release/app-universal-release-unsigned.apk unsigned/universal.apk
cp app/build/outputs/apk/release/app-arm64-v8a-release-unsigned.apk unsigned/arm64-v8a.apk
