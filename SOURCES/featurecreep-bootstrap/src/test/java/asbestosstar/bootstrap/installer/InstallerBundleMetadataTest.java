package asbestosstar.bootstrap.installer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallerBundleMetadataTest {
    @TempDir Path temp;

    @Test
    void minecraftAllInOneJarLocksInstallerToStampedVersion() throws Exception {
        assertStampedVersion("featurecreepmc-26.1.2-12-jar-with-dependencies.jar", "26.1.2");
    }

    @Test
    void extractedVanillaPayloadLocksInstallerToStampedVersion() throws Exception {
        assertStampedVersion("vanilla.bin", "26.4.1");
    }

    private void assertStampedVersion(String fileName, String version) throws Exception {
        Path jar = temp.resolve(fileName);
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("FeatureCreep-Bundle", "minecraft");
        mf.getMainAttributes().putValue("FeatureCreep-Target-Version", version);
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream ignored = new JarOutputStream(out, mf)) {}
        assertEquals(version, InstallerBundleMetadata.fixedMinecraftVersion(jar));
    }

    @Test
    void genericBootstrapHasNoFixedGameVersion() throws Exception {
        Path jar = temp.resolve("featurecreep-bootstrap-12.jar");
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("FeatureCreep-Artifact-Id", "featurecreep-bootstrap");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream ignored = new JarOutputStream(out, mf)) {}
        assertNull(InstallerBundleMetadata.fixedMinecraftVersion(jar));
    }
}
