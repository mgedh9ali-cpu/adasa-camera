#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME}" "${JAVA_HOME:?Set JAVA_HOME}"
export PATH="$JAVA_HOME/bin:$PATH"
b="$ANDROID_HOME/build-tools/35.0.0"
j="$ANDROID_HOME/platforms/android-36/android.jar"
out="$(pwd)/app/build/manual"
mkdir -p "$out" 
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
javac --release 17 -cp "$j" -d "$tmp/classes" $(find app/src/main/java core/src/main/java -name '*.java')
sed 's/<manifest /<manifest android:versionCode="3" android:versionName="0.3.0-alpha" package="com.adasa.camera" /;s#<uses-permission#<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="35"/>\n    <uses-permission#' app/src/main/AndroidManifest.xml > "$tmp/AndroidManifest.xml"
"$b/aapt2" compile --dir app/src/main/res -o "$tmp/res.zip"
"$b/aapt2" link -I "$j" --manifest "$tmp/AndroidManifest.xml" -o "$tmp/unsigned.apk" "$tmp/res.zip"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$b/d8" --min-api 29 --lib "$j" --output "$tmp/dex" "$tmp/classes.jar"
(cd "$tmp/dex" && zip -q "$tmp/unsigned.apk" classes*.dex)
"$b/zipalign" -f -p 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
key="${ADASA_DEBUG_KEYSTORE:-$out/debug.jks}"
if [[ ! -f "$key" ]]; then keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Adasa Development,O=Development,C=US"; fi
"$b/apksigner" sign --ks "$key" --ks-pass pass:android --key-pass pass:android --out "$out/Adasa-0.3.0-alpha.apk" "$tmp/aligned.apk"
"$b/apksigner" verify --verbose "$out/Adasa-0.3.0-alpha.apk"
