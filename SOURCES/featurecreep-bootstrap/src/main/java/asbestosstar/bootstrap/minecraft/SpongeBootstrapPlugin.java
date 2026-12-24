package asbestosstar.bootstrap.minecraft;

import org.spongepowered.plugin.builtin.jvm.Plugin;

/** Sponge entrypoint. Sponge supplies its own Mixin runtime. */
@Plugin("featurecreep")
public final class SpongeBootstrapPlugin {
    public SpongeBootstrapPlugin() {
        // The bridge registry mixin starts mods once Minecraft has created registry contents.
        if (MinecraftHostKind.SPONGE.usesHostGameLoader()) MinecraftCommonStartup.bootstrap();
        else MinecraftCommonStartup.start();
    }
}
