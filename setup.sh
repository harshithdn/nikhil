#!/bin/bash
# Gets the free tools that build Nikhil on a new Windows laptop: about 325 MB from Google and Adoptium. Run once in Git Bash: bash setup.sh
set -e; cd "$(dirname "$0")"; T=/c/Windows/System32/tar.exe; G=https://dl.google.com/android/repository
get() { # address, kind of checksum, checksum, folder to put it in, folder it makes
  [ -d "$4/$5" ] && { echo "already here: $5"; return; }
  echo "getting $5"; mkdir -p "$4"; curl -fL --retry 3 -# -o "$4/part.zip" "$1"
  echo "$3 *$4/part.zip" | $2 -c --quiet || { rm -f "$4/part.zip"; echo "The download of $5 is damaged. Please run this again."; exit 1; }
  "$T" -xf "$(cygpath -w "$4/part.zip")" -C "$(cygpath -w "$4")"; rm -f "$4/part.zip"; [ -d "$4/$5" ] || { echo "$5 is missing after unpacking."; exit 1; }
}
get "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jdk_x64_windows_hotspot_17.0.21.1_2.zip" sha256sum eafba0944f777abdc74d5aad16049c9b5a1275b6ce99e2939ba9f7f3e6f08c87 android/sdk "jdk-17.0.21.1+2"
get $G/build-tools_r35.0.1_windows.zip sha1sum 1cbfa5564b62504a1111352edda35914cf723a20 android/sdk android-15
get $G/platform-35_r02.zip sha1sum 0bb560a90a7a2cbd0dd8348224d518b638fe7949 android/sdk android-35
get $G/platform-tools_r37.0.3-win.zip sha1sum 7fea85bc18d0480bc81d3603952d666f49496e5a tools platform-tools
[ -f android/jarvis.keystore ] && [ -f android/keystore.pass ] && echo "Ready. Build with: bash android/build.sh" || echo "Tools are ready. Now unzip nikhil-keys.zip into this folder, then run: bash android/build.sh"
