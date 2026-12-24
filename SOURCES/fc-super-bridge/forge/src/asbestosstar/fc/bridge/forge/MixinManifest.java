package asbestosstar.fc.bridge.forge;

import java.io.IOException;
import java.nio.file.*;
import java.util.Set;
import java.util.jar.*;

public final class MixinManifest {
    private MixinManifest() {}
    // Mixin reads the original resource path's manifest when ModLauncher offers GAME jars.
    // A separate container avoids rewriting signed FC jars or loading Mixin in SERVICE.
    public static Path create(Set<String> configs) throws IOException {
        Manifest manifest = new Manifest();
        var attributes = manifest.getMainAttributes();
        attributes.putValue("Manifest-Version", "1.0");
        attributes.putValue("Automatic-Module-Name", "asbestosstar.fc.bridge.configs");
        attributes.putValue("MixinConfigs", String.join(",", configs));
        Path path = Files.createTempFile("fc-configs-", ".jar");
        path.toFile().deleteOnExit();
        try (var out = new JarOutputStream(Files.newOutputStream(path), manifest)) {
            out.finish();
        }
        return path;
    }
}
