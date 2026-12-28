#!/bin/sh
# Telecharge ce qu'il faut pour win/build.py dans le dossier $1 : Java et Node pour Windows 64 bits (versions et empreintes fixes).
set -e
mkdir -p "$1"; cd "$1"
get() { [ -f $1 ] || curl -fsSL --retry 3 -o $1 "$2"; echo "$3  $1" | sha256sum -c -; }
get jre.zip "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.8%2B9/OpenJDK21U-jre_x64_windows_hotspot_21.0.8_9.zip" 238d74ec4ec9422d416fa98805ba375eecd8bc8f971bd0c61a21051a4fe42db8
get node.tgz "https://registry.npmjs.org/node-win-x64/-/node-win-x64-18.9.0.tgz" 3f8c59b9ed24ec39267e7d85aa8865f2f1704b17fdfce530bebf22c679c87ad4
rm -rf jre x; mkdir x; unzip -q jre.zip -d x; mv x/jdk-21.0.8+9-jre jre; tar xzf node.tgz -C x; mv x/package/bin/node.exe node.exe; rm -rf x
