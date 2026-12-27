# FeatureCreep

NOTE: WE ARE CURRENTLY REWRITING FEATURECREEP FOR FEATURECREEP 6, OLD MODS WILL NO LONGER WORK, 1.20.5 WILL BE THE OLDEST VERSION SUPPORTED OF MINECRAFT. DUE TO THE SUNSET OF PAGURE [https://discussion.fedoraproject.org/t/decommissioning-of-pagure-io-anticipated-by-flock-2026/181997](https://discussion.fedoraproject.org/t/decommissioning-of-pagure-io-anticipated-by-flock-2026/181997) COMBINED WITH COMMUNITY STANDARDS, WE ARE MOVING TO GITHUB [https://github.com/FeatureCreepEAP/FeatureCreep/](https://github.com/FeatureCreepEAP/FeatureCreep/) FOR THE ORIGINAL PAGURE PLEASE SEE [https://pagure.io/FeatureCreep](https://pagure.io/FeatureCreep)
Git Group: https://pagure.io/projects/FeatureCreep/

For new versions you will see the source code in the SFPMS folder. However FeatureCreep is being modularised so much of the code is being dividied across multiple repos. The Binaries for FeatureCreep API for Minecraft can only be built under a UNIX based system and does not work on Windows unless you use WSL. You must also have the mappings setup correctly. This process will soon be simplified.
## Release channels and companion projects

`main` follows the current Extended Support Release (ESR), not a fixed major version. Every eighth major starting at 4 is an ESR (4, 12, 20, 28, 36, …). `nightly` hosts ongoing development. See the [branch policy](BRANCHES.md) for backport guidelines.

- [fcdependencies](https://github.com/FeatureCreepEAP/fcdependencies) — Maven and Gradle development tools.
- [fpmbuild](https://github.com/FeatureCreepEAP/fpmbuild-java) — builds packages from FPM specifications.
- [FeatureCreep API](https://github.com/FeatureCreepEAP/featurecreep-api) — APIs shared across supported programs.
- [FeatureCreep Loader](https://github.com/FeatureCreepEAP/featurecreep-loader) — discovers and loads modules.
- [C Tags](https://github.com/FeatureCreepEAP/ctags) — generates and compares shared Minecraft tags.
- [Tutorial Mod](https://github.com/FeatureCreepEAP/tutorial_mod) — example mod and getting-started guide.

## Universal Minecraft builds

On macOS, Linux or Solaris use JDK 25 and Maven. Install the updated fpmbuild-java (`mvn -Dgpg.skip=true install` in its checkout) and FeatureCreep API, loader and bootstrap 12.4 locally. The build resolves host libraries through [Maven profiles](SOURCES/fc-super-bridge/pom.xml). No server installation or SDK directories are required. See [host details](SOURCES/fc-super-bridge/README.md).

Run the desired command from this checkout, one at a time because the bridge staging directory is shared:

```sh
./fpmbuild -ba SPECS/featurecreep-26.1.2MC.spec
./fpmbuild -ba SPECS/featurecreep-26.2MC.spec
./fpmbuild -ba SPECS/featurecreep-26.3MC.spec
./fpmbuild -ba SPECS/featurecreep-26.4.1MC.spec
```

Install only the matching universal `FPMS/*.noarch.fpm.jar`, not its intermediate Maven classifiers.

## GitHub Releases

Push a numeric version tag such as `v12.4` matching the bootstrap, bridge, and supported Minecraft specs. Publish the matching `featurecreep-loader`, `featurecreep-api`, `fcdependencies`, and `fpmbuild-java` GitHub Releases first; the workflow uses their release assets to seed Maven Local and run FPMBuild.

The workflow builds the bootstrap with JDK 25 and runs each checked-in Minecraft spec for 26.1 or newer with `./fpmbuild -ba`. The release includes the bootstrap JAR, sources, Javadoc, and POM, plus three downloads per Minecraft version:

- `*-vanilla-installer.jar`: run with `java -jar` to open the vanilla installer. If it needs to download FeatureCreep components, it uses their matching GitHub Releases instead of Maven Central.
- `*-modloaders.noarch.fpm.jar`: the bridge bundle for supported modloaders, without the vanilla installer.
- `*-multimc-prism.zip`: import the ZIP as an instance in MultiMC or Prism Launcher. It includes the matching Minecraft version, Fabric Loader configuration, and FeatureCreep mod JAR. Use Java 25.

## Branch and release policy

`main` tracks the current Extended Support Release (ESR). Like Firefox, we maintain a stable release line alongside ongoing development. Every eighth major version starting with 4 is an ESR: 4, 12, 20, 28, 36, and so on.

ESR point releases, such as 12.4, backport bug fixes from `nightly`. They generally do not include new features. Test ESR fixes on `main`.

`nightly` is the development branch for new features and fixes. Major versions between ESRs, including 13, are nightly releases. Target new features at `nightly` and identify fixes suitable for backporting to `main`.

See [BRANCHES.md](BRANCHES.md).
