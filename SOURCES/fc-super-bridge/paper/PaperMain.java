package asbestosstar.fc.bridge.paper;

import asbestosstar.bootstrap.minecraft.MinecraftCommonStartup;

/** Loaded by the server JVM, without the universal JAR's plugin services. */
public final class PaperMain {
    public static void main(String[] args) throws Exception {
        MinecraftCommonStartup.bootstrap();
        // Defer runnable modules to the registry mixin, as on standalone vanilla.
        Class.forName("org.bukkit.craftbukkit.Main").getMethod("main", String[].class)
            .invoke(null, (Object) args);
    }
}
