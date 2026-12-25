#!/bin/sh
[ $1 = front ] && echo "ASN:0x0-0x1a01a:" || printf '"Hearthstone" ASN:0x0-0x1a01a: (in front)\n    bundleID="unity.Blizzard Entertainment.Hearthstone"\n    pid = 999999 type="Foreground"\n'
