package asbestosstar.bootstrap.installer;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;

final class SolarisLwjgl {
    static final URI BASE = URI.create("http://asbestosstar.egoism.jp/sparcsolarisports/lwjgl/");
    static final String WARNING = "Solaris SPARC LWJGL3 is a work in progress. Hashes are not included for these ports; we will include hashes once they are complete. HTTP downloads are unauthenticated and can be modified in transit.";
    private static final String PREFIX = "featurecreep/solaris-sparc64/";

    static boolean matches(String os, String arch) {
        return (os.equalsIgnoreCase("SunOS") || os.equalsIgnoreCase("Solaris"))
                && Set.of("sparcv9", "sparc64", "sun4v").contains(arch.toLowerCase(Locale.ROOT));
    }

    static boolean active() {
        return matches(System.getProperty("os.name"), System.getProperty("os.arch"));
    }

    static void warn(String message) {
        System.err.println(message);
        if (!java.awt.GraphicsEnvironment.isHeadless())
            javax.swing.JOptionPane.showMessageDialog(null, message, "Solaris SPARC LWJGL3", javax.swing.JOptionPane.WARNING_MESSAGE);
    }

    static void install(Path root, String version, URI base, Path profile, List<Path> installed, SolarisProfile plan) throws Exception {
        Set<String> extracted = new HashSet<>();
        Path libraries = root.resolve("libraries");
        for (var port : plan.ports()) {
            Path target = libraries.resolve(port.path());
            Path tmp = download(base.resolve(port.path()), target);
            try (JarFile jar = new JarFile(tmp.toFile())) {
                if (!port.nativeJar()) {
                    if (jar.stream().noneMatch(e -> e.getName().startsWith("org/lwjgl/") && e.getName().endsWith(".class")))
                        throw new IOException("Missing LWJGL bindings: " + target);
                } else {
                    var entries = jar.stream().filter(e -> e.getName().matches("(.*/)?lib[A-Za-z0-9_+-]+[.]so")).toList();
                    if (entries.size() != 1) throw new IOException("Expected one native library in " + target);
                    var entry = entries.getFirst();
                    String name = entry.getName().substring(entry.getName().lastIndexOf(47) + 1);
                    if (!extracted.add(name)) throw new IOException("Duplicate native: " + name);
                    Path so = libraries.resolve(PREFIX + version).resolve(name);
                    Files.createDirectories(so.getParent());
                    Path staged = Files.createTempFile(so.getParent(), "native", ".tmp");
                    try (var in = jar.getInputStream(entry)) {
                        Files.copy(in, staged, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(staged, so, StandardCopyOption.REPLACE_EXISTING);
                    } finally { Files.deleteIfExists(staged); }
                    installed.add(so);
                }
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                installed.add(target);
            } finally { Files.deleteIfExists(tmp); }
        }
        Path local = root.resolve("versions").resolve(version).resolve(version + ".jar");
        if (Files.isRegularFile(local) && verified(local, plan.sha1())) {
            Files.copy(local, profile, StandardCopyOption.REPLACE_EXISTING);
        } else {
            Path tmp = download(plan.client(), profile);
            try {
                if (!verified(tmp, plan.sha1())) throw new IOException("Minecraft client SHA-1 mismatch");
                Files.move(tmp, profile, StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        }
    }

    private static boolean verified(Path file, String expected) throws Exception {
        var digest = MessageDigest.getInstance("SHA-1");
        try (var in = new java.security.DigestInputStream(Files.newInputStream(file), digest)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected);
    }

    private static Path download(URI url, Path target) throws IOException {
        var connection = url.toURL().openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), "download", ".tmp");
        try (var in = connection.getInputStream()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            return tmp;
        } catch (IOException ex) {
            Files.deleteIfExists(tmp);
            throw new IOException("Cannot download " + url, ex);
        }
    }
}
