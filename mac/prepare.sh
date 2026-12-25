#!/bin/sh
# Telecharge ce qu'il faut pour mac/pkg.py dans le dossier $1 : Java et Node pour Mac (versions et empreintes fixes), mkbom.
set -e
mkdir -p "$1"; cd "$1"
get() { [ -f $1 ] || curl -fsSL --retry 3 -o $1 "$2"; echo "$3  $1" | sha256sum -c -; }
get jre.tgz "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.8%2B9/OpenJDK21U-jre_aarch64_mac_hotspot_21.0.8_9.tar.gz" 7849fd9e0d48c6638a1f82a81000ef170e32600fd7a32fc257668e7e7ae041b4
get node.tgz "https://registry.npmjs.org/node-darwin-arm64/-/node-darwin-arm64-18.9.0.tgz" 14787ce143466c4f8a9bf1ad2434fd39d24b4b3ba4ee3f34c7bb455f21aeb13f
rm -rf jre x bomutils; mkdir x; tar xzf jre.tgz -C x; mv x/jdk-21.0.8+9-jre jre; tar xzf node.tgz -C x; mv x/package/bin/node node; rm -rf x
git clone -q https://github.com/hogliux/bomutils bomutils; git -C bomutils checkout -q c247002e2f49878bab32dd0fcf805810ae0992cb; make -s -C bomutils; cp bomutils/build/bin/mkbom mkbom
