package asbestosstar.bootstrap.minecraft;

import featurecreep.loader.FCModuleProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import static org.junit.jupiter.api.Assertions.*;

class NeoTransformerCoverageTest {
    private static final String KEY = "FeatureCreep-Transformer-Classes";
    private static final Map<String,String> KNOWN = Map.of(KEY, "test.Known");

    @Test void requiresCompleteNonemptyCoverage() {
        assertFalse(NeoTransformerCoverage.covers(List.of(), name -> true));
        assertTrue(NeoTransformerCoverage.covers(List.of(KNOWN), "test.Known"::equals));
        assertFalse(NeoTransformerCoverage.covers(List.of(KNOWN, Map.of(KEY, "test.Other")), "test.Known"::equals));
    }

    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void fabricRequiresActiveBridgeAndExactTransformerCoverage() {
        var host = MinecraftHostKind.FABRIC;
        String bridge = "featurecreep.fabric.bridge";
        String transformer = "featurecreep.fabric.transformer.test.Known";
        String previous = System.clearProperty(bridge);
        String registered = System.setProperty(transformer, "true");
        try {
            assertFalse(host.usesHostGameLoader());
            assertFalse(host.hasBridgeTransformer("test.Known"));
            System.setProperty(bridge, "true");
            assertTrue(host.usesHostGameLoader());
            assertFalse(host.usesForgeGameLayer());
            assertTrue(NeoTransformerCoverage.covers(List.of(KNOWN), host::hasBridgeTransformer));
            assertFalse(NeoTransformerCoverage.covers(List.of(KNOWN, Map.of(KEY, "test.Other")),
                    host::hasBridgeTransformer));
            System.clearProperty(transformer);
            assertFalse(host.hasBridgeTransformer("test.Known"));
        } finally {
            if (previous == null) System.clearProperty(bridge);
            else System.setProperty(bridge, previous);
            if (registered == null) System.clearProperty(transformer);
            else System.setProperty(transformer, registered);
        }
    }

    @Test void ignoresModuleTransformers() {
        var local = Map.of(KEY, "test.Local", FCModuleProperties.TRANSFORMER_SCOPE, "module");
        assertFalse(NeoTransformerCoverage.covers(List.of(local), name -> true));
        assertTrue(NeoTransformerCoverage.covers(List.of(local, KNOWN), "test.Known"::equals));
    }

    @Test void explicitInstrumentationWins() {
        for (String flag : List.of("Can-Redefine-Classes", "Can-Retransform-Classes", "Premain-Class", "Agent-Class")) {
            assertFalse(NeoTransformerCoverage.covers(List.of(KNOWN, Map.of(flag, "true")), name -> true), flag);
        }
    }
}
