package asbestosstar.fc.bridge.plexus;

import asbestosstar.bootstrap.BootstrapCommon;
import asbestosstar.bootstrap.minecraft.MinecraftGameProvider;
import asbestosstar.fc.bridge.Declarations;
import featurecreep.loader.FCLoaderBasicR9;
import java.io.File;
import java.nio.file.Files;
import java.util.jar.JarFile;

/** Loaded alongside the shared runtime, not by the native mod loader. */
public final class PlexusBootstrap {
    public static void start(String version) throws Exception {
        var provider = new MinecraftGameProvider() {
            @Override public ClassLoader getGameClassLoader() { return PlexusBootstrap.class.getClassLoader(); }
            @Override public String getLoaderId() { return "plexus"; }
            @Override public String getLoaderVersion() { return version; }
            @Override public boolean isSuperLoaderModZip(File file) {
                try (var jar = new JarFile(file, false)) {
                    return jar.getEntry("plexus.mod.json") != null;
                } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            }
        };
        for (var dir : provider.getModulePKZipLocations()) {
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                for (var file : files.filter(Files::isRegularFile).filter(Declarations::isModArchive).toList()) {
                    if (provider.isSuperLoaderModZip(file.toFile())) continue;
                    var mod = Declarations.read(file, "server").orElse(null);
                    if (mod != null && (mod.requiresAgent() || !mod.mixins().isEmpty() || !mod.transformers().isEmpty()))
                        throw new IllegalStateException("Plexus lifecycle cannot transform Minecraft for " + file);
                }
            }
        }
        var loader = new FCLoaderBasicR9(provider, 8);
        BootstrapCommon.loader = loader;
        loader.loadMods();
        if (loader.isHotswapNeeded()) throw new IllegalStateException("Plexus lifecycle cannot supply instrumentation");
        loader.runMods();
    }
}
