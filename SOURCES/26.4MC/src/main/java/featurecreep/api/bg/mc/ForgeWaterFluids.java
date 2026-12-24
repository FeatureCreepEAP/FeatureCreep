package featurecreep.api.bg.mc;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.WaterFluid;

public final class ForgeWaterFluids {
    private static volatile Set<Fluid> additions = Set.of();

    private ForgeWaterFluids() {}

    static void register(Runnable registerContent) {
        var registry = BuiltInRegistries.FLUID;
        Set<Fluid> before = Collections.newSetFromMap(new IdentityHashMap<>());
        registry.forEach(before::add);
        registerContent.run();
        Set<Fluid> added = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Fluid fluid : registry) {
            if (fluid instanceof WaterFluid && !before.contains(fluid)) added.add(fluid);
        }
        additions = Collections.unmodifiableSet(added);
    }

    public static boolean contains(Fluid fluid) {
        return additions.contains(fluid);
    }
}
