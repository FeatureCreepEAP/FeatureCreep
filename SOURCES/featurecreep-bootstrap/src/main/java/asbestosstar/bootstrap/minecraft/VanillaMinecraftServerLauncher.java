package asbestosstar.bootstrap.minecraft;

/** Main class for FeatureCreep-managed vanilla dedicated servers. */
public final class VanillaMinecraftServerLauncher {
    private VanillaMinecraftServerLauncher() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("featurecreep.minecraft.host", "vanilla");
        MinecraftCommonStartup.bootstrap();
        // FeatureCreepMC starts runnable mods from the registry creation hook.
        VanillaMinecraftLauncher.invokeMain("net.minecraft.server.Main", args);
    }
}
