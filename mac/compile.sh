#!/bin/sh
# Compile la version Mac dans $1 (JDK 21). Le code de l'appli Android est repris tel quel, sauf les fichiers remplaces dans mac/src.
set -e
cd "$(dirname "$0")"; O=$1; J=$(dpkg -L libandroid-json-org-java | grep '\.jar$' | tail -1); rm -rf $O; mkdir -p $O/cls $O/assets/icons
L=$(for f in ../src/fr/perso/bgtracker/*.java; do n=$(basename $f); case $n in Adb.java|PairService.java|Tls13.java|Restart.java) ;; *) [ -f src/fr/perso/bgtracker/$n ] || echo $f;; esac; done)
javac -encoding UTF-8 --release 21 --enable-preview -Xlint:none -nowarn -cp "$J" -d $O/cls $L $(find src rt -name '*.java')
(cd $O/cls && jar xf "$J" && rm -rf META-INF && jar cf ../bgtracker.jar .)
cp ../assets/* $O/assets/; rm -f $O/assets/sim.html; cp app/sim-node.js $O/assets/; cp ../res/drawable/*.xml $O/assets/icons/
