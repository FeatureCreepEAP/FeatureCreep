package asbestosstar.fc.bridge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.JarFile;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Hand FML a real, unmodified jar, without exposing its packages to SERVICE. */
public final class Payload {
    private Payload() {}
    private static final String ROOT = "/META-INF/featurecreep/";
    public static final List<Path> GAME = extract();

    private static List<Path> extract() {
        try (var index = Payload.class.getResourceAsStream(ROOT + "game.list")) {
            if (index == null && Payload.class.getResource(ROOT + "game.jar") == null)
                return List.of(); // standalone bridge
            var names = index == null ? List.of("game.jar") :
                    new String(index.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            if (names.isEmpty()) throw new IOException("Empty GAME index");
            var seen = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            var result = new ArrayList<Path>();
            var dir = Files.createTempDirectory("fc-game-");
            dir.toFile().deleteOnExit();
            for (String name : names) {
                if (!name.matches("[A-Za-z0-9][A-Za-z0-9._+-]*[.]jar") || !seen.add(name))
                    throw new IOException("Invalid or duplicate GAME entry: " + name);
                var jar = dir.resolve(index == null ? "featurecreep.jar" : name);
                jar.toFile().deleteOnExit();
                try (var in = Payload.class.getResourceAsStream(ROOT + name)) {
                    if (in == null) throw new IOException("Missing GAME payload: " + name);
                    Files.copy(in, jar);
                }
                try (var check = new JarFile(jar.toFile())) {
                    if (check.getEntry("META-INF/featurecreep/game.list") != null)
                        throw new IOException("Nested host wrapper, expected GAME jar: " + name);
                }
                result.add(jar);
            }
            return List.copyOf(result);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot unpack FeatureCreep", e);
        }
    }
}
