#!/bin/bash
# Builds jarvis.apk. Run in Git Bash from this folder.
set -e; cd "$(dirname "$0")"
[ -d sdk/android-15 ] || { echo "The build tools are missing. Run: bash setup.sh"; exit 1; }
[ -f jarvis.keystore ] && [ -f keystore.pass ] || { echo "The signing key is missing. Unzip nikhil-keys.zip into the main folder. The app on the phone only accepts updates signed with that key."; exit 1; }
J=$(echo sdk/jdk-17*/bin); B=sdk/android-15; P=sdk/android-35/android.jar
export JAVA_HOME="$(cygpath -w "$PWD/$J/..")"; export PATH="$PWD/$J:$PATH"
rm -rf out; mkdir -p out/{cls,dex,tcls,scls,apk/assets,apk/lib/arm64-v8a}
# Four parts at the same time. Each one stops the build when it fails.
trap 'kill $(jobs -p) 2>/dev/null' EXIT
( set -e; javac -encoding UTF-8 -d out/tcls src/com/jarvis/phone/Commands.java src/com/jarvis/phone/Tongue.java src/com/jarvis/phone/When.java src/com/jarvis/phone/Sum.java src/com/jarvis/phone/Tips.java src/com/jarvis/phone/Guess.java src/com/jarvis/phone/Words.java src/com/jarvis/phone/More.java src/com/jarvis/phone/Chat.java src/com/jarvis/phone/Places.java src/com/jarvis/phone/Usual.java test/TestCommands.java test/TestWhen.java; java -Dfile.encoding=UTF-8 -cp out/tcls com.jarvis.phone.TestCommands; java -Dfile.encoding=UTF-8 -cp out/tcls com.jarvis.phone.TestWhen ) & TESTS=$!
( set -e; javac -encoding UTF-8 -cp libs/jna.jar -d out/scls src/com/jarvis/phone/Clean.java src/com/jarvis/phone/Wake.java src/com/jarvis/phone/Net.java src/com/jarvis/phone/Who.java test/TestSound.java; java -cp "out/scls;libs/jna.jar" com.jarvis.phone.TestSound ) & SOUND=$!
( set -e; $B/aapt2 compile --dir res -o out/res.zip
$B/aapt2 link -o out/base.apk -I $P --manifest AndroidManifest.xml out/res.zip ) & LOOK=$!
( set -e; javac -encoding UTF-8 -Xlint:-options -source 17 -target 17 -cp "$P;libs/vosk.jar;libs/jna.jar" -d out/cls src/com/jarvis/phone/*.java
jar cf out/app.jar -C out/cls .
java -cp $B/lib/d8.jar com.android.tools.r8.D8 --release --min-api 30 --lib $P --output out/dex out/app.jar libs/vosk.jar libs/jna.jar ) & CODE=$!
wait $TESTS; wait $SOUND; wait $LOOK; wait $CODE
cp -r model/vosk-model-small-en-in-0.4 out/apk/assets/model; cp -r model/ear out/apk/assets/ear; cp libs/arm64/*.so out/apk/lib/arm64-v8a/; cp out/dex/*.dex out/apk/
cp ../ui/logo.png out/apk/assets/
cp out/base.apk out/u.apk; jar uf out/u.apk -C out/apk .
$B/zipalign -f 4 out/u.apk out/a.apk
java -jar $B/lib/apksigner.jar sign --ks jarvis.keystore --ks-pass file:keystore.pass --out jarvis.apk out/a.apk
java -jar $B/lib/apksigner.jar verify jarvis.apk && ls -la jarvis.apk; $B/aapt2 dump permissions jarvis.apk; rm -rf out
