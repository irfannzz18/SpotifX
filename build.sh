#!/bin/bash
# Builds SpotifX.apk on Ubuntu (also used by GitHub Actions)
set -e
M=app/src/main
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/classes
javac --release 8 -cp $J -d out/classes $M/java/com/spotifx/app/MainActivity.java
dalvik-exchange --dex --output=out/classes.dex out/classes
aapt package -f -M $M/AndroidManifest.xml -S $M/res -A $M/assets -I $J -F out/unsigned.apk
(cd out && aapt add unsigned.apk classes.dex)
zipalign -f 4 out/unsigned.apk out/aligned.apk
keytool -genkeypair -keystore out/key.jks -storepass android -keypass android -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname CN=SpotifX
apksigner sign --ks out/key.jks --ks-pass pass:android --out SpotifX.apk out/aligned.apk
apksigner verify SpotifX.apk
