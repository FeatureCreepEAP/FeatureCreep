package asbestosstar.bootstrap.installer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipFile;

/** Expose Mojang's nested runtime to the startup agent's application class loader. */
record MinecraftServerBundle(String serverJar, List<String> libraries) {
    static MinecraftServerBundle unpack(Path jar) throws Exception {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            if (zip.getEntry("META-INF/versions.list") == null && zip.getEntry("META-INF/libraries.list") == null) {
                return new MinecraftServerBundle(jar.getFileName().toString(), List.of());
            }
            Path root = jar.toAbsolutePath().getParent();
            var versions = extract(zip, root, "versions");
            if (versions.size() != 1) throw new IOException("Expected one bundled Minecraft server");
            return new MinecraftServerBundle(versions.get(0), extract(zip, root, "libraries"));
        }
    }

    private static List<String> extract(ZipFile zip, Path root, String kind) throws Exception {
        var index = zip.getEntry("META-INF/" + kind + ".list");
        if (index == null) throw new IOException("Missing Mojang " + kind + " index");
        List<String> paths = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(zip.getInputStream(index), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank()) continue;
                String[] fields = line.split("\t", -1);
                if (fields.length != 3 || !fields[0].matches("[a-fA-F0-9]{64}") || fields[1].isBlank()
                        || !fields[2].matches("[A-Za-z0-9_+./-]+\\.jar")) {
                    throw new IOException("Invalid Mojang " + kind + " entry: " + line);
                }
                String name = kind + "/" + fields[2];
                var entry = zip.getEntry("META-INF/" + name);
                if (entry == null || paths.contains("minecraft-runtime/" + name)) throw new IOException("Missing or duplicate " + name);
                // Keep bundle files separate from the installer's Maven artifacts.
                String relative = "minecraft-runtime/" + name;
                Path target = root;
                for (String part : relative.split("/")) {
                    target = target.resolve(part);
                    if (part.isEmpty() || part.equals(".") || part.equals("..") || Files.isSymbolicLink(target)) {
                        throw new IOException("Unsafe bundle path: " + name);
                    }
                }
                Files.createDirectories(target.getParent());
                Path tmp = Files.createTempFile(target.getParent(), "bundle-", ".tmp");
                try {
                    var digest = MessageDigest.getInstance("SHA-256");
                    try (var in = new DigestInputStream(zip.getInputStream(entry), digest)) {
                        Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                    }
                    if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(fields[0])) {
                        throw new IOException("SHA-256 mismatch for " + name);
                    }
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(tmp);
                }
                paths.add(relative);
            }
        }
        return List.copyOf(paths);
    }
}
