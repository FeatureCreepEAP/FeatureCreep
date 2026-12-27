#!/bin/sh
# GitHub Release assets are not Maven repositories. Seed Maven Local explicitly.
set -eu

version=${1:?Usage: install-release-dependencies.sh VERSION}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

install_asset() {
    project=$1 artifact=$2
    base="$artifact-$version"
    gh release download "v$version" -R "FeatureCreepEAP/$project" \
        -p "$base.jar" -p "$base.pom" -D "$work"
    mvn -B -ntp org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file \
        "-Dfile=$work/$base.jar" "-DpomFile=$work/$base.pom"
}

install_asset featurecreep-loader featurecreep-loader
install_asset featurecreep-api featurecreep-api
install_asset fcdependencies fcdependencies-core
install_asset fcdependencies fcdependencies-maven-plugin
# fpmbuild is executed directly and does not need its POM or transitive dependencies.
gh release download "v$version" -R FeatureCreepEAP/fpmbuild-java \
    -p "fpmbuild-java-$version.jar" -O "$RUNNER_TEMP/fpmbuild-java-$version.jar"
