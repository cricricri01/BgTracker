"""aapt (API 33) ne connait pas le type de service "specialUse" (API 34) : on remplace la valeur provisoire
mediaProjection (0x20) par specialUse (0x40000000) dans le manifeste compile."""
import struct, sys, zipfile
src, dst = sys.argv[1:]
a, b = struct.pack('<HBBI', 8, 0, 0x11, 0x20), struct.pack('<HBBI', 8, 0, 0x11, 0x40000000)
with zipfile.ZipFile(src) as i, zipfile.ZipFile(dst, 'w') as o:
    for e in i.infolist():
        d = i.read(e)
        if e.filename == 'AndroidManifest.xml':
            assert d.count(a) == 2, d.count(a); d = d.replace(a, b)
        o.writestr(e, d)
