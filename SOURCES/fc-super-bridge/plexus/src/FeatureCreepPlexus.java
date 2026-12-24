package asbestosstar.fc.bridge.plexus;

import asbestosstar.fc.bridge.Payload;
import dev.plexusmodloader.api.lifecycle.DedicatedServerModInitializer;
import dev.plexusmodloader.api.lifecycle.ModContext;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;

/** Native Plexus entrypoint. Keep the FC implementation out of Plexus's own loader. */
public final class FeatureCreepPlexus implements DedicatedServerModInitializer {
    private static final ThreadLocal<ModContext> INITIALIZING = new ThreadLocal<>();

    /** Shared native FeatureCreep context, only available during synchronous module startup. */
    public static ModContext currentContext() {
        ModContext context = INITIALIZING.get();
        if (context == null) throw new IllegalStateException("Outside Plexus module initialization");
        return context;
    }

    @Override public void onInitializeDedicatedServer(ModContext context) {
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try {
            if (Payload.GAME.isEmpty()) throw new IOException("Missing FeatureCreep payload");
            var helper = Files.createTempFile("fc-plexus-", ".jar");
            helper.toFile().deleteOnExit();
            try (var in = getClass().getResourceAsStream("/META-INF/featurecreep/plexus.bin")) {
                if (in == null) throw new IOException("Missing Plexus bootstrap");
                Files.copy(in, helper, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            URL[] urls = new URL[Payload.GAME.size() + 1];
            urls[0] = helper.toUri().toURL();
            for (int i = 1; i < urls.length; i++) urls[i] = Payload.GAME.get(i - 1).toUri().toURL();
            var runtime = new URLClassLoader("fc-plexus", urls, getClass().getClassLoader());
            context.onShutdown("featurecreep", () -> {
                try { runtime.close(); }
                catch (IOException e) { throw new java.io.UncheckedIOException(e); }
            });
            thread.setContextClassLoader(runtime);
            String version = context.mods().find("plexus").map(mod -> mod.version()).orElse("unknown");
            INITIALIZING.set(context);
            runtime.loadClass("asbestosstar.fc.bridge.plexus.PlexusBootstrap")
                    .getMethod("start", String.class).invoke(null, version);
            System.out.println("[FeatureCreep] Native Plexus server bootstrap complete: " + context.modId());
        } catch (ReflectiveOperationException | IOException e) {
            throw new IllegalStateException("FeatureCreep Plexus bootstrap failed", e);
        } finally {
            INITIALIZING.remove();
            thread.setContextClassLoader(previous);
        }
    }
}
