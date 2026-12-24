package featurecreep.api.bg.mc.spongemixin;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

import com.google.common.collect.ImmutableMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import featurecreep.api.bg.FabricClientPacks;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import featurecreep.api.bg.FCPackLoad;
import featurecreep.api.bg.mc.accessors.PackRepositoryExtension;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;

/**
 * Adds FeatureCreep repository sources without modifying Minecraft's own
 * PackRepository.sources field.
 *
 * Minecraft 26.1+ stores that field as an immutable Guava set. Forge/Fabric and
 * other loaders/mods may also transform or replace it, so mutating or replacing
 * the field is intentionally avoided. Instead, extra sources are evaluated after
 * vanilla/loader discovery has completed and their packs are merged into the
 * discovered map.
 */
@Mixin(PackRepository.class)
public abstract class MixinPackRepository implements PackRepositoryExtension {

    @Shadow @Final private Set<RepositorySource> sources;

    /**
     * FeatureCreep-owned sources only. This is deliberately separate from
     * PackRepository.sources so loader/mod ownership of that field is untouched.
     * Lazily initialized to avoid relying on mixin constructor/field-initializer
     * behavior across loaders.
     */
    @Unique
    private Set<RepositorySource> featurecreep$additionalSources;

    @Unique
    private Set<RepositorySource> featurecreep$getAdditionalSources() {
        if (this.featurecreep$additionalSources == null) {
            this.featurecreep$additionalSources = new LinkedHashSet<>();
        }
        return this.featurecreep$additionalSources;
    }

    @Override
    public void addResourcePackFinder(RepositorySource source) {
        this.featurecreep$getAdditionalSources().add(Objects.requireNonNull(source, "source"));
    }

    /**
     * Minecraft's discoverAvailable() already asks every vanilla/loader source to
     * populate a local TreeMap and returns an immutable copy. Add FeatureCreep's
     * sources to a copy of that result instead of touching the source field.
     *
     * Injecting at RETURN also composes with loaders/mods that add their own
     * RepositorySource instances: whatever they discovered is already present in
     * cir.getReturnValue() before FeatureCreep adds its packs.
     */
    @Inject(method = "discoverAvailable", at = @At("RETURN"), cancellable = true, remap = false)
    private void featurecreep$includeAdditionalSources(CallbackInfoReturnable<Map<String, Pack>> cir) {
        Map<String, Pack> base = cir.getReturnValue();
        if (base == null) {
            return;
        }

        // Client and integrated-server repositories coexist in the same VM.
        // Match by name so dedicated servers never link client-only classes.
        boolean client = this.sources.stream().anyMatch(source -> source.getClass().getName()
                .equals("net.minecraft.client.resources.ClientPackSource"));
        RepositorySource fallback;
        if (client && (System.getProperty("featurecreep.fabric.assets.count") != null
                || System.getProperty("featurecreep.nil.assets.count") != null)) {
            fallback = FabricClientPacks.INSTANCE;
        } else {
            fallback = client ? FCPackLoad.CLIENT : FCPackLoad.INSTANCE;
        }
        var additional = new LinkedHashSet<>(this.featurecreep$getAdditionalSources());
        if (client) additional.remove(FCPackLoad.INSTANCE);
        additional.add(fallback);

        TreeMap<String, Pack> discovered = new TreeMap<>(base);
        for (RepositorySource source : additional) {
            source.loadPacks(pack -> {
                if (pack != null) {
                    // Never replace a pack already supplied by the host loader.
                    if (source == fallback) discovered.putIfAbsent(pack.getId(), pack);
                    else discovered.put(pack.getId(), pack);
                }
            });
        }

        if (!discovered.equals(base)) {
            cir.setReturnValue(ImmutableMap.copyOf(discovered));
        }
    }
}
