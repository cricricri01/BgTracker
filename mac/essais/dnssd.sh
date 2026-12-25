#!/bin/bash
D=/tmp/bj; mkdir -p $D
case $1 in
-R) echo $5 > $D/$2; trap "rm -f $D/$2; exit" TERM; while :; do sleep 0.2; done;;
-B) echo "Browsing for $2"; echo "Timestamp     A/R    Flags  if Domain               Service Type         Instance Name"; declare -A s; while :; do for f in $D/*; do [ -f $f ] && n=${f##*/} && [ -z "${s[$n]}" ] && s[$n]=1 && echo "10:00:00.000  Add        2   4 local.               _bgtracker._tcp.     $n"; done; sleep 0.3; done;;
-L) [ -f $D/$2 ] && echo "10:00:00.000  $2._bgtracker._tcp.local. can be reached at tablette.local.:$(cat $D/$2) (interface 4)"; sleep 60;;
-G) echo "10:00:00.000  Add  40000002  4 $3.                         127.0.0.1                                    120"; sleep 60;;
esac
