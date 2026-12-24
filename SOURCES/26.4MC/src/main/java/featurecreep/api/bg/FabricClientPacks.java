package featurecreep.api.bg;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import featurecreep.api.bg.resource_packs.ModuleVainillaResourcePack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.*;
import net.minecraft.world.flag.FeatureFlagSet;

/** Built-in client assets, independent of server pack metadata and JBoss resource streams. */
public enum FabricClientPacks implements RepositorySource {
    INSTANCE;

    @Override
    public void loadPacks(Consumer<Pack> consumer) {
        String prefix = System.getProperty("featurecreep.nil.assets.count") != null
                ? "featurecreep.nil.assets." : "featurecreep.fabric.assets.";
        int count = Integer.getInteger(prefix + "count", 0);
        var ids = new java.util.HashSet<String>();
        for (int i = 0; i < count; i++) {
            Path path = Path.of(System.getProperty(prefix + i));
            String base = "featurecreep/" + path.getFileName();
            String id = base;
            for (int suffix = 2; !ids.add(id); suffix++) id = base + "-" + suffix;
            // FileResourcesSupplier opens a fresh archive on each reload.
            consumer.accept(builtin(id, new FilePackResources.FileResourcesSupplier(path)));
        }
        // Generated resources and Clausewitz packs have no Fabric container.
        for (var pack : PackLoader.packs.values()) {
            if (!(pack instanceof ModuleVainillaResourcePack) && !pack.getEntries("assets/").isEmpty())
                consumer.accept(builtin(pack.getPackName(), pack.getLoader()));
        }
    }

    private static Pack builtin(String id, Pack.ResourcesSupplier resources) {
        var title = Component.literal(id);
        var location = new PackLocationInfo(id, title, PackSource.BUILT_IN, Optional.empty());
        var metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
        return new Pack(location, resources, metadata, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
    }
}
