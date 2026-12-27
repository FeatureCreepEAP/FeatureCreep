#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."

validate=false
if [[ ${1:-} == --validate ]]; then
    validate=true
    shift
fi
if [[ $# != 1 || ! $1 =~ ^v[0-9]+(\.[0-9]+)*$ ]]; then
    echo 'Usage: build-release.sh [--validate] v<version>' >&2
    exit 2
fi
version=${1#v}
spec_list=$(python3 - "$version" <<'PY'
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

version = sys.argv[1]
for module in ('featurecreep-bootstrap', 'fc-super-bridge'):
    pom = pathlib.Path('SOURCES', module, 'pom.xml')
    actual = ET.parse(pom).findtext('{*}version')
    if actual != version:
        sys.exit(f'{pom}: expected version {version}, found {actual}')
specs = []
for spec in pathlib.Path('SPECS').glob('featurecreep-*MC.spec'):
    match = re.fullmatch(r'featurecreep-(\d+(?:\.\d+)+)MC\.spec', spec.name)
    if not match:
        continue
    target = tuple(map(int, match[1].split('.')))
    if target < (26, 1):
        continue
    text = spec.read_text()
    for key, expected in [('Name', 'featurecreep'), ('Version', version)]:
        field = re.search(rf'^{key}:\s*(\S+)', text, re.M)
        if not field or field[1] != expected:
            sys.exit(f'{spec}: expected {key}: {expected}')
    release = re.search(r'^Release:\s*(\S+)', text, re.M)
    if not release or not re.fullmatch(re.escape(match[1]) + r'MC\.fc\d+', release[1]):
        sys.exit(f'{spec}: unexpected Release field')
    specs.append((target, spec, release[1]))
if not specs:
    sys.exit('No supported Minecraft specs found')
for _, spec, release in sorted(specs):
    print(spec, release)
PY
)
if $validate; then
    exit 0
fi

stage=$(mktemp -d "$PWD/.release-assets.XXXXXXXX")
trap 'rm -rf "$stage"' EXIT
bootstrap=SOURCES/featurecreep-bootstrap
mvn -B -f "$bootstrap/pom.xml" clean install
for classifier in '' -sources -javadoc; do
    cp "$bootstrap/target/featurecreep-bootstrap-$version$classifier.jar" "$stage/"
done
cp "$bootstrap/pom.xml" "$stage/featurecreep-bootstrap-$version.pom"

while read -r spec release; do
    stem="featurecreep-$version-$release"
    bundle="FPMS/$stem.noarch.fpm.jar"
    rm -f "$bundle"
    ./fpmbuild -ba "$spec"
    modloaders="$stage/$stem-modloaders.noarch.fpm.jar"
    python3 .github/scripts/split-release-bundle.py "$bundle" \
        "$stage/$stem-vanilla-installer.jar" "$modloaders"
    python3 .github/scripts/build-launcher-instance.py "$modloaders" \
        "${release%%MC.*}" "$version" "$stage/$stem-multimc-prism.zip"
done <<< "$spec_list"

mkdir -p release-assets
rm -f release-assets/*.jar release-assets/*.pom release-assets/featurecreep-*-multimc-prism.zip
mv "$stage"/* release-assets/
