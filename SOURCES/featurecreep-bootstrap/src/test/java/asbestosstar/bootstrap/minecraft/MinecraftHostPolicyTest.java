package asbestosstar.bootstrap.minecraft;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MinecraftHostPolicyTest {
    @Test
    void establishedSuperloadersOwnTheirMixinRuntime() {
        assertTrue(MinecraftHostKind.FABRIC.hostOwnsMixin());
        assertTrue(MinecraftHostKind.FORGE.hostOwnsMixin());
        assertTrue(MinecraftHostKind.NEOFORGE.hostOwnsMixin());
        assertTrue(MinecraftHostKind.SPONGE.hostOwnsMixin());
    }

    @Test
    void riftNilAndVanillaDoNotClaimHostOwnedMixin() {
        assertFalse(MinecraftHostKind.RIFT.hostOwnsMixin());
        assertFalse(MinecraftHostKind.NIL.hostOwnsMixin());
        assertFalse(MinecraftHostKind.VANILLA.hostOwnsMixin());
        assertTrue(MinecraftHostKind.RIFT.hostHasTransformerPipeline());
        assertTrue(MinecraftHostKind.NIL.hostHasTransformerPipeline());
        assertFalse(MinecraftHostKind.VANILLA.hostHasTransformerPipeline());
    }

    @Test
    void nilRequiresBridgeAndExactTransformerRegistration() {
        String bridge = "featurecreep.nil.bridge";
        String key = "featurecreep.nil.transformer.example.Test";
        String oldBridge = System.clearProperty(bridge);
        String oldKey = System.setProperty(key, "true");
        try {
            assertFalse(MinecraftHostKind.NIL.usesHostGameLoader());
            assertFalse(MinecraftHostKind.NIL.hasBridgeTransformer("example.Test"));
            System.setProperty(bridge, "true");
            assertTrue(MinecraftHostKind.NIL.usesHostGameLoader());
            assertTrue(MinecraftHostKind.NIL.hasBridgeTransformer("example.Test"));
            assertFalse(MinecraftHostKind.NIL.hasBridgeTransformer("example.Other"));
            System.setProperty(key, "false");
            assertFalse(MinecraftHostKind.NIL.hasBridgeTransformer("example.Test"));
        } finally {
            if (oldBridge == null) System.clearProperty(bridge); else System.setProperty(bridge, oldBridge);
            if (oldKey == null) System.clearProperty(key); else System.setProperty(key, oldKey);
        }
    }
}
