package asbestosstar.fc.bridge.paper;

import asbestosstar.fc.bridge.Declarations;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;

/** Parent process: let Paperclip patch, then launch FC before CraftBukkit. */
public final class PaperLauncher {
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    private static final String ROOT = "META-INF/featurecreep/";

    private static String metadata(JarFile jar, String key) throws IOException {
        var entry = jar.getJarEntry("META-INF/" + key);
        if (entry == null) throw new IOException("Missing Paperclip metadata: " + key);
        try (var in = jar.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        }
    }

    private static void addFiles(List<String> cp, String folder, String data) throws Exception {
        Path root = Path.of(folder).toRealPath();
        var sha = MessageDigest.getInstance("SHA-256");
        for (String line : data.lines().toList()) {
            String[] fields = line.split("\t", -1);
            if (fields.length != 3 || !fields[0].matches("[a-fA-F0-9]{64}") || !fields[2].endsWith(".jar"))
                throw new IOException("Malformed Paperclip record: " + line);
            Path path = Path.of(fields[2]);
            if (path.isAbsolute() || path.normalize().startsWith("..")) throw new IOException("Invalid path: " + path);
            Path file = root.resolve(path).toRealPath();
            if (!file.startsWith(root)) throw new IOException("Outside " + root + ": " + file);
            try (var in = new java.security.DigestInputStream(Files.newInputStream(file), sha)) {
                in.transferTo(java.io.OutputStream.nullOutputStream());
            }
            if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(fields[0]))
                throw new IOException("Paperclip checksum mismatch: " + file);
            cp.add(file.toString());
        }
    }

    private static void checkDuplicates() throws IOException {
        for (String name : List.of("plugins", "mods")) {
            Path dir = Path.of(name);
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                for (Path file : files.filter(Files::isRegularFile).filter(Declarations::isModArchive).toList()) {
                    try (var jar = new JarFile(file.toFile())) {
                        if (jar.getEntry(ROOT + "vanilla.bin") != null)
                            throw new IOException("Move the FeatureCreep bundle out of plugins/ and mods/: " + file);
                    }
                }
            }
        }
    }

    private static int run(List<String> command) throws Exception {
        Process child = new ProcessBuilder(command).inheritIO().start();
        Thread shutdown = new Thread(() -> {
            child.destroy();
            child.onExit().join();
        });
        Runtime.getRuntime().addShutdownHook(shutdown);
        try { return child.waitFor(); }
        finally { Runtime.getRuntime().removeShutdownHook(shutdown); }
    }

    public static int launch(String[] args) throws IOException, InterruptedException {
        try {
            return start(args);
        } catch (IOException | InterruptedException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IOException("Paper startup failed", ex);
        }
    }

    private static int start(String[] args) throws Exception {
        if (args.length < 2) throw new IOException("Usage: java -jar featurecreep.jar --paper paper.jar [nogui ...]");
        checkDuplicates();
        Path paper = Path.of(args[1]).toRealPath();
        String versions, libraries;
        try (var jar = new JarFile(paper.toFile())) {
            if (!metadata(jar, "main-class").equals("org.bukkit.craftbukkit.Main"))
                throw new IOException("Unsupported Paperclip main class");
            versions = metadata(jar, "versions.list");
            libraries = metadata(jar, "libraries.list");
            if (versions.lines().count() != 1 || !versions.contains("\t26.4.1\t") || libraries.isEmpty())
                throw new IOException("Expected Paperclip for Minecraft 26.4.1");
        }
        int status = run(List.of(JAVA, "-Dpaperclip.patchonly=true", "-jar", paper.toString()));
        if (status != 0) return status;
        Path tmp = Files.createTempDirectory("fc-paper-");
        try {
            List<String> cp = new ArrayList<>();
            for (String id : List.of("vanilla", "boot/fabric-mixin", "boot/asm", "boot/asm-tree", "boot/asm-commons", "boot/asm-analysis", "boot/asm-util")) {
                // StandaloneMixinResolver discovers dependencies relative to the bootstrap Maven layout.
                String artifact = Path.of(id).getFileName().toString();
                String coordinates = switch (artifact) {
                    case "vanilla" -> "com/asbestosstar/featurecreep-bootstrap/12.4/featurecreep-bootstrap-12.4.jar";
                    case "fabric-mixin" -> "net/fabricmc/sponge-mixin/0.17.4+mixin.0.8.7/sponge-mixin-0.17.4+mixin.0.8.7.jar";
                    default -> "org/ow2/asm/" + artifact + "/9.8/" + artifact + "-9.8.jar";
                };
                Path out = tmp.resolve(coordinates);
                Files.createDirectories(out.getParent());
                try (var in = PaperLauncher.class.getResourceAsStream("/" + ROOT + id + ".bin")) {
                    if (in == null) throw new IOException("Missing bundled runtime: " + id);
                    Files.copy(in, out);
                }
                cp.add(out.toString());
            }
            // Keep the outer service descriptors and plugin metadata off the server classpath.
            Path bridge = tmp.resolve("entry.jar");
            String entry = "asbestosstar/fc/bridge/paper/PaperMain.class";
            try (var out = new JarOutputStream(Files.newOutputStream(bridge));
                 var in = PaperLauncher.class.getResourceAsStream("/" + entry)) {
                if (in == null) throw new IOException("Missing Paper entrypoint");
                out.putNextEntry(new ZipEntry(entry));
                in.transferTo(out);
            }
            cp.add(bridge.toString());
            // Paper patches library classes such as LogUtils; load its overrides first.
            addFiles(cp, "versions", versions);
            addFiles(cp, "libraries", libraries);
            for (String path : cp) if (path.contains(File.pathSeparator)) throw new IOException("Classpath separator in path: " + path);
            var command = new ArrayList<>(List.of(JAVA, "--enable-native-access=ALL-UNNAMED", "-javaagent:" + cp.getFirst(),
                "-Dfeaturecreep.minecraft.host=vanilla", "-Dfeaturecreep.launch.managed=true", "-cp", String.join(File.pathSeparator, cp),
                "asbestosstar.fc.bridge.paper.PaperMain"));
            command.addAll(List.of(args).subList(2, args.length));
            return run(command);
        } finally {
            try (var files = Files.walk(tmp)) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }

        }
    }
}
