#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${KAITO_ANDROID_KEY:?Missing KAITO_ANDROID_KEY}"
export SIGN_DIR
SIGN_DIR="$(mktemp -d)"
trap 'rm -rf "$SIGN_DIR"' EXIT
fingerprint="$(/usr/bin/python3 scripts/kaito-certificate.py)"
unset KAITO_ANDROID_KEY
tools="$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -type d -name '[0-9]*' | sort -V | tail -1)"
mkdir -p dist
for abi in arm64-v8a universal; do
  out="dist/Kaito-Media-0.0.1-$abi.apk"
  "$tools/apksigner" sign --key "$SIGN_DIR/key.der" --cert "$SIGN_DIR/cert.der" --out "$out" "unsigned/$abi.apk"
  "$tools/apksigner" verify --verbose --print-certs "$out" > "$SIGN_DIR/check"
  # Build Tools 37 prefixes the signer with the signature scheme.
  grep -Fx 'Number of signers: 1' "$SIGN_DIR/check"
  actual="$(awk '/ certificate SHA-256 digest: / {print $NF}' "$SIGN_DIR/check" | sort -u)"
  if [[ "$actual" != "$fingerprint" ]]; then
    echo "APK signer digest mismatch" >&2
    exit 1
  fi
  "$tools/zipalign" -c -P 16 4 "$out"
  "$tools/aapt" dump badging "$out" > "$SIGN_DIR/badging"
  grep -F "package: name='io.github.qxjsb.kaitomedia' versionCode='199' versionName='0.0.1'" "$SIGN_DIR/badging"
  grep -F "application-label:'Kaito Media'" "$SIGN_DIR/badging"
  if grep -Eq "application-debuggable|android.permission.REQUEST_INSTALL_PACKAGES" "$SIGN_DIR/badging"; then exit 1; fi
done
printf '%s\n' "$fingerprint" > dist/SIGNER-SHA256.txt
(cd dist && sha256sum *.apk > SHA256SUMS && sha256sum -c SHA256SUMS)
