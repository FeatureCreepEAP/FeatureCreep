# Universal Minecraft distribution

## Plexus 2.6.1 — Minecraft 26.3 dedicated server

Use JDK 25. In an empty server directory, run `java -jar /path/to/PlexusModLoader-2.6.1.jar install-server --minecraft 26.3 --dir . --max-memory 2G`. Put the 26.3 universal `*.fc12.noarch.fpm.jar` and ordinary XML-only FeatureCreep modules in `mods/`. Add `-Dplexus.fabricApi=off` before `-jar` in the generated `run.sh` and start with `sh run.sh`. This prevents Plexus from automatically provisioning Fabric API because of the universal archive's Fabric descriptor. For a native-only installation expect `1 Plexus, 0 Fabric, 0 Quilt, 0 Forge, 0 NeoForge` with no other native mods.

The wrapper's `plexus.mod.json` selects the native `DedicatedServerModInitializer`. The backend loads the shared runtime in a child classloader closed on Plexus shutdown. No compatibility-layer entrypoint is required. During synchronous XML module startup on the initializer thread, `asbestosstar.fc.bridge.plexus.FeatureCreepPlexus.currentContext()` exposes the native `ModContext`. Outside that window it throws. Use `currentContext().content()` for native declarations; Plexus registers them later, so `isRegistered()` can still be false in main. All modules share the `featurecreep` namespace. Prefix paths with the module ID and registry type: Plexus 2.6.1 rejected a separate item using a block's path even with `noItem()`. See `plexus/GraphProbe.java` for examples.

Modules declaring mixins, transformers or instrumentation requirements can stop bootstrap. The public native lifecycle API does not expose a general class transformer. Plexus declarative transformations are not interchangeable with arbitrary FC transformers or Mixin configs. The standard mixin-dependent tutorial is not supported.

From the repository root:

```sh
./fpmbuild -ba SPECS/featurecreep-26.3MC.spec
```

The compile-only [Plexus SDK](https://www.plexusmc.net/maven/) dependency is `dev.plexusmodloader:plexus-lifecycle-api:2.6.1`.

Use **one JAR per Minecraft version**. From the repository root with JDK 25, choose one vanilla installation command:

```sh
bundle="$PWD/FPMS/featurecreep-12.4-26.4.1MC.fc12.noarch.fpm.jar"
java -jar "$bundle"                           # graphical installer
java -jar "$bundle" --install-client /path/to/.minecraft
java -jar "$bundle" --install-server /path/to/server
```

The launcher runs `META-INF/featurecreep/vanilla.bin` as a temporary executable JAR. Both installers copy that self-contained runtime, including MixinExtras, rather than the outer services or the host runtime. The vanilla payload is not indexed in `game.list`.

For **Forge or NeoForge**, put the same release JAR in `mods/` alongside any external FC mods. Do not also install the generic platform, a standalone bridge, or another copy of a bundled mod. The outer JAR exposes both hosts’ early services and the vanilla launcher. The host extracts every payload named in `META-INF/featurecreep/game.list` to a temporary directory for GAME discovery. This is not a virtual filesystem. The legacy single `game.jar` format remains readable.

## Standalone NilLoader 1.4.1

Put the universal release and external FC mods in `mods/`. Launch Java 25 with `-javaagent:/absolute/path/to/nilloader.jar` before `-cp`, with Minecraft and its dependencies on the system classpath. For dedicated servers use `net.minecraft.server.Main nogui`, not `-jar server.jar`: the Mojang bundler uses a private loader. NilLoader is a separate startup dependency; no dynamic attach or second FC agent is needed for ordinary load-time transformers.

`featurecreep.nilmod.css` invokes `asbestosstar.fc.bridge.NilEntrypoint` during premain. The bridge reads the private `NilAgent.instrumentation` field (version-sensitive), uses `vanilla.bin` instead of the first hosted GAME payload for MixinExtras, and adds the remaining indexed jars. It registers standalone SpongeMixin through NilLoader and FC byte transformers through existing instrumentation. Universal builds need cached ASM 9.8 (asm, tree, analysis, commons, util) and Fabric SpongeMixin 0.17.4+mixin.0.8.7. No separate Mixin or Extras installation is required.

## Paper startup modes

For early Minecraft mixins and registry mods see the [optional Paper launcher and limitations](paper/LAUNCHER.md). Do not combine the two modes.

## Stock Paper plugin (experimental, Minecraft 26.4.1 only)

Place the universal FeatureCreep JAR in `plugins/` and compatible FeatureCreep modules in `mods/`. Start Paper normally with `java -jar paper.jar nogui` on JDK 25. No agent, alternative launcher or NilLoader is needed. NilLoader is supported only as a standalone platform.

Paper loads the nested runtime as plugin libraries, not into the server classloader. The plugin bootstrap runs before registry initialization. Use registry-independent modules with a manifest `Main-Class` and a static `main(String[])`. This is not full Minecraft platform initialization. The bridge rejects declared mixins, transformers and agent requirements at bootstrap rather than running modules without their required transformations. One such module can block the entire FC bootstrap. The stock tutorial requires mixins and is not supported here.

Paper's native bootstrap cannot retroactively transform Minecraft Main or Bootstrap. It provides no general game-class transformer in this integration. [Ignite](https://github.com/vectrix-space/ignite) uses a replacement launch JAR, so it does not meet the drop-in requirement.

Maven supplies the compile-only Paper and Kyori APIs for 26.4.1.

## Fabric Loader (Knot)

Place the universal JAR and external FC mods in `mods/` and use the normal Fabric launcher.

An early language adapter adds indexed payloads and external FC-only mods to Knot before platform mixin discovery. The bridge's preLaunch entrypoint registers additional FC mixin configurations with Fabric's existing Mixin runtime. For load-time byte transformers it wraps Knot's private `delegate.mixinTransformer` with a proxy that calls the original first. If installation fails, bootstrap retains its agent fallback. This depends on adapter ordering and private fields; it cannot transform already loaded classes or supply Instrumentation.


## Portability and service names

The outer launcher and service providers use `asbestosstar.fc.bridge`. Rebuild the outer JAR and its service descriptors together. On Forge and NeoForge the bridge stays outside GAME. Fabric loads it through Knot alongside the game.


Builds, offline installers and 26.4.1 host smoke tests were exercised on macOS arm64. Other operating systems still need native testing with a compatible JDK and host installation.

## Build from the FeatureCreep repository root
 The [bridge POM](pom.xml) resolves separate Forge, NeoForge and boot classpaths through Maven. Only 26.3 resolves Plexus and only 26.4.1 resolves the modern profile. The build verifies the embedded Fabric Mixin SHA-256. Example on macOS:
Use JDK 25, Maven, locally installed FC API and loader 12.4, and the updated sibling fpmbuild-java. Both installed servers supply bridge compile dependencies. The Forge build expects `net.fabricmc:sponge-mixin:0.17.4+mixin.0.8.7` in the Maven cache (`MAVEN_REPO` or `~/.m2/repository`) and verifies its SHA-256. Example on macOS:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 25)
export PATH="$JAVA_HOME/bin:$PATH"
(cd ../fpmbuild-java && mvn -Dgpg.skip=true install)
(cd SOURCES/featurecreep-bootstrap && mvn -P'!central-release' install)
sh fpmbuild -ba SPECS/featurecreep-26.4.1MC.spec
```

The 26.1.2, 26.2, 26.3 and 26.4 specs each produce one universal release. Build sequentially because bridge targets are shared. If Minecraft's client classifier is missing, first run `mvn -f SOURCES/26.4MC/pom.xml generate-sources` for the corresponding module. Only 26.4.1 has been live-tested; the older packages use the same modern bridge dependencies.

### Adding GAME payloads in a spec

The `forge` classifier below is an internal build input shared by both hosts. Neither host needs the vanilla copy of MixinExtras. Example `%build` with one extra library:

```text
build_universal SOURCES/fc-super-bridge SOURCES/26.4MC
buildfpm SOURCES/26.4MC --outer SOURCES/fc-super-bridge/target/universal.jar --nested SOURCES/26.4MC/target/*-forge.jar
```

Repeat `--nested` for each GAME JAR. Paths are absolute or relative to the build working directory; final-component globs must match exactly one file. Use distinct ASCII basenames, including case-insensitive comparisons. fpmbuild preserves outer services and manifest, copies payloads unchanged under `META-INF/featurecreep/`, and writes their names in order to `game.list`. This packaging mode does not compile or inject code. Source packages contain the project tree, not external bridge inputs. Arbitrary JARs within payloads are not recursively discovered.

## Mod declarations

Example properties inside `modules/module.xml` (omit the transformer for mixins only):

```xml
<properties>
  <property name="FeatureCreep-Mod-Id" value="examplemod"/>
  <property name="MixinConfigs" value="mixins.examplemod.json"/>
  <property name="FeatureCreep-Transformer-Classes" value="examplemod.Probe"/>
</properties>
```

Include the JSON and mixin classes in the mod JAR. Discovery reads indexed payloads and ordinary mod JARs, including manifest declarations and properties in `modules/module.xml` or `module.xml`. Identify the mod with `FeatureCreep-Mod-Id`. Manifest aliases include `MixinConfigs`, `SpongeMixinConfig`, `FeatureCreep-Mixin-Configs`, `FeatureCreep-Transformer-Classes` and `Transformer-Class`. Discovery filters by target and side but does not validate version ranges.

## Host integration and byte transformers

### Native mod containers

With the universal bundle, eligible external and indexed XML-only FC mods appear in Forge and NeoForge `ModList` without rewriting their JARs. Native TOML takes precedence. FeatureCreep still runs the FC entrypoint; container discovery does not automatically subscribe the mod to native lifecycle events.

Use the exact `FeatureCreep-Mod-Id` for native lookups, e.g. `examplemod`. Forge, NeoForge and Sponge reject IDs outside `[a-z][a-z0-9_]{1,63}` instead of renaming them. Install either the native or FC edition, not both: they share an ID. Display name uses `FeatureCreep-Name` or the original ID; version uses `FeatureCreep-Version`, then manifest `Implementation-Version`, then `1.0`.

Other verified 26.4.1 hosts also preserve the original ID without modifying the FC archive or adding native entrypoints. Native descriptors take precedence. Runtime visibility does **not** guarantee native dependency resolution.

- Fabric Loader 0.20.1: `FabricLoader.getModContainer` and `getAllMods` expose a container from `preLaunch`, **after** Fabric resolves dependencies. Registration uses private candidate and loader APIs.
- SpongeVanilla 22.0.0-RC3044: `Sponge.pluginManager().plugin` and `plugins` expose a plugin container. Early discovery supplies a temporary metadata-only companion JAR, so the plugin source points to the companion, not the FC archive.
- NilLoader 1.4.1: `NilModList.getById`, `isLoaded` and `getAll` expose `NilMetadata`, not a full lifecycle container. The bridge updates the frozen metadata snapshot during premain through private `NilAgent` and `FuseMap` fields. Earlier listeners may not see it. Retest both Fabric and NilLoader when upgrading loader versions.


For Fabric, Sponge or NilLoader set `-Dfcprobe.host=fabric`, `-Dfcprobe.host=sponge` or `-Dfcprobe.host=nil` respectively. For NilLoader only, append `nil` as the third script argument when building the probe to target `net.minecraft.server.Main.main` instead of `MinecraftServer.runServer`. The probe also rejects the obsolete `fc_examplemod` alias.

Paper 26.4.1 build 76 has no supported metadata-only plugin registration API: its bootstrap creates a `JavaPlugin` per provider, and static provided-plugin aliases are not independent containers. No per-module Paper plugins are created. Vanilla has no native mod list.

### Discovery and transformation

* **NeoForge 26.4.1.3-beta / FML 13:** the reader supplements native TOML mixin declarations, associates synthetic FC mod files with `ModJarMetadata`, and registers plain indexed libraries as GAMELIBRARY. NeoForge owns mixin registration and runs the byte chain via a class processor.
* **Forge 68.0.1 / ModLauncher 10.2.6:** the universal locator submits native nested mods and creates `lowcodefml` mod files for eligible FC mods. The transformation service avoids submitting these twice, offers plain nested libraries as GAME resources and generates a `MixinConfigs` manifest companion for missing declarations. During scanning it reflectively registers `featurecreep_bytes` in ModLauncher's private launch-plugin map and verifies lookup. This is version-sensitive: if registration fails, agent fallback remains available. The plugin handles nonempty `classloading` events in AFTER, with no guaranteed order relative to Mixin. A duplicate bridge module warning may appear during discovery.

Both hosts support load-time `java.lang.instrument.ClassFileTransformer` implementations with public no-argument constructors and GAME-visible dependencies. The bridge passes serialized ASM bytes to the six-argument transform method with null module, class-being-redefined and protection domain. Class renames, retransformation, redefinition, Instrumentation access and JBoss transformers are not supported by this path. Explicit agent requirements are retained. Bootstrap only skips the agent request when all relevant transformers are covered and no explicit agent capabilities are required.

## SpongeVanilla 26.4.1 (API 22, RC3044)

Put the universal 26.4.1 JAR and external FeatureCreep mods in `mods/`. Launch with JDK 25 using `java -jar sponge.jar nogui`. No separate bridge, NilLoader, custom launcher or startup agent is needed for ordinary load-time transformations. Do not install a second copy of a nested mod.

`SpongeBridge` implements Sponge's `PluginResourceLocator`. It exposes indexed GAME payloads and external FC mods, supplying missing MixinConfigs through a companion manifest. FC mods do not need `sponge_plugins.json`. The shared Forge dispatcher uses private ModLauncher 10.2.6 internals and may break on other versions. It does not supply Instrumentation, retransformation or redefinition.

Only the 26.4.1 build packages this bridge. Maven supplies Sponge plugin-spi and ModLauncher.

```sh
sh fpmbuild -ba SPECS/featurecreep-26.4.1MC.spec
```


## RiftLoader compatibility probe (not a supported host)

[CliffhangerMC/RiftLoader](https://github.com/CliffhangerMC/RiftLoader) targets 1.18.2. Its installer profile is client-only. Maven resolved the loader binary from the project's [repository](https://github.com/CliffhangerMC/mvn-repo) with an exact version:

```sh
mvn dependency:get -Dartifact=org.dimdev:RiftLoader:2.0.0-20220326-1727 \
  -DremoteRepositories=cliffhanger::default::https://raw.githubusercontent.com/CliffhangerMC/mvn-repo/main/ \
  -Dtransitive=false
```

This does not resolve the runtime. The declared `cn.enaium:launchwrapper:1.3.0` was unavailable from Central and its upstream repository was unreachable during testing. The isolated 26.4.1 dedicated server probe used Enaium LaunchWrapper built from `0649080` and JDK 25 with attachment disabled.

- Rift's Mixin 0.8.5 / ASM 9.2 stack rejected class file version 69. With Fabric Mixin 0.17.4+mixin.0.8.7 and ASM 9.8, the stock server tweaker called `MinecraftServer.main(String[])`, which no longer exists.
- A test tweaker targeting `net.minecraft.server.Main` without the client version argument reached the EULA prompt **with zero mods**. Gson could not read `riftmod.json` without opening `java.io`.
- With both `java.io` and `java.net` opened, Rift discovered a minimal `InitializationListener` mod but failed before calling it. `RiftLoader.initMods` calls `ReflectionUtils.addURLToClasspath`, which requires the system loader to be a `URLClassLoader`. JDK 25's default `AppClassLoader` is not one. Check listener output, not just process status or the discovery count.

Revisit after a loader port or compatible launcher can initialize a real probe mod on JDK 25. No Rift dependency or metadata is included in the universal release.
