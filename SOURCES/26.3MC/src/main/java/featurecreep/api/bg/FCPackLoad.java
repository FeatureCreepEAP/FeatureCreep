package featurecreep.api.bg;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import featurecreep.api.bg.resource_packs.VainillaResourcePack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

public class FCPackLoad implements RepositorySource {

	public static RepositorySource INSTANCE = new FCPackLoad();

	public static final RepositorySource CLIENT = new FCPackLoad(PackType.CLIENT_RESOURCES);

	private final PackType type;

	public FCPackLoad() {
		this(PackType.SERVER_DATA);
	}

	private FCPackLoad(PackType type) {
		this.type = type;
	}

	@Override
	public void loadPacks(Consumer<Pack> consumer) {
		boolean client = type == PackType.CLIENT_RESOURCES;
		var selection = new PackSelectionConfig(true, Pack.Position.BOTTOM, true);
		for (VainillaResourcePack pack : PackLoader.packs.values()) {
			if (pack.getEntries(client ? "assets/" : "data/").isEmpty() || isNative(pack)) {
				continue;
			}
			String id = pack.getPackName();
			var title = Component.literal(id);
			var location = new PackLocationInfo(id, title, PackSource.BUILT_IN, Optional.empty());
			if (client) {
				// Built-in module assets do not require a data pack or pack.mcmeta.
				var metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
				consumer.accept(new Pack(location, pack.getLoader(), metadata, selection));
			} else {
				Pack data = Pack.readMetaAndCreate(location, pack.getLoader(), PackType.SERVER_DATA, selection);
				if (data != null) {
					consumer.accept(data);
				}
			}
		}
	}

	/**
	 * Checks if a resourcepack file is native to the super loader
	 * 
	 * @param pack
	 * @return
	 */
	public boolean isNative(VainillaResourcePack pack) {
		// TODO Auto-generated method stub

		if (pack.hasResource("fabric.mod.json") || pack.hasResource("META-INF/neoforge.mods.toml")
				|| pack.hasResource("META-INF/mods.toml") || pack.hasResource("flintmodule.json")
				|| pack.hasResource("modid.nilmod.css")) {
			return true;
		}

		return false;
	}

	/**
	 * Legacy compatibility helper. New code should use PackRepositoryExtension,
	 * which keeps FeatureCreep sources separate from Minecraft's own source set.
	 *
	 * This method deliberately does not use reflection to mutate Guava immutable
	 * collections. If a caller supplies an immutable set, the PackRepository mixin
	 * discovery hook still supplies FeatureCreep's packs at runtime.
	 */
	@Deprecated
	public static void updateProviders(Set<RepositorySource> providers) {
		if (providers == null || providers.contains(INSTANCE)) {
			return;
		}
		try {
			providers.add(INSTANCE);
		} catch (UnsupportedOperationException ignored) {
			System.out.println("FeatureCreep: PackRepository source set is immutable; using the non-mutating discovery hook instead.");
		}
	}

}