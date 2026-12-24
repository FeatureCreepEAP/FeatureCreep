package asbestosstar.fc.bridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Keep host services off vanilla's class path and give the installer a real JAR code source. */
public final class VanillaLauncher {
    public static void main(String[] args) throws IOException, InterruptedException {
        // FC mod discovery can invoke the outer manifest Main-Class as a mod.
        // Never launch the installer or exit Minecraft during NilLoader startup.
        if (Boolean.getBoolean("featurecreep.nil.bridge")) return;
        if (args.length > 0 && args[0].equals("--paper")) {
            if (VanillaLauncher.class.getResource("/asbestosstar/fc/bridge/paper/PaperMain.class") == null)
                throw new IOException("Paper launcher requires the 26.4.1 bundle");
            System.exit(asbestosstar.fc.bridge.paper.PaperLauncher.launch(args));
            return;
        }
        Path dir = Files.createTempDirectory("featurecreep-install-");
        Path runtime = dir.resolve("vanilla.jar");
        int status;
        try {
            try (var input = VanillaLauncher.class.getResourceAsStream("/META-INF/featurecreep/vanilla.bin")) {
                if (input == null) throw new IOException("Missing FeatureCreep vanilla runtime");
                Files.copy(input, runtime);
            }
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            var command = new ArrayList<>(List.of(java, "-jar", runtime.toString()));
            command.addAll(List.of(args));
            status = new ProcessBuilder(command).inheritIO().start().waitFor();
        } finally {
            Files.deleteIfExists(runtime);
            Files.deleteIfExists(dir);
        }
        System.exit(status);
    }
}
