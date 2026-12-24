package asbestosstar.bootstrap.sm.util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import asbestosstar.bootstrap.minecraft.MinecraftHostKind;

class ForgeMixinRegistrationTest {
    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void bridgeIncludesFabricOnlyWhenEnabled() {
        String key = "featurecreep.bridge.mixins";
        String bridge = "featurecreep.fabric.bridge";
        String oldBridge = System.clearProperty(bridge);
        String previous = System.setProperty(key, "a.json, b.json, ,a.json");
        try {
            for (MinecraftHostKind host : MinecraftHostKind.values()) {
                boolean forge = host == MinecraftHostKind.FORGE || host == MinecraftHostKind.NEOFORGE;
                assertEquals(forge, host.usesForgeGameLayer());
                var configs = SpongeMixinUtils.hostConfigs(host);
                assertEquals(forge, configs.contains("a.json"));
                assertEquals(forge, configs.contains("b.json"));
                assertFalse(configs.contains(""));
            }
            System.setProperty(bridge, "true");
            System.setProperty(key, "featurecreepimpl.mixins.json, b.json, b.json");
            var fabric = SpongeMixinUtils.hostConfigs(MinecraftHostKind.FABRIC);
            assertTrue(fabric.containsAll(Set.of("featurecreepimpl.mixins.json", "b.json")));
            assertFalse(SpongeMixinUtils.hostConfigs(MinecraftHostKind.SPONGE).contains("b.json"));
        } finally {
            if (oldBridge == null) System.clearProperty(bridge);
            else System.setProperty(bridge, oldBridge);
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

    public record Phase(String name) {
        public static Phase getDefaultEnvironment() { return new Phase("default.json"); }
        public static Phase getCurrentEnvironment() { return new Phase("current.json"); }
        public List<String> getMixinConfigs() { return List.of(name); }
    }

    public record Pending(String getName) {
        public static List<Pending> getConfigs() { return List.of(new Pending("pending.json")); }
    }

    @Test
    void includesConsumedAndQueuedConfigs() {
        Set<String> names = new HashSet<>();
        SpongeMixinUtils.collectHostConfigs(names, Pending.class, Phase.class);
        assertEquals(Set.of("default.json", "current.json", "pending.json"), names);
    }
}
