package featurecreep.api.bg.mc;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.jboss.modules.Module;

import asbestosstar.bootstrap.BootstrapCommon;
import asbestosstar.bootstrap.minecraft.MinecraftCommonStartup;
import featurecreep.api.bg.PackLoader;
import featurecreep.api.bg.mc.config.FCMinecraftConfig;
import featurecreep.api.bg.mc.config.FCMinecraftEvents;
import featurecreep.api.clausewitz.mod.FileSystemClausewitzModLoader;
import featurecreep.api.clausewitz.mod.Mod;
import featurecreep.api.clausewitz.mod.ModuleClausewitzModLoader;
import featurecreep.api.clausewitz.mod.WithoutModFileFileSystemClausewitzModLoader;
import featurecreep.api.clausewitz.mod.WithoutModFileModuleClausewitzModLoader;
import featurecreep.content.FCItems;
import featurecreep.loader.filesystem.DirectoryReader;

public class FeatureCreepMC {

    // Module Loaders
    public static ModuleClausewitzModLoader clausewitz_module_modloader = new ModuleClausewitzModLoader();
    public static FileSystemClausewitzModLoader clausewitz_filesystem_modloader = new FileSystemClausewitzModLoader();
    public static WithoutModFileModuleClausewitzModLoader clausewitz_module_modloader_no_modfile = new WithoutModFileModuleClausewitzModLoader();
    public static WithoutModFileFileSystemClausewitzModLoader clausewitz_filesystem_modloader_no_modfile = new WithoutModFileFileSystemClausewitzModLoader();

    public static void init() {
        try {
            Class.forName("net.neoforged.fml.loading.FMLLoader", false, FeatureCreepMC.class.getClassLoader());
        } catch (ClassNotFoundException absent) {
            try {
                Class.forName("net.minecraftforge.fml.loading.FMLLoader", false, FeatureCreepMC.class.getClassLoader());
            } catch (ClassNotFoundException notForge) {
                registerContent();
                return;
            }
            ForgeWaterFluids.register(FeatureCreepMC::registerContent);
            return;
        }

        // NeoForge attaches BlockCallbacks after this bootstrap batch. Its bake
        // assigns IDs to all states but only initializes caches for observed additions.
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var existing = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<net.minecraft.world.level.block.Block, Boolean>());
        blocks.forEach(existing::add);
        registerContent();
        for (var block : blocks) {
            if (!existing.contains(block)) {
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    state.initCache();
                }
            }
        }
    }

    private static void registerContent() {
        System.out.println("FC Init");
        // Ensure loader/module discovery exists, but do not run modules until the
        // game-side registries and Clausewitz discovery below have been prepared.
        MinecraftCommonStartup.bootstrap();
        FCItems.onInitialise();
        FCMinecraftEvents.install();
        FCMinecraftConfig.install();

        // Search filesystem for Clausewitz mods
        try {
            clausewitz_filesystem_modloader.search(new DirectoryReader(new File(System.getProperty("user.dir"))));
        } catch (IOException e) {
            e.printStackTrace();
        }
        
        // Search JBoss Modules for Clausewitz mods
        for (Module mod : BootstrapCommon.loader.getModules()) {
            clausewitz_module_modloader.search(mod);
            clausewitz_module_modloader_no_modfile.search(mod);
        }

        // Run FeatureCreep modules exactly once after game-side discovery.
        MinecraftCommonStartup.start();

        PackLoader.loadPacks();
    }

    public static List<Mod> getClausewitzMods() {
        ArrayList<Mod> list = new ArrayList<Mod>();
        list.addAll(clausewitz_module_modloader.getMods());
        list.addAll(clausewitz_filesystem_modloader.getMods());
        list.addAll(clausewitz_module_modloader_no_modfile.getMods());
        list.addAll(clausewitz_filesystem_modloader_no_modfile.getMods());
        return list;
    }
}
