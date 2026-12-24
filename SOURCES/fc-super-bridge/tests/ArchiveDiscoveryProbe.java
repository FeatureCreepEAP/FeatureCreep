import asbestosstar.fc.bridge.Declarations;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** Compile alongside Declarations.java and run without additional dependencies. */
public class ArchiveDiscoveryProbe {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("fc-archives-");
        try {
            for (String name : List.of("mod.jar", "mod.fpm", "mixed.JaR", "mixed.FpM", "mod.fpm.jar"))
                check(dir.resolve(name), true);
            for (String name : List.of("mod.nil.jar", "mixed.NIL.JaR", "mod.jar.disabled", "mod.fpm.disabled", "mod.zip"))
                check(dir.resolve(name), false);
        } finally {
            Files.delete(dir);
        }
    }

    private static void check(Path path, boolean accepted) throws Exception {
        try {
            try (var jar = new JarOutputStream(Files.newOutputStream(path))) {
                jar.putNextEntry(new JarEntry("fcflat.properties"));
                jar.write("modid=probe\n".getBytes(StandardCharsets.US_ASCII));
            }
            var result = Declarations.read(path, "server");
            if (result.isPresent() != accepted || (accepted && !result.get().id().equals("probe")))
                throw new AssertionError(path + ": " + result);
            if (!accepted) {
                Files.writeString(path, "not an archive");
                if (Declarations.read(path, "server").isPresent())
                    throw new AssertionError("Read excluded file: " + path);
            }
        } finally {
            Files.deleteIfExists(path);
        }
    }
}
