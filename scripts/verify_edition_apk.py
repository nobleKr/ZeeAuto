#!/usr/bin/env python3
"""Check a built APK: right package, and nothing of the other edition inside."""
import argparse
import sys
import zipfile
from pathlib import Path

PACKAGE = {'standard': 'com.andrerinas.headunitrevived', 'zeekr': 'io.github.noblekr.zeeauto'}
SHARED_PERMISSION = 'com.andrerinas.openheadunit.permission.NAVIGATION_UPDATE'


def verify(path, edition):
    problems = []

    def expect(condition, detail):
        if not condition:
            problems.append(detail)

    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        manifest = apk.read('AndroidManifest.xml')
        dex = b''.join(apk.read(n) for n in names if n.endswith('.dex'))
    zeekr = edition == 'zeekr'
    other = PACKAGE['standard' if zeekr else 'zeekr']

    def declared(text):
        return any(text.encode(e) in manifest for e in ('utf-8', 'utf-16le'))

    expect(declared(PACKAGE[edition]), 'package name')
    expect(not declared(other), f'the manifest names {other}')
    expect(any(n.startswith('assets/byd-hud-icons/') for n in names) != zeekr, 'BYD HUD icons')
    for asset in ('assets/LICENSE', 'assets/CHANGELOG.md', 'assets/map_picker.html'):
        expect(asset in names, asset)
    if zeekr:
        expect(declared(PACKAGE['zeekr'] + '.permission.NAVIGATION_UPDATE'), 'own navigation permission')
        expect(not declared(SHARED_PERMISSION), "DiAuto's navigation permission")
        expect(b'StandaloneHudDemoActivity;' not in dex, 'BYD HUD demo')
    if problems:
        sys.exit(f'{path}: not a clean {edition} APK: ' + '; '.join(problems))
    print(f'{path}: {edition} edition OK')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path, nargs='+')
    parser.add_argument('--edition', required=True, choices=PACKAGE)
    args = parser.parse_args()
    for apk_path in args.apk:
        verify(apk_path, args.edition)
