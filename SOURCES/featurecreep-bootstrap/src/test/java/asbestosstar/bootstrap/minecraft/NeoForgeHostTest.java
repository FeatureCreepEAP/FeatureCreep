package asbestosstar.bootstrap.minecraft;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import asbestosstar.bootstrap.sm.util.MixinRuntimeCoordinator;

class NeoForgeHostTest {
    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void explicitNeoForgeHostUsesNativeTransformersWithoutMixinAgent() {
        String key = "featurecreep.minecraft.host";
        String previous = System.setProperty(key, "neoforge");
        try {
            MinecraftHostKind host = MinecraftHostDetector.detect();
            assertEquals(MinecraftHostKind.NEOFORGE, host);
            assertTrue(host.hostHasTransformerPipeline());
            assertTrue(host.hostOwnsMixin());
            assertFalse(MixinRuntimeCoordinator.mixinsRequireInstrumentation(host));
        } finally {
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

    @Test
    void neoForgeMetadataRegistersBootstrapConfigOnce() throws IOException {
        try (var stream = getClass().getResourceAsStream("/META-INF/neoforge.mods.toml")) {
            assertNotNull(stream);
            String metadata = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(metadata.contains("modId=\"featurecreep\""));
            assertTrue(metadata.contains("[" + "[mixins]" + "]"));
            assertEquals(1, metadata.lines().filter(line ->
                    line.trim().equals("config=\"featurecreepimpl.mixins.json\"")).count());
        }
    }
}
