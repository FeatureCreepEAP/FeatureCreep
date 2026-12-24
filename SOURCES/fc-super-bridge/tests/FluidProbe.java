package probe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.extensions.IForgeFluidState;

public final class FluidProbe {
    public static void verify() {
        var water = java.util.Objects.requireNonNull(((IForgeFluidState) (Object) Fluids.WATER.defaultFluidState()).getFluidType());
        if (((IForgeFluidState)(Object) Fluids.LAVA.defaultFluidState()).getFluidType() == water) throw new AssertionError();
        var ember = BuiltInRegistries.BLOCK.stream()
                .filter(f -> BuiltInRegistries.BLOCK.getKey(f).toString().equals("examplemod:ember"))
                .findFirst().orElseThrow();
        int source = 0, flowing = 0, failures = 0;
        for (var block : ember.getStateDefinition().getPossibleStates()) {
            var state = block.getFluidState();
            boolean isSource = state.isSource();
            if (isSource) source++; else flowing++;
            try {
                if (((IForgeFluidState) (Object) state).getFluidType() != water)
                    throw new IllegalStateException("not Forge water");
            } catch (RuntimeException e) {
                if ((isSource ? source : flowing) == 1) {
                    System.err.println("FAIL " + (isSource ? "source " : "flowing ") + state + ": " + e);
                    e.printStackTrace();
                }
                failures++;
            }
        }
        String counts = source + " source, " + flowing + " flowing";
        if (source == 0 || flowing == 0 || failures != 0) throw new AssertionError(failures + " failures in " + counts);
        System.out.println("PASS Ember water identity: " + counts);
    }
}
