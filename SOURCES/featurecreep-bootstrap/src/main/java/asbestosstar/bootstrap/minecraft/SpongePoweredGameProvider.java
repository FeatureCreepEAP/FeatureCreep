package asbestosstar.bootstrap.minecraft;

import java.io.File;
import java.nio.file.Path;
import java.util.zip.ZipFile;

/** Sponge provider. Sponge already boots Mixin and remains the owner of its transform pipeline. */
public class SpongePoweredGameProvider extends MinecraftGameProvider {
    @Override
    public String getLoaderId() {
        return "sponge";
    }

    @Override
    public Path[] getModulePKZipLocations() {
        Path[] dirs = super.getModulePKZipLocations();
        String nested = System.getProperty("featurecreep.sponge.modules");
        if (nested == null || !MinecraftHostKind.SPONGE.usesHostGameLoader()) return dirs;
        Path[] all = java.util.Arrays.copyOf(dirs, dirs.length + 1);
        all[dirs.length] = Path.of(nested);
        return all;
    }

    @Override
    public boolean isSuperLoaderModZip(File zip) {
        if (!ModArchives.accepts(zip)) return false;
        try (ZipFile zf = new ZipFile(zip)) {
            return zf.getEntry("META-INF/featurecreep/game.list") != null
                    || zf.getEntry("META-INF/sponge_plugins.json") != null
                    || zf.getEntry("mcmod.info") != null;
        } catch (Exception ignored) {
            return false;
        }
    }
}
