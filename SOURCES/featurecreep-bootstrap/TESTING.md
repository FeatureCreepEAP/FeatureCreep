# FeatureCreep v12.4 tests

## Solaris SPARC64 client installer

On SunOS/Solaris (sparcv9, sparc64, sun4v), the installer reads Mojang's HTTPS version manifest and version JSON to construct a standalone profile without stock LWJGL3. If metadata cannot be fetched, it warns by dialog (stderr when headless) and writes the normal inherited profile without SPARC support. Missing ports are installation errors, not offline fallback. The staging set covers 26.1.2 and 26.2; 26.3 and 26.4.x share an incomplete 3.4.3 set.

From this directory with JDK 25 and the prepared staging inputs, regenerate and test locally:

```sh
python3 "$HOME/Downloads/xz/stage_ports.py"
mvn -P'!central-release' -Dfc.solaris.mirror="$HOME/Downloads/xz/lwjgl" -Dfc.solaris.output="$(mktemp -d)" install
```

Upload the contents of `~/Downloads/xz/lwjgl/` (follow the symlink) to `http://asbestosstar.egoism.jp/sparcsolarisports/lwjgl/`. The README and index.json document availability; neither drives installation. Preserve `jp/egoism/asbestosstar/lwjgl/solaris/sparc64/<module>/<version>/<module>-<version>[-natives-solaris-sparc64].jar`. New ports following this convention need no installer rebuild.

Solaris SPARC LWJGL3 is a work in progress. Hashes are omitted for these ports only and will be included once they are complete. HTTP and archive layout checks do not authenticate executable code. Official Minecraft checksums are retained. The staged test checks installation, not remote delivery or native execution; launch each profile on SPARC hardware before declaring runtime support.

## General tests

Each project now uses JUnit 5 and Maven Surefire.

Run locally in dependency order:

```bash
cd featurecreep-loader
mvn clean install

cd ../featurecreep-api
mvn clean install

cd ../featurecreep-bootstrap
mvn clean test
```

The loader suite includes an integration test that creates temporary FeatureCreep mod JARs at runtime and verifies:

- public FeatureCreep mods can resolve one another automatically;
- FeatureCreep mods can resolve host/game classes;
- nested dependencies are private by default;
- two mods can load different classes with the same dependency package/class name without sharing class identity;
- `module.xml` metadata, Mixin configuration properties, resource roots, services and dependency flags are parsed correctly.

Normal `package`, `test`, and `install` do not perform GPG signing. Central signing remains under `-Pcentral-release`.

The bootstrap also verifies that the FeatureCreep API direct attach class is linked. Full unrestricted attach integration coverage lives in `featurecreep-api`, where a plain child JVM is attached without `jdk.attach` enabling flags.

## Minecraft host/installer tests added for v12

- `MinecraftHostPolicyTest` checks that Fabric/Forge/NeoForge/Sponge are host-owned Mixin environments and Rift/Nil expose transformer pipelines without claiming host-owned Mixin.
- `InstallerMetadataTest` checks that `featurecreepimpl.mixins.json` is published directly to Fabric/Forge/NeoForge, Fabric exposes the `preLaunch` bootstrap entrypoint, and Sponge metadata exists.
- `FeatureCreepMainTest` checks explicit FeatureCreep runtime suppression of the standalone GUI.

The local validation environment has JDK 21 and no Maven, so Java-25 Maven execution must still be run on a JDK 25 machine. Installer-only and host-detection source was compiled locally with `javac -Xlint:all` where dependencies permitted.
