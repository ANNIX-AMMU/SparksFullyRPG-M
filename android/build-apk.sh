#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME or ANDROID_SDK_ROOT}}"
tools_dir="$sdk_dir/build-tools/34.0.0"
android_jar="$sdk_dir/platforms/android-34/android.jar"
apk="$PWD/dist/FullySparksRPG-M_0.2.12_Android.apk"
work_dir="$(mktemp -d)"
trap 'rm -rf "$work_dir"' EXIT

mkdir -p dist "$work_dir"/{assets,classes,dex}
cp index.html "$work_dir/assets/index.html"
mkdir -p "$work_dir/assets/resources/ads"
cp resources/ads/house-ads.js "$work_dir/assets/resources/ads/"
cp resources/live-patch/ember-road.resources.pack "$work_dir/assets/"

javac -source 8 -target 8 -bootclasspath "$android_jar" \
  -d "$work_dir/classes" android/MainActivity.java android/LivePatchReceiver.java android/InstalledMeshPack.java android/offline/AdsController.java
"$tools_dir/d8" --min-api 23 --lib "$android_jar" --output "$work_dir/dex" \
  "$work_dir"/classes/com/annixammu/sparksfullyrpg/*.class

"$tools_dir/aapt2" compile --dir android/res -o "$work_dir/resources.zip"
"$tools_dir/aapt2" link -I "$android_jar" --manifest android/AndroidManifest.xml \
  -A "$work_dir/assets" -o "$work_dir/unsigned.apk" "$work_dir/resources.zip"
zip -jq "$work_dir/unsigned.apk" "$work_dir/dex/classes.dex"
"$tools_dir/zipalign" -f 4 "$work_dir/unsigned.apk" "$work_dir/aligned.apk"

if [[ -z "${APK_DEBUG_KEYSTORE:-}" ]]; then
  APK_DEBUG_KEYSTORE="$work_dir/debug.p12"
  keytool -genkeypair -keystore "$APK_DEBUG_KEYSTORE" -storepass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi

"$tools_dir/apksigner" sign --ks "$APK_DEBUG_KEYSTORE" --ks-pass pass:android \
  --ks-key-alias androiddebugkey --out "$apk" "$work_dir/aligned.apk"
"$tools_dir/apksigner" verify "$apk"
unzip -p "$apk" assets/index.html | cmp index.html
unzip -p "$apk" assets/ember-road.resources.pack | cmp resources/live-patch/ember-road.resources.pack
unzip -p "$apk" assets/resources/ads/house-ads.js | cmp resources/ads/house-ads.js
