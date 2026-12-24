package asbestosstar.bootstrap.minecraft;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModArchivesTest {
    @TempDir Path directory;

    @Test
    void archiveFilterAppliesBeforeHostMetadataDetection() throws IOException {
        for (String name : new String[] {"a.jar", "b.JaR", "c.fpm", "d.FpM", "e.fpm.jar"}) {
            checkArchive(name, true);
        }
        for (String name : new String[] {"a.nil.jar", "b.NiL.JaR", "c.zip", "d.fpm.bak"}) {
            checkArchive(name, false);
        }
    }

    private void checkArchive(String name, boolean expected) throws IOException {
        File file = archive(name, "fabric.mod.json", "META-INF/mods.toml");
        assertEquals(expected, ModArchives.accepts(file), name);
        assertEquals(expected, new FabricGameProvider().isSuperLoaderModZip(file), name);
        assertEquals(expected, new MCForgeGameProvider().isSuperLoaderModZip(file), name);
    }

    @Test
    void fpmStillRequiresHostSpecificMetadata() throws IOException {
        File fabric = archive("fabric.fpm", "fabric.mod.json");
        File forge = archive("forge.fpm", "META-INF/mods.toml");
        assertTrue(new FabricGameProvider().isSuperLoaderModZip(fabric));
        assertFalse(new MCForgeGameProvider().isSuperLoaderModZip(fabric));
        assertTrue(new MCForgeGameProvider().isSuperLoaderModZip(forge));
        assertFalse(new FabricGameProvider().isSuperLoaderModZip(forge));
    }

    @Test
    void rejectsNonFiles() throws IOException {
        assertFalse(ModArchives.accepts(null));
        for (String name : new String[] {"missing.jar", "missing.fpm"}) {
            Path path = directory.resolve(name);
            assertFalse(ModArchives.accepts(path.toFile()));
            assertFalse(ModArchives.accepts(Files.createDirectory(path).toFile()));
        }
    }

    private File archive(String name, String... entries) throws IOException {
        Path path = directory.resolve(name);
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.closeEntry();
            }
        }
        return path.toFile();
    }
}
