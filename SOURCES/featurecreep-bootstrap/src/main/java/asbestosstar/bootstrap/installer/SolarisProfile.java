package asbestosstar.bootstrap.installer;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;

/** Resolve only from official metadata; the HTTP mirror never chooses paths or versions. */
record SolarisProfile(String template, URI client, String sha1, List<Port> ports) {
    record Port(String path, boolean nativeJar) {}
    interface Fetch { byte[] read(URI uri) throws IOException; }
    static final URI MANIFEST = URI.create("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
    private static final String GROUP = "jp.egoism.asbestosstar.lwjgl.solaris.sparc64";

    static byte[] fetch(URI uri) throws IOException {
        var connection = uri.toURL().openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        try (var in = connection.getInputStream()) { return in.readAllBytes(); }
    }

    private static URI https(JsonObject obj) throws IOException {
        URI uri = URI.create(obj.get("url").getAsString());
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null) throw new IOException("Invalid Mojang URL");
        return uri;
    }

    static SolarisProfile resolve(String version, Fetch fetch, Consumer<String> warn) throws Exception {
        byte[] index;
        try { index = fetch.read(MANIFEST); }
        catch (IOException ex) { return offline(warn, ex); }
        var versions = parse(index).getAsJsonArray("versions");
        for (var item : versions) {
            var entry = item.getAsJsonObject();
            if (!version.equals(entry.get("id").getAsString())) continue;
            URI url = https(entry);
            byte[] data;
            try { data = fetch.read(url); }
            catch (IOException ex) { return offline(warn, ex); }
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
            if (!digest.equalsIgnoreCase(entry.get("sha1").getAsString())) throw new IOException("Mojang metadata SHA-1 mismatch");
            return build(version, parse(data));
        }
        throw new IOException("Minecraft version not found in Mojang manifest: " + version);
    }

    private static SolarisProfile offline(Consumer<String> warn, IOException ex) {
        warn.accept("Cannot retrieve Mojang metadata: " + ex.getMessage() + "\nInstalling without Solaris SPARC LWJGL3 support. Stock LWJGL will not work on this system. Run the installer again when online.");
        return null;
    }

    static JsonObject parse(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    static SolarisProfile build(String version, JsonObject game) throws IOException {
        if (!version.equals(game.get("id").getAsString()) || game.has("inheritsFrom"))
            throw new IOException("Expected standalone Mojang profile for " + version);
        var client = game.getAsJsonObject("downloads").getAsJsonObject("client");
        var libraries = new JsonArray();
        libraries.add("@FC_LIBS@");
        var modules = new LinkedHashMap<String,String>();
        var natives = new LinkedHashSet<String>();
        for (var element : game.getAsJsonArray("libraries")) {
            String[] parts = element.getAsJsonObject().get("name").getAsString().split(":", -1);
            if (parts.length < 3 || !parts[0].equals("org.lwjgl") || !parts[2].startsWith("3.")) {
                libraries.add(element);
                continue;
            }
            String module = parts[1];
            String port = parts[2].equals("3.4.3-mojang") ? "3.4.3" : parts[2];
            if (!module.matches("lwjgl(-[a-z0-9_]+)*") || !port.matches("3[.][0-9][A-Za-z0-9.+_-]*"))
                throw new IOException("Invalid LWJGL coordinate: " + Arrays.toString(parts));
            String previous = modules.putIfAbsent(module, port);
            if (previous != null && !previous.equals(port)) throw new IOException("Conflicting versions for " + module);
            if (parts.length > 3 && parts[3].startsWith("natives-") && !parts[3].startsWith("natives-macos")) natives.add(module);
        }
        if (!modules.containsKey("lwjgl")) throw new IOException("No LWJGL3 core in " + version);
        var ports = new ArrayList<Port>();
        modules.forEach((module, port) -> add(libraries, ports, module, port, false));
        if (modules.containsKey("lwjgl-vma")) natives.add("lwjgl-rpmalloc");
        for (String module : natives) add(libraries, ports, module, modules.getOrDefault(module, modules.get("lwjgl")), true);
        var args = game.getAsJsonObject("arguments");
        var jvm = new JsonArray();
        jvm.add("@FC_JVM@");
        jvm.add("-Dorg.lwjgl.librarypath=${library_directory}/featurecreep/solaris-sparc64/" + version);
        jvm.addAll(args.getAsJsonArray("jvm"));
        args.add("jvm", jvm);
        game.add("libraries", libraries);
        game.addProperty("id", "@FC_ID@");
        game.addProperty("mainClass", "asbestosstar.bootstrap.minecraft.VanillaMinecraftLauncher");
        game.addProperty("featurecreepNotice", SolarisLwjgl.WARNING);
        return new SolarisProfile(game.toString(), https(client), client.get("sha1").getAsString(), List.copyOf(ports));
    }

    private static void add(JsonArray libs, List<Port> ports, String module, String version, boolean nativeJar) {
        String classifier = nativeJar ? "natives-solaris-sparc64" : "";
        String path = GROUP.replace('.', '/') + "/" + module + "/" + version + "/" + module + "-" + version
                + (nativeJar ? "-" + classifier : "") + ".jar";
        var lib = new JsonObject();
        lib.addProperty("name", GROUP + ":" + module + ":" + version + (nativeJar ? ":" + classifier : ""));
        var artifact = new JsonObject();
        artifact.addProperty("path", path);
        artifact.addProperty("url", SolarisLwjgl.BASE.resolve(path).toString());
        var downloads = new JsonObject();
        downloads.add("artifact", artifact);
        lib.add("downloads", downloads);
        libs.add(lib);
        ports.add(new Port(path, nativeJar));
    }
}
