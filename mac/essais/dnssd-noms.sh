#!/bin/bash
# faux Bonjour, fidele sur deux points : un nom repris trop vite devient "nom (2)", et les disparitions sont annoncees
D=$BJ; mkdir -p $D $D.old
case $1 in
-R) n="$2"; if [ -f "$D/$n" ] || { [ -f "$D.old/$n" ] && [ $(( $(date +%s) - $(stat -c %Y "$D.old/$n") )) -lt 4 ]; }; then n="$n (2)"; fi; echo $5 > "$D/$n"; trap 'rm -f "$D/$n"; touch "$D.old/$2"; exit' TERM; while :; do sleep 0.1; done;;
-B) declare -A s; while :; do for f in $D/*; do n=${f##*/}; [ -f "$f" ] && [ -z "${s[$n]}" ] && s[$n]=1 && echo "10:00:00.000  Add        2   4 local.               _bgtracker._tcp.     $n"; done; for n in "${!s[@]}"; do [ -n "${s[$n]}" ] && [ ! -f "$D/$n" ] && s[$n]= && echo "10:00:00.000  Rmv        2   4 local.               _bgtracker._tcp.     $n"; done; sleep 0.3; done;;
-L) [ -f "$D/$2" ] && echo "10:00:00.000  $2._bgtracker._tcp.local. can be reached at tablette.local.:$([[ -n "$BLOQUE" && "$2" == bgt-$BLOQUE* ]] && echo 1 || cat "$D/$2") (interface 4)"; sleep 60;;
-G) echo "10:00:00.000  Add  40000002  4 $3.                         127.0.0.1                                    120"; sleep 60;;
esac
