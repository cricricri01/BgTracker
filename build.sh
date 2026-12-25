#!/bin/sh
# Ubuntu 24.04 : apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java android-sdk-platform-23 android-framework-res openjdk-21-jdk-headless
set -e
cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar; F=/usr/share/android-framework-res/framework-res.apk
V=$(sed -n 's/.*String VERSION = "\([0-9.]*\)".*/\1/p' src/fr/perso/bgtracker/Update.java); grep -q "versionName=\"$V\"" AndroidManifest.xml || { echo "version du manifeste differente de $V"; exit 1; }
B=$(mktemp -d); mkdir -p $B/gen $B/cls dist
aapt package -f -m -J $B/gen -M AndroidManifest.xml -S res -A assets -I $F -F $B/app.apk
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $J -nowarn -d $B/cls $(find src lib/src lib/gen $B/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=$B/classes.dex $B/cls
(cd $B && aapt add app.apk classes.dex >/dev/null)
[ -f perso.keystore ] || keytool -genkeypair -keystore perso.keystore -storepass bgtracker -keypass bgtracker -alias perso -keyalg RSA -keysize 2048 -validity 10000 -dname CN=BGTracker
python3 patch_manifest.py $B/app.apk $B/patched.apk
zipalign -f 4 $B/patched.apk $B/aligned.apk
apksigner sign --ks perso.keystore --ks-pass pass:bgtracker --min-sdk-version 26 --out dist/BGTracker.apk $B/aligned.apk
apksigner verify --verbose dist/BGTracker.apk | head -5
