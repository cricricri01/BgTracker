export LC_ALL=C.UTF-8
unset _JAVA_OPTIONS JAVA_TOOL_OPTIONS; pgrep -x Xvfb >/dev/null || (Xvfb :7 -screen 0 1440x900x24 >/dev/null 2>&1 &) ; sleep 1; export DISPLAY=:7
exec java $JX --enable-preview --enable-native-access=ALL-UNNAMED -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dbg.assets=/tmp/mb/assets -Dbg.home=/tmp/mh -Dbg.hs=/tmp/hs -Dbg.conf=/tmp/hsconf -Dbg.lsapp=/tmp/ls.sh -Dbg.dnssd=/tmp/dnssd.sh  -cp /tmp/mb/bgtracker.jar:/tmp/mt Drive "$@"
