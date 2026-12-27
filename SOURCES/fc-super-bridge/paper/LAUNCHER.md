# FeatureCreep on Paper 26.4.1

Choose one startup mode per server. Back up the world before changing modes.

## Stock Paper plugin

Place the universal FeatureCreep JAR in `plugins/`, put FeatureCreep modules in `mods/`, and run `java -jar paper.jar nogui`. This path supports registry-independent modules. Paper loads server classes before plugin bootstrap and does not provide the plugin with a Minecraft transformation pipeline. Modules requiring mixins or byte transformers can stop FeatureCreep bootstrap. Do not use this mode for the registry tutorial.

## Standalone launcher (experimental)

Use JDK 25 and Paperclip 26.4.1 build 76. Keep the universal JAR outside both `plugins/` and `mods/` to avoid starting FeatureCreep twice. Keep ordinary Paper plugins in `plugins/` and FeatureCreep mods in `mods/`. NilLoader is not involved.

This mode requires the full universal JAR built locally with `./fpmbuild -ba SPECS/featurecreep-26.4.1MC.spec`. The split GitHub Release downloads do not provide the `--paper` entry point. The release's `*-modloaders.noarch.fpm.jar` supports the stock Paper plugin mode above.

From the server directory, with the rebuilt universal JAR and Paperclip beside each other:

```sh
mkdir -p mods plugins
java -jar featurecreep-12.4-26.4.1MC.fc12.noarch.fpm.jar --paper paper.jar nogui
```

Paperclip runs in patch-only mode first and may download files. The launcher checks the declared server and library SHA-256 hashes, extracts the bundled standalone runtime into temporary storage, then starts CraftBukkit in a second JVM with FeatureCreep's own startup agent. There is no dynamic attach requirement. Use the normal Paper console (`stop` for clean shutdown). The working directory is the server root. The launcher does not accept the EULA for you.

Arguments after `paper.jar` go to CraftBukkit. Use `JAVA_TOOL_OPTIONS` for JVM settings such as `-Xmx2G` (applies to all JVMs); flags on the parent alone are not forwarded. Use default `mods/` and `plugins/` paths. The launcher does not install the Paper plugin or discover additional nested GAME mods; install FC mods externally.

## Compatibility limits

Paper changes `net.minecraft.server.Main.main(String[])` to `main(OptionSet)`. A mod targeting the vanilla descriptor needs a Paper-compatible injection even with an early launcher. Starting the server does not establish client compatibility, safe registry persistence across restarts, or compatibility with third-party plugins. Test changes on a copy of the world first.

## Verification and troubleshooting

On macOS ARM64 with JDK 25 and Paper 26.4.1 build 76, an isolated server with dynamic attachment disabled ran a Paper-adapted tutorial. Its `main(Ljoptsimple/OptionSet;)V` mixin callback and registry entrypoint each ran once. The server accepted a localhost TCP connection, saved with `save-all flush`, and exited normally after `stop`. This was not a player login test. The unmodified vanilla tutorial was not used.

Other builds and operating systems, third-party plugin coexistence, world reopening, arbitrary byte transformers and MixinExtras injections remain unverified. Long classpaths may exceed Windows command-line limits. JBoss Modules can queue `System.Logger` output, so the callback test used a direct console marker.

Check the server log for readiness and errors rather than relying only on exit status: CraftBukkit can return zero after a startup failure. The patched server must precede its libraries on the classpath because Paper overrides classes including Mojang's `LogUtils`. The launcher handles this ordering automatically.
