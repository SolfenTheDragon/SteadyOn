#!/usr/bin/env bash
# check-release.sh OUTPUT_FOLDER: checks both signed apps, then copies them there with their checksums.
# STEADYON_CERT_SHA256 is the fingerprint of the key's certificate. The wrong key would lock people out of updates.
set -euo pipefail
out=$1
fail() { echo "::error::$1"; exit 1; }
wanted=$(printf %s "${STEADYON_CERT_SHA256:-}" | tr -d ': ' | tr A-F a-f)
[[ "$wanted" =~ ^[0-9a-f]{64}$ ]] || fail "STEADYON_CERT_SHA256 is not set to a SHA-256 fingerprint. See docs/RELEASING.md"
value() { sed -n "s/^$1 = \"\(.*\)\"/\1/p" gradle/libs.versions.toml; }
name=$(value appVersionName)
code=$(value appVersionCode)
tools=$(printf '%s\n' "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)

mkdir -p "$out"
for app in androidApp:phone wearApp:watch; do
  apk=${app%:*}/build/outputs/apk/release/${app%:*}-release.apk
  [ -f "$apk" ] || fail "$apk is missing. Without a key the build makes an unsigned file"
  signers=$("${tools}apksigner" verify --print-certs "$apk" | sed -n 's/^.*certificate SHA-256 digest: //p' | tr -d '\r' | sort -u)
  [ "$signers" = "$wanted" ] || fail "$apk is signed with another key: $signers"
  about=$("${tools}aapt2" dump badging "$apk" | tr -d '\r')
  grep -q "^package: name='dev.steadyon.app' versionCode='$code' versionName='$name'" <<< "$about" || fail "$apk has the wrong ID or version"
  ! grep -q '^application-debuggable' <<< "$about" || fail "$apk is a debug build"
  ! grep -q "android.permission.INTERNET'" <<< "$about" || fail "$apk asks for internet access, which the privacy page rules out"
  grep -q '/licenses.txt$' <<< "$(unzip -Z1 "$apk" | tr -d '\r')" || fail "$apk has no open-source notices"
  cp "$apk" "$out/SteadyOn-${app#*:}-$name.apk"
done
(cd "$out" && sha256sum ./*.apk | sed 's|\./||' > SHA256SUMS.txt && cat SHA256SUMS.txt)
