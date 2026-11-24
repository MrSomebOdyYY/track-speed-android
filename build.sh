#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Use standard Android SDK paths, or pass explicit platform and tools paths.
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
platform="${ANDROID_PLATFORM_JAR:-$sdk/platforms/android-34/android.jar}"
tools="${ANDROID_BUILD_TOOLS:-$sdk/build-tools/34.0.0}"
[[ -f "$platform" && -x "$tools/aapt2" ]] || {
    echo "Install Android SDK Platform 34 and Build-Tools 34.0.0, then set ANDROID_HOME." >&2
    exit 1
}

mkdir -p build
staging=$(mktemp -d "$PWD/build/pack.XXXXXXXX")
trap 'rm -rf "$staging"' EXIT
mkdir -p "$staging"/{gen,classes,dex}
"$tools/aapt2" compile --dir res -o "$staging/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java "$staging/gen" \
    -o "$staging/resources.apk" "$staging/resources.zip"
"${JAVAC:-javac}" -encoding UTF-8 -source 8 -target 8 -classpath "$platform" -d "$staging/classes" \
    src/*.java "$staging/gen/local/track/speed/R.java"
jar cf "$staging/app.jar" -C "$staging/classes" .
"$tools/d8" --min-api 26 --lib "$platform" --output "$staging/dex" "$staging/app.jar"
(cd "$staging/dex" && zip -q "$staging/resources.apk" classes.dex)
"$tools/zipalign" -f 4 "$staging/resources.apk" "$staging/aligned.apk"

if [[ -n "${SIGN_KEYSTORE:-}" ]]; then
    : "${SIGN_ALIAS:?Set SIGN_ALIAS to the release key alias}"
    : "${SIGN_STORE_PASS:?Set SIGN_STORE_PASS for the signing keystore}"
    export SIGN_KEY_PASS="${SIGN_KEY_PASS:-$SIGN_STORE_PASS}"
    key="$SIGN_KEYSTORE"
    alias="$SIGN_ALIAS"
else
    key="$PWD/build/local-debug.p12"
    alias=androiddebugkey
    # Local developer key only. Release signing keys stay outside the project.
    export SIGN_STORE_PASS=android SIGN_KEY_PASS=android
    if [[ ! -f "$key" ]]; then
        keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass:env SIGN_STORE_PASS \
            -alias "$alias" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug"
    fi
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias "$alias" --ks-pass env:SIGN_STORE_PASS \
    --key-pass env:SIGN_KEY_PASS --out "$staging/TrackSpeed.apk" "$staging/aligned.apk"
"$tools/apksigner" verify "$staging/TrackSpeed.apk"
mv "$staging/TrackSpeed.apk" build/TrackSpeed.apk
echo "Built build/TrackSpeed.apk"
