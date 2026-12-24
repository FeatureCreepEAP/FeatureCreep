package asbestosstar.fc.bridge;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Locale;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.*;

public final class NeoLocator implements IModFileCandidateLocator {
    @Override public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        for (var path : Payload.GAME) pipeline.addPath(path, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR)
                .orElseThrow(() -> new IllegalStateException("FeatureCreep GAME payload rejected"));

        // NeoForge's ModsFolderLocator already submits JARs, but not FPMs.
        var mods = FMLPaths.MODSDIR.get();
        if (!Files.isDirectory(mods)) return;
        try (var files = Files.list(mods)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".fpm"))
                    .sorted().forEach(path -> pipeline.addPath(path, ModFileDiscoveryAttributes.DEFAULT,
                            IncompatibleFileReporting.WARN_ON_KNOWN_INCOMPATIBILITY));
        } catch (IOException e) {
            throw new UncheckedIOException("FeatureCreep discovery failed in " + mods, e);
        }
    }
}
