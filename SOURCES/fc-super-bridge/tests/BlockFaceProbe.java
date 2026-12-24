package probe;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class BlockFaceProbe {
    public static void verify() {
        var grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int states = 0;
        int errors = 0;
        for (var block : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("examplemod")) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                states++;
                try {
                    for (var face : Direction.values()) {
                        Block.shouldRenderFace(grass, state, face);
                        Block.shouldRenderFace(state, grass, face);
                        java.util.Objects.requireNonNull(state.getFaceOcclusionShape(face));
                    }
                    if (Block.stateById(Block.getId(state)) != state) throw new IllegalStateException("state ID mismatch");
                } catch (RuntimeException e) {
                    System.err.println("FAIL " + state + ": " + e);
                    errors++;
                }
            }
        }
        if (states == 0 || errors != 0) throw new AssertionError(errors + " failures in " + states + " tutorial states");
        System.out.println("PASS tutorial face checks: " + states + " states");
    }
}
