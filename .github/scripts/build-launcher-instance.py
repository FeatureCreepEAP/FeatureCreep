#!/usr/bin/env python3
"""Build a MultiMC/Prism instance ZIP from a FeatureCreep Fabric bundle."""

import argparse
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


# Published in both launchers' component metadata.
FABRIC_LOADER = '0.20.1'


def build_instance(mod_jar, minecraft, featurecreep, output):
    with ZipFile(mod_jar) as bundle:
        if 'fabric.mod.json' not in bundle.namelist():
            raise ValueError(f'{mod_jar}: missing Fabric mod metadata')

    pack = {
        'formatVersion': 1,
        'components': [
            {'uid': 'net.minecraft', 'version': minecraft, 'important': True},
            {'uid': 'net.fabricmc.intermediary', 'version': minecraft, 'dependencyOnly': True},
            {'uid': 'net.fabricmc.fabric-loader', 'version': FABRIC_LOADER},
        ],
    }
    config = f'[General]\nInstanceType=OneSix\nname=FeatureCreep {featurecreep} (Minecraft {minecraft})\n'

    with ZipFile(output, 'w', ZIP_DEFLATED) as instance:
        instance.writestr('instance.cfg', config)
        instance.writestr('mmc-pack.json', json.dumps(pack, indent=2) + '\n')
        instance.write(mod_jar, f'.minecraft/mods/{mod_jar.name}', ZIP_STORED)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mod_jar', type=Path)
    parser.add_argument('minecraft')
    parser.add_argument('featurecreep')
    parser.add_argument('output', type=Path)
    build_instance(**vars(parser.parse_args()))
