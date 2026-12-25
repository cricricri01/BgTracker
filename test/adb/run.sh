#!/bin/bash
# apt install adb libbctls-java
cd "$(dirname "$0")/../.."; unset _JAVA_OPTIONS JAVA_TOOL_OPTIONS; T=$(mktemp -d); mkdir $T/c $T/dev $T/cli $T/home; BC=$(ls /usr/share/java/bc*.jar | tr '\n' ':'); javac -encoding UTF-8 -nowarn -cp $BC -d $T/c src/fr/perso/bgtracker/{Adb,Tls13}.java $(find lib/src/io -name '*.java') test/adb/*.java 2>&1 | grep -A2 rror
timeout 80 java -cp $T/c:$BC fr.perso.bgtracker.FakeDevice $T/dev > $T/dev.log 2>&1 &
D=$!; trap "kill $D" EXIT
sleep 3; echo "== vrai adb"; export HOME=$T/home; timeout 20 adb pair 127.0.0.1:45001 482913; timeout 20 adb connect 127.0.0.1:45002; timeout 10 adb devices; timeout 10 adb -s 127.0.0.1:45002 exec-out echo vrai adb ok; adb kill-server
echo "== mon client"; timeout 40 java -cp $T/c:$BC fr.perso.bgtracker.ClientTest $T/cli; md5sum journaux/Power.txt; echo "== journal du faux appareil"; cat $T/dev.log
