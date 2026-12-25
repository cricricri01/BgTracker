#!/usr/bin/env python3
"""Fabrique BGTracker-Mac.pkg (Apple Silicon) depuis Linux.
Usage : python3 mac/pkg.py <dossier de travail> <sortie.pkg>
Le dossier de travail contient : jre/ (JRE Temurin 21 macOS aarch64), node (binaire macOS arm64), mkbom (bomutils). Il faut aussi pip install ziglang pillow."""
import gzip, hashlib, io, os, plistlib, re, shutil, stat, struct, subprocess, sys, time, zlib
from PIL import Image, ImageDraw
here = os.path.dirname(os.path.abspath(__file__)); W, OUT = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2]); VERSION = re.search(r'VERSION = "([\d.]+)"', open(here + '/../src/fr/perso/bgtracker/Update.java').read()).group(1); ID = 'fr.perso.bgtracker'
root = W + '/root'; app = root + '/BG Tracker.app/Contents'; shutil.rmtree(root, True); os.makedirs(app + '/MacOS'); os.makedirs(app + '/Resources')
# --- contenu
subprocess.check_call(['sh', here + '/compile.sh', W + '/build'])
shutil.copytree(W + '/build/assets', app + '/Resources/assets'); shutil.copy(W + '/build/bgtracker.jar', app + '/Resources/')
shutil.copytree(W + '/jre', app + '/runtime', symlinks=True); shutil.copy(W + '/node', app + '/Resources/node'); shutil.copytree(here + '/licences', app + '/Resources/licences')
subprocess.check_call([sys.executable, '-m', 'ziglang', 'cc', '-target', 'aarch64-macos.11.0', '-O2', '-o', app + '/MacOS/BG Tracker', here + '/app/launcher.c'])
def icon(n):
    S = 2048; im = Image.new('RGBA', (S, S)); d = ImageDraw.Draw(im); k = S / 1024; d.rounded_rectangle([100 * k, 100 * k, 924 * k, 924 * k], 185 * k, fill=(0x1D, 0x22, 0x2A, 255))
    u = lambda x, y: (S / 2 + (x - 54.5) * 10.2 * k, S / 2 + (y - 57) * 10.2 * k)
    for x, y, w, h, c in ((32, 58, 11, 18, 0xF2BC4B), (49, 46, 11, 30, 0xF2BC4B), (66, 32, 11, 44, 0xF2BC4B), (30, 79, 49, 3, 0xF1F3F7)): d.rectangle([*u(x, y), *u(x + w, y + h)], fill=(c >> 16, c >> 8 & 255, c & 255, 255))
    b = io.BytesIO(); im.resize((n, n), Image.LANCZOS).save(b, 'PNG'); return b.getvalue()
parts = b''.join(t + struct.pack('>I', len(p) + 8) + p for t, p in ((t, icon(n)) for t, n in ((b'ic11', 32), (b'ic12', 64), (b'ic07', 128), (b'ic08', 256), (b'ic09', 512), (b'ic10', 1024))))
open(app + '/Resources/icone.icns', 'wb').write(b'icns' + struct.pack('>I', len(parts) + 8) + parts)
plistlib.dump({'CFBundleName': 'BG Tracker', 'CFBundleDisplayName': 'BG Tracker', 'CFBundleIdentifier': ID, 'CFBundleExecutable': 'BG Tracker', 'CFBundleIconFile': 'icone', 'CFBundlePackageType': 'APPL', 'CFBundleInfoDictionaryVersion': '6.0', 'CFBundleShortVersionString': VERSION, 'CFBundleVersion': VERSION, 'CFBundleDevelopmentRegion': 'fr', 'LSMinimumSystemVersion': '11.0', 'LSArchitecturePriority': ['arm64'], 'LSApplicationCategoryType': 'public.app-category.games', 'NSHighResolutionCapable': True, 'NSSupportsAutomaticGraphicsSwitching': True,
  'NSLocalNetworkUsageDescription': 'Pour synchroniser tes parties avec ta tablette ou ton téléphone.', 'NSBonjourServices': ['_bgtracker._tcp']}, open(app + '/Info.plist', 'wb')); open(app + '/PkgInfo', 'w').write('APPL????')
# --- archive cpio (format odc), liste pour le Bom
items = []
for d, ds, fs in os.walk(root):
    ds.sort(); items.append(d); items += [os.path.join(d, x) for x in ds if os.path.islink(os.path.join(d, x))]; items += [os.path.join(d, x) for x in sorted(fs)]
for p in items:
    if os.path.islink(p): continue
    x = os.path.isdir(p) or os.stat(p).st_mode & 0o111 or p.endswith(('/BG Tracker', '/node')); os.chmod(p, 0o755 if x else 0o644)
raw = io.BytesIO(); total = 0; now = int(time.time())
def entry(name, mode, data, ino, nlink=1): n = name.encode() + b'\0'; raw.write(b'070707%06o%06o%06o%06o%06o%06o%06o%011o%06o%011o' % (0, ino & 0o777777, mode, 0, 80, nlink, 0, now, len(n), len(data)) + n + data)
for i, p in enumerate(items):
    r = os.path.relpath(p, root); r = '.' if r == '.' else './' + r; st = os.lstat(p); data = os.readlink(p).encode() if stat.S_ISLNK(st.st_mode) else b'' if stat.S_ISDIR(st.st_mode) else open(p, 'rb').read(); total += len(data); entry(r, st.st_mode, data, i + 1)
entry('TRAILER!!!', 0, b'', 0); payload = gzip.compress(raw.getvalue(), 9, mtime=0)
subprocess.check_call([W + '/mkbom', '-u', '0', '-g', '80', root, W + '/Bom']); kb = total // 1024 + 1; n = len(items)
info = f'''<?xml version="1.0" encoding="utf-8"?>
<pkg-info overwrite-permissions="true" relocatable="false" identifier="{ID}" postinstall-action="none" version="{VERSION}" format-version="2" generator-version="InstallCmds-807 (21G115)" install-location="/Applications" auth="root"><payload numberOfFiles="{n}" installKBytes="{kb}"/><bundle path="./BG Tracker.app" id="{ID}" CFBundleShortVersionString="{VERSION}" CFBundleVersion="{VERSION}"/><bundle-version><bundle id="{ID}"/></bundle-version><upgrade-bundle><bundle id="{ID}"/></upgrade-bundle><update-bundle/><atomic-update-bundle/><strict-identifier><bundle id="{ID}"/></strict-identifier><relocate/></pkg-info>'''
dist = f'''<?xml version="1.0" encoding="utf-8"?>
<installer-gui-script minSpecVersion="1"><title>BG Tracker</title><options customize="never" require-scripts="false" hostArchitectures="arm64"/><domains enable_anywhere="false" enable_currentUserHome="false" enable_localSystem="true"/><volume-check><allowed-os-versions><os-version min="11.0"/></allowed-os-versions></volume-check><pkg-ref id="{ID}"/><choices-outline><line choice="default"><line choice="{ID}"/></line></choices-outline><choice id="default"/><choice id="{ID}" visible="false"><pkg-ref id="{ID}"/></choice><pkg-ref id="{ID}" version="{VERSION}" onConclusion="none" installKBytes="{kb}">#bgtracker.pkg</pkg-ref></installer-gui-script>'''
# --- conteneur xar
heap = io.BytesIO(); heap.write(b'\0' * 20); ids = [0]; sha = lambda b: hashlib.sha1(b).hexdigest()
def f(name, data, pack=True):
    ids[0] += 1; z = zlib.compress(data, 9) if pack else data; o = heap.tell(); heap.write(z); return f'<file id="{ids[0]}"><data><length>{len(z)}</length><offset>{o}</offset><size>{len(data)}</size><encoding style="application/{"x-gzip" if pack else "octet-stream"}"/><extracted-checksum style="sha1">{sha(data)}</extracted-checksum><archived-checksum style="sha1">{sha(z)}</archived-checksum></data><type>file</type><name>{name}</name><mode>0644</mode></file>'
body = f('Distribution', dist.encode()); ids[0] += 1; k = ids[0]; body += f'<file id="{k}"><type>directory</type><name>bgtracker.pkg</name><mode>0755</mode>' + f('Bom', open(W + '/Bom', 'rb').read()) + f('Payload', payload, False) + f('PackageInfo', info.encode()) + '</file>'
toc = f'<?xml version="1.0" encoding="UTF-8"?><xar><toc><creation-time>{time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime())}</creation-time><checksum style="sha1"><offset>0</offset><size>20</size></checksum>{body}</toc></xar>'.encode(); z = zlib.compress(toc, 9); h = bytearray(heap.getvalue()); h[:20] = hashlib.sha1(z).digest()
open(OUT, 'wb').write(b'xar!' + struct.pack('>HHQQI', 28, 1, len(z), len(toc), 1) + z + h); print(OUT, os.path.getsize(OUT) >> 20, 'Mo,', n, 'éléments,', kb >> 10, 'Mo installés')
