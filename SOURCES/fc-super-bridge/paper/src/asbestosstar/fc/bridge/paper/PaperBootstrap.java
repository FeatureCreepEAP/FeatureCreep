package asbestosstar.fc.bridge.paper;

import asbestosstar.bootstrap.BootstrapCommon;
import asbestosstar.bootstrap.minecraft.MinecraftGameProvider;
import asbestosstar.fc.bridge.Declarations;
import featurecreep.loader.FCLoaderBasicR9;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Paper owns Minecraft's loader. Only registry-independent modules can run this early. */
public final class PaperBootstrap implements PluginBootstrap {
    @Override public void bootstrap(BootstrapContext context) {
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        var plugin = getClass().getClassLoader();
        try {
            thread.setContextClassLoader(plugin);
            var provider = new MinecraftGameProvider() {
                @Override public ClassLoader getGameClassLoader() { return plugin; }
            };
            for (Path dir : provider.getModulePKZipLocations()) checkMods(dir);
            // Avoid MinecraftCommonStartup: stock Paper has no server transformation hook.
            var loader = new FCLoaderBasicR9(provider, 8);
            BootstrapCommon.loader = loader;
            loader.loadMods();
            if (loader.isHotswapNeeded()) throw new IllegalStateException("Stock Paper cannot provide instrumentation");
            loader.runMods();
            System.out.println("[FeatureCreep] Paper module bootstrap complete");
        } catch (Exception e) {
            throw new IllegalStateException("FeatureCreep Paper bootstrap failed", e);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static void checkMods(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (var paths = Files.list(dir)) {
            for (var file : paths.filter(Files::isRegularFile).filter(Declarations::isModArchive).toList()) {
                var mod = Declarations.read(file, "server").orElse(null);
                if (mod != null && (mod.requiresAgent() || !mod.mixins().isEmpty() || !mod.transformers().isEmpty()))
                    throw new IllegalStateException("Stock Paper cannot transform server classes for " + file);
            }
        }
    }
}
