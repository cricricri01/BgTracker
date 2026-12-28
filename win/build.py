#!/usr/bin/env python3
"""Fabrique BGTracker-Windows.exe (installateur, Windows 10 et 11 en 64 bits) depuis Linux.
Usage : python3 win/build.py <dossier de travail> <sortie.exe>
Le dossier de travail est rempli par win/prepare.sh. Il faut aussi : apt install nsis libjmdns-java libslf4j-java ; pip install ziglang pillow."""
import os, re, shutil, subprocess, sys
from PIL import Image, ImageDraw
here = os.path.dirname(os.path.abspath(__file__)); W, OUT = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2]); VERSION = re.search(r'VERSION = "([\d.]+)"', open(here + '/../src/fr/perso/bgtracker/Update.java').read()).group(1)
root = W + '/root'; app = root + '/app'; shutil.rmtree(root, True); os.makedirs(app); run = subprocess.check_call
# --- appli : la version Mac, plus la decouverte reseau propre a Windows
run(['sh', here + '/../mac/compile.sh', W + '/build']); J = '/usr/share/java/'
run(['javac', '-encoding', 'UTF-8', '--release', '21', '--enable-preview', '-Xlint:none', '-nowarn', '-cp', W + '/build/cls:' + J + 'jmdns.jar', '-d', W + '/build/cls', here + '/rt/mac/Bonjour.java']); run(['jar', 'cf', app + '/bgtracker.jar', '-C', W + '/build/cls', '.'])
for n in ('jmdns', 'slf4j-api', 'slf4j-nop'): shutil.copyfile(J + n + '.jar', app + '/' + n + '.jar')
shutil.copytree(W + '/build/assets', app + '/assets'); shutil.copy(W + '/node.exe', app); shutil.copytree(W + '/jre', root + '/runtime'); shutil.copytree(here + '/../mac/licences', root + '/licences'); shutil.copy(here + '/licences/JmDNS-Apache2.txt', root + '/licences')
# --- icone et lanceur
def icon(n):
    S = 2048; im = Image.new('RGBA', (S, S)); d = ImageDraw.Draw(im); k = S / 1024; d.rounded_rectangle([40 * k, 40 * k, 984 * k, 984 * k], 200 * k, fill=(0x1D, 0x22, 0x2A, 255)); u = lambda x, y: (S / 2 + (x - 54.5) * 11.6 * k, S / 2 + (y - 57) * 11.6 * k)
    for x, y, w, h, c in ((32, 58, 11, 18, 0xF2BC4B), (49, 46, 11, 30, 0xF2BC4B), (66, 32, 11, 44, 0xF2BC4B), (30, 79, 49, 3, 0xF1F3F7)): d.rectangle([*u(x, y), *u(x + w, y + h)], fill=(c >> 16, c >> 8 & 255, c & 255, 255))
    return im.resize((n, n), Image.LANCZOS)
z = (256, 128, 64, 48, 32, 24, 16); icon(256).save(app + '/icone.ico', sizes=[(n, n) for n in z], append_images=[icon(n) for n in z[1:]])
v = VERSION.replace('.', ',') + ',0,0'
open(W + '/app.manifest', 'w').write('''<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<assembly xmlns="urn:schemas-microsoft-com:asm.v1" manifestVersion="1.0"><trustInfo xmlns="urn:schemas-microsoft-com:asm.v3"><security><requestedPrivileges><requestedExecutionLevel level="asInvoker" uiAccess="false"/></requestedPrivileges></security></trustInfo>
<application xmlns="urn:schemas-microsoft-com:asm.v3"><windowsSettings><dpiAware xmlns="http://schemas.microsoft.com/SMI/2005/WindowsSettings">true/PM</dpiAware><dpiAwareness xmlns="http://schemas.microsoft.com/SMI/2016/WindowsSettings">PerMonitorV2</dpiAwareness></windowsSettings></application>
<compatibility xmlns="urn:schemas-microsoft-com:compatibility.v1"><application><supportedOS Id="{8e0f7a12-bfb3-4fe8-b9a5-48fd50a15a9a}"/></application></compatibility></assembly>''')
open(W + '/app.rc', 'w').write(f'''1 ICON "root/app/icone.ico"
1 24 "app.manifest"
1 VERSIONINFO FILEVERSION {v} PRODUCTVERSION {v} BEGIN BLOCK "StringFileInfo" BEGIN BLOCK "040c04b0" BEGIN VALUE "FileDescription", "BG Tracker" VALUE "ProductName", "BG Tracker" VALUE "FileVersion", "{VERSION}" VALUE "ProductVersion", "{VERSION}" VALUE "LegalCopyright", "GPL-3.0" END END BLOCK "VarFileInfo" BEGIN VALUE "Translation", 0x40c, 1200 END END
''')
zig = [sys.executable, '-m', 'ziglang']; run(zig + ['rc', '/fo', 'app.res', 'app.rc'], cwd=W)
run(zig + ['cc', '-target', 'x86_64-windows-gnu', '-municode', '-O2', '-s', '-Wl,--subsystem,windows', '-o', root + '/BGTracker.exe', here + '/app/launcher.c', W + '/app.res', '-lshell32', '-luser32'])
for f in os.listdir(root): 
    if f.endswith('.pdb'): os.remove(root + '/' + f)
# --- installateur
run(['makensis', '-V2', '-INPUTCHARSET', 'UTF8', '-DVERSION=' + VERSION, '-DROOT=' + root, '-DOUT=' + OUT, here + '/app/setup.nsi']); print(OUT, os.path.getsize(OUT) >> 20, 'Mo')
