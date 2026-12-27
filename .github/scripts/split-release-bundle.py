#!/usr/bin/env python3
"""Split a spec-built universal Minecraft JAR into two release downloads."""

import io
import re
import sys
from zipfile import ZipFile


MANIFEST = 'META-INF/MANIFEST.MF'
DATA = 'META-INF/featurecreep/'
VANILLA = DATA + 'vanilla.bin'
INSTALLER = 'asbestosstar/bootstrap/installer/'


def without_main(manifest, expected):
    pattern = rb'(?im)^Main-Class: ' + re.escape(expected.encode()) + rb'\r?\n(?: [^\r\n]*\r?\n)*'
    result, count = re.subn(pattern, b'', manifest, count=1)
    if count != 1:
        raise ValueError(f'Expected Main-Class: {expected}')
    return result


def runtime_payload(data):
    output = io.BytesIO()
    with ZipFile(io.BytesIO(data)) as src, ZipFile(output, 'w') as dst:
        for entry in src.infolist():
            if entry.filename.startswith(INSTALLER):
                continue
            content = src.read(entry)
            if entry.filename == MANIFEST:
                content = without_main(content, 'asbestosstar.bootstrap.FeatureCreepMain')
            dst.writestr(entry, content)
    return output.getvalue()


def split(source, installer, modloaders):
    with ZipFile(source) as src:
        vanilla = src.read(VANILLA)
        with ZipFile(io.BytesIO(vanilla)) as payload:
            if INSTALLER + 'FeatureCreepInstaller.class' not in payload.namelist():
                raise ValueError('The vanilla payload is missing the installer')
        # Keep the vanilla payload for NilLoader, and sanitize only game payloads
        # that actually contain the installer (additional game entries may not).
        game = {DATA + name for name in src.read(DATA + 'game.list').decode().splitlines() if name}
        with ZipFile(modloaders, 'w') as dst:
            for entry in src.infolist():
                name = entry.filename
                if name == 'asbestosstar/fc/bridge/VanillaLauncher.class' or name.startswith(
                    'asbestosstar/fc/bridge/VanillaLauncher$'
                ):
                    continue
                content = src.read(entry)
                if name == MANIFEST:
                    content = without_main(content, 'asbestosstar.fc.bridge.VanillaLauncher')
                elif name == VANILLA or name in game:
                    with ZipFile(io.BytesIO(content)) as payload:
                        bundled_installer = INSTALLER + 'FeatureCreepInstaller.class' in payload.namelist()
                    if bundled_installer:
                        content = runtime_payload(content)
                dst.writestr(entry, content)
        with open(installer, 'wb') as output:
            output.write(vanilla)


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit('Usage: split-release-bundle.py INPUT INSTALLER MODLOADERS')
    split(*sys.argv[1:])
